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

package com.github.habench.bench.jmeter;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.github.habench.metric.JmeterMetrics;

/**
 * Polls a JMeter JTL (CSV) file and updates {@link JmeterMetrics}.
 * Expects default JMeter CSV with a {@code success} column.
 */
final class JMeterJtlTailer implements Runnable {
  private static final Logger log = LogManager.getLogger(JMeterJtlTailer.class);

  private final File jtlFile;
  private final long pollMs;
  private volatile boolean stop;

  JMeterJtlTailer(File jtlFile, long pollMs) {
    this.jtlFile = jtlFile;
    this.pollMs = Math.max(500L, pollMs);
  }

  void requestStop() {
    stop = true;
  }

  @Override
  public void run() {
    long ok = 0;
    long fail = 0;
    long byteOffset = 0;
    boolean headerParsed = false;
    int successIdx = -1;
    while (!stop) {
      try {
        if (jtlFile.isFile() && jtlFile.length() >= byteOffset) {
          try (FileInputStream fis = new FileInputStream(jtlFile)) {
            long skipped = fis.skip(byteOffset);
            if (skipped < byteOffset) {
              byteOffset = skipped;
            }
            BufferedReader reader =
                new BufferedReader(new InputStreamReader(fis, StandardCharsets.UTF_8));
            String line;
            long read = 0;
            while ((line = reader.readLine()) != null) {
              read += line.getBytes(StandardCharsets.UTF_8).length + 1;
              if (!headerParsed) {
                headerParsed = true;
                successIdx = findSuccessColumn(line);
                if (successIdx < 0 && line.contains(",")) {
                  // No header — treat as data with success near end (classic JMeter CSV).
                  successIdx = guessSuccessIndex(line);
                  if (isSuccessTrue(line, successIdx)) {
                    ok++;
                  } else if (successIdx >= 0) {
                    fail++;
                  }
                }
                continue;
              }
              if (line.trim().isEmpty()) {
                continue;
              }
              if (isSuccessTrue(line, successIdx)) {
                ok++;
              } else {
                fail++;
              }
            }
            byteOffset += read;
          }
          JmeterMetrics.recordSamples(ok, fail);
        }
      } catch (Exception e) {
        log.debug("JTL tail poll failed: {}", e.toString());
      }
      try {
        Thread.sleep(pollMs);
      } catch (InterruptedException ie) {
        Thread.currentThread().interrupt();
        break;
      }
    }
  }

  private static int findSuccessColumn(String headerLine) {
    String[] parts = headerLine.split(",", -1);
    for (int i = 0; i < parts.length; i++) {
      String h = parts[i].trim().replace("\"", "");
      if ("success".equalsIgnoreCase(h)) {
        return i;
      }
    }
    return -1;
  }

  private static int guessSuccessIndex(String line) {
    String[] parts = line.split(",", -1);
    // Common layout: timeStamp,elapsed,label,responseCode,responseMessage,threadName,dataType,success,...
    if (parts.length > 7) {
      return 7;
    }
    return parts.length > 0 ? parts.length - 1 : -1;
  }

  private static boolean isSuccessTrue(String line, int successIdx) {
    if (successIdx < 0) {
      return true;
    }
    String[] parts = line.split(",", -1);
    if (successIdx >= parts.length) {
      return true;
    }
    String v = parts[successIdx].trim().replace("\"", "");
    return "true".equalsIgnoreCase(v) || "1".equals(v);
  }
}
