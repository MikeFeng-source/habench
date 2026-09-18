/*
 * Copyright 2026 habench Contributors
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package com.github.habench.bench.sysbench;

import java.sql.Connection;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.control.experiment.SysbenchConfig;
import com.github.habench.bench.util.JdbcDriverMetrics;
import com.github.habench.bench.util.JdbcConnectionErrors;
import com.github.habench.bench.util.JdbcEndpointManager;

public final class SysbenchWorker implements Runnable {
  private static final Logger log = LogManager.getLogger(SysbenchWorker.class);

  private final int workerId;
  private final SysbenchConfig config;
  private final JdbcEndpointManager jdbcManager;
  private final int[] cumulativeWeights;
  private final SysbenchExecutor executor;
  private final Random picker;
  private final AtomicInteger inFlight = new AtomicInteger();
  private volatile boolean running = true;
  private volatile boolean paused;
  private volatile boolean reconnectOnResume;
  /** Soft reconnect without pause (fault inject while continuous load). */
  private volatile boolean forceReconnect;

  public SysbenchWorker(int workerId, SysbenchConfig config, JdbcEndpointManager jdbcManager) {
    this.workerId = workerId;
    this.config = config;
    this.jdbcManager = jdbcManager;
    this.cumulativeWeights = SysbenchTransactionType.buildCumulativeWeights(config);
    this.executor = new SysbenchExecutor(config, workerId * 31L + 7L);
    this.picker = new Random(workerId * 131L + 17L);
  }

  public void shutdown() {
    running = false;
    paused = false;
  }

  public void pause() {
    paused = true;
  }

  public void resume() {
    paused = false;
    reconnectOnResume = true;
  }

  /** Drop sticky connection on next loop iteration (no quiesce). */
  public void requestReconnect() {
    forceReconnect = true;
  }

  public boolean isIdle() {
    return inFlight.get() == 0;
  }

  @Override
  public void run() {
    Connection conn = null;
    int endpointIndex = -1;
    int maxWeight = cumulativeWeights[cumulativeWeights.length - 1];
    while (running) {
      try {
        while (paused && running) {
          Thread.sleep(5L);
        }
        if (!running) {
          break;
        }
        if (reconnectOnResume || forceReconnect) {
          boolean stagger = forceReconnect;
          executor.clearStatements();
          JdbcEndpointManager.closeQuietly(conn);
          conn = null;
          endpointIndex = -1;
          reconnectOnResume = false;
          forceReconnect = false;
          // Stagger mass soft-reconnect after inject so workers do not all hit dead hosts at once.
          if (stagger) {
            int staggerMs = (workerId & 15) * 30;
            if (staggerMs > 0) {
              Thread.sleep(staggerMs);
            }
          }
        }
        if (conn == null) {
          JdbcEndpointManager.Opened opened = jdbcManager.openConnectionTracked(workerId);
          conn = opened.connection;
          endpointIndex = opened.endpointIndex;
          conn.setAutoCommit(true);
        }
        long start = System.nanoTime();
        SysbenchTransactionType type = SysbenchTransactionType.pick(
            picker.nextInt(maxWeight), cumulativeWeights);
        boolean error = false;
        inFlight.incrementAndGet();
        try {
          executor.execute(conn, type);
        } catch (Exception e) {
          error = true;
          if (JdbcConnectionErrors.isConnectionError(e)) {
            log.info("SysbenchWorker {} connection lost on endpoint={}, reconnecting: {}",
                workerId, endpointIndex, e.getMessage());
            executor.clearStatements();
            JdbcEndpointManager.closeQuietly(conn);
            conn = null;
            if (!paused) {
              try {
                JdbcEndpointManager.Opened reopened =
                    jdbcManager.reconnectTracked(endpointIndex, workerId);
                conn = reopened.connection;
                endpointIndex = reopened.endpointIndex;
                conn.setAutoCommit(true);
                executor.execute(conn, type);
                error = false;
                log.info("SysbenchWorker {} reconnected on endpoint={}", workerId, endpointIndex);
              } catch (Exception retryError) {
                log.warn("SysbenchWorker {} {} reconnect failed: {}", workerId, type.getId(),
                    retryError.getMessage());
                executor.clearStatements();
                JdbcEndpointManager.closeQuietly(conn);
                conn = null;
                endpointIndex = -1;
              }
            }
          } else {
            log.debug("SysbenchWorker {} {} failed: {}", workerId, type.getId(), e.getMessage());
          }
        } finally {
          inFlight.decrementAndGet();
        }
        long latencyMs = Math.max(0L, (System.nanoTime() - start) / 1_000_000L);
        JdbcDriverMetrics.recordTransaction(type.getId(), latencyMs, error);
        pace(start);
      } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        break;
      } catch (Exception e) {
        log.warn("SysbenchWorker {} backing off after error: {}", workerId, e.getMessage());
        executor.clearStatements();
        JdbcEndpointManager.closeQuietly(conn);
        conn = null;
        if (running) {
          try {
            Thread.sleep(500L);
          } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            break;
          }
        }
      }
    }
    executor.clearStatements();
    JdbcEndpointManager.closeQuietly(conn);
  }

  private void pace(long startNano) throws InterruptedException {
    if (SysbenchRuntime.isRatePacingEnabled()) {
      long targetNs = (long) (SysbenchRuntime.baseIntervalNanos() * SysbenchRuntime.thinkTimeMultiplier);
      long elapsedNs = System.nanoTime() - startNano;
      long sleepNs = targetNs - elapsedNs;
      if (sleepNs > 1_000_000L) {
        long sleepMs = sleepNs / 1_000_000L;
        int nano = (int) (sleepNs % 1_000_000L);
        Thread.sleep(sleepMs, nano);
      }
      return;
    }
    // Unlimited / fixed-connection baseline: no artificial pacing unless governor
    // raised thinkTimeMultiplier above 1 (same threshold as TsbsRuntime).
    think();
  }

  private void think() throws InterruptedException {
    double mult = SysbenchRuntime.thinkTimeMultiplier;
    if (mult > 1.01) {
      Thread.sleep((long) Math.min(5_000L, mult));
    }
  }
}
