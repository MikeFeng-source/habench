import React, { Suspense, lazy, useCallback, useEffect, useState } from "react";
import {
  ExperimentCurrent,
  fetchClusterConfig,
  fetchExperimentCurrent,
  fetchSnapshot,
  queryTimeSeries,
  StatusSnapshot,
  BenchmarkContext,
} from "./api";
import {
  TimeRange,
  computeSampleNanos,
  DEFAULT_TIME_RANGE,
  formatTime,
  rangeToMs,
} from "./components/TimeRangeControls";
import { TpsChartPoint } from "./components/ExperimentTimelineChart";
import { roundMetric } from "./metrics/formatMetric";
import {
  collectExperimentTpsPoints,
  experimentTpsMetricNames,
} from "./metrics/experimentTps";
import { buildDriverSqlCharts } from "./metrics/mergeDriverSqlCharts";
import { buildDriverSqlTsQueries } from "./metrics/driverSqlConstants";
import { buildTsbsCharts } from "./metrics/mergeTsbsCharts";
import { buildTsbsTsQueries, isTsbsMode } from "./metrics/tsbsConstants";
import { buildSysbenchCharts, buildDriverTpsErrorsSummary } from "./metrics/mergeSysbenchCharts";
import { buildSysbenchTsQueries, buildDriverTpsErrorsTsQueries, isSysbenchMode } from "./metrics/sysbenchConstants";
import {
  blockingDriverForSysbench,
  blockingDriverForTpcc,
  blockingDriverForTsbs,
  isExperimentDriverRunning,
  isSysbenchRunning,
  isTsbsRunning,
  isTpccMode,
  isTpccRunning,
  sysbenchPageSnap,
  tsbsPageSnap,
  tpccPageSnap,
} from "./metrics/driverStatus";
import {
  getSysbenchRecreateSchemaPref,
  getTpccPrepareSchemaPref,
  getTsbsGenerateDataPref,
  setSysbenchRecreateSchemaPref,
  setTpccPrepareSchemaPref,
  setTsbsGenerateDataPref,
} from "./loadPreferences";
import { ChartTimeWindow, MetricsChartPoint } from "./metrics/chartTypes";
import { inferTargetFromJdbcUrl } from "./metrics/resolveBenchmarkOverview";
import {
  experimentChartWindow,
  isExperimentNavActive,
} from "./metrics/experimentPhase";
import { resolveTestKind, testKindLabel } from "./metrics/resolveTestKind";
import { APP_VERSION } from "./version";
import "./styles.css";

const MonitorPage = lazy(() => import("./pages/MonitorPage"));
const StatementsPage = lazy(() => import("./pages/StatementsPage"));
const ExperimentConfigPage = lazy(() => import("./pages/ExperimentConfigPage"));
const ExperimentPage = lazy(() => import("./pages/ExperimentPage"));

function PageFallback() {
  return <div className="info-banner">加载中…</div>;
}

type Page = "monitor" | "statements" | "experiment" | "experiment-config";

const PAGE_TITLES: Record<Page, string> = {
  monitor: "发压监控",
  statements: "语句统计",
  experiment: "HA 实验",
  "experiment-config": "实验配置",
};

function pageFromHash(): Page | null {
  const hash = window.location.hash.replace(/^#\/?/, "").toLowerCase();
  if (
    hash === "monitor"
    || hash === "overview"
    || hash === "metrics"
    || hash === "tpcc"
    || hash === "benchmark"
    || hash === "sysbench"
    || hash === "tsbs"
    || hash === ""
  ) {
    return "monitor";
  }
  if (hash === "statements" || hash === "sql") return "statements";
  if (hash === "experiment" || hash === "ha") return "experiment";
  if (hash === "experiment/config" || hash === "config") return "experiment-config";
  return null;
}

function setPageHash(page: Page) {
  const hash =
    page === "experiment-config"
      ? "#/experiment/config"
      : page === "monitor"
        ? "#/monitor"
        : `#/${page}`;
  window.location.hash = hash;
}

function sortedTpccPoints(byTs: Map<number, MetricsChartPoint>): MetricsChartPoint[] {
  return Array.from(byTs.entries())
    .sort((a, b) => a[0] - b[0])
    .map(([, v]) => v);
}

function mergeSeries(
  byTs: Map<number, MetricsChartPoint>,
  pts: { timestamp_nanos: number; value: number }[],
  key: string,
  formatChartTime: (ms: number) => string,
) {
  for (const p of pts) {
    const ms = Math.floor(p.timestamp_nanos / 1_000_000);
    const row = byTs.get(ms) ?? { t: formatChartTime(ms), ts: ms };
    row[key] = roundMetric(p.value);
    byTs.set(ms, row);
  }
}

function findPoints(
  results: Awaited<ReturnType<typeof queryTimeSeries>>["results"],
  name: string,
) {
  return results.find((r) => r.query.name === name)?.datapoints ?? [];
}

const EMPTY_DRIVER = {
  throughput: [] as MetricsChartPoint[],
  latency: [] as MetricsChartPoint[],
  byteTraffic: [] as MetricsChartPoint[],
};

export default function App() {
  const [snap, setSnap] = useState<StatusSnapshot | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [tpccChartData, setTpccChartData] = useState<MetricsChartPoint[]>([]);
  const [sysbenchCharts, setSysbenchCharts] = useState({
    throughput: [] as MetricsChartPoint[],
    latency: [] as MetricsChartPoint[],
    summary: [] as MetricsChartPoint[],
  });
  const [tsbsCharts, setTsbsCharts] = useState({
    throughput: [] as MetricsChartPoint[],
    cumulative: [] as MetricsChartPoint[],
    workers: [] as MetricsChartPoint[],
  });
  const [driverSqlCharts, setDriverSqlCharts] = useState(EMPTY_DRIVER);
  const [benchmarkContext, setBenchmarkContext] = useState<BenchmarkContext | null>(null);
  const [timeRange, setTimeRange] = useState<TimeRange>(DEFAULT_TIME_RANGE);
  const [chartWindow, setChartWindow] = useState<ChartTimeWindow | null>(null);
  const [page, setPage] = useState<Page>(() => pageFromHash() ?? "monitor");
  const [experiment, setExperiment] = useState<ExperimentCurrent | null>(null);
  const [experimentTps, setExperimentTps] = useState<TpsChartPoint[]>([]);
  const [loadTpcc, setLoadTpcc] = useState(() => getTpccPrepareSchemaPref(false));
  const [loadSysbench, setLoadSysbench] = useState(() => getSysbenchRecreateSchemaPref(false));
  const [loadTsbs, setLoadTsbs] = useState(() => getTsbsGenerateDataPref(true));

  const onLoadTpccChange = (v: boolean) => {
    setLoadTpcc(v);
    setTpccPrepareSchemaPref(v);
  };
  const onLoadSysbenchChange = (v: boolean) => {
    setLoadSysbench(v);
    setSysbenchRecreateSchemaPref(v);
  };
  const onLoadTsbsChange = (v: boolean) => {
    setLoadTsbs(v);
    setTsbsGenerateDataPref(v);
  };

  useEffect(() => {
    const onHashChange = () => {
      const next = pageFromHash();
      if (next) setPage(next);
    };
    window.addEventListener("hashchange", onHashChange);
    return () => window.removeEventListener("hashchange", onHashChange);
  }, []);

  const navigate = (next: Page) => {
    setPage(next);
    setPageHash(next);
  };

  const refresh = useCallback(async () => {
    try {
      const s = await fetchSnapshot();
      setSnap(s);
      setError(null);

      let exp: ExperimentCurrent = {};
      try {
        exp = await fetchExperimentCurrent();
        setExperiment(exp.experiment_id ? exp : null);
      } catch {
        setExperiment(null);
      }

      if (page === "experiment-config") {
        return;
      }

      if (page === "experiment") {
        const win = experimentChartWindow(exp);
        const tpsMetrics = experimentTpsMetricNames(exp, s?.mode);
        const ts = await queryTimeSeries({
          start_nanos: win.startMs * 1_000_000,
          end_nanos: win.endMs * 1_000_000,
          sample_nanos: computeSampleNanos(win.rangeMs),
          queries: tpsMetrics.map((name) => ({ name })),
        });
        setExperimentTps(collectExperimentTpsPoints(ts.results, tpsMetrics));
        return;
      }

      if (page === "monitor") {
        const rangeMs = rangeToMs(timeRange);
        const formatChartTime = (ms: number) => formatTime(ms, rangeMs);
        const endNanos = Date.now() * 1_000_000;
        const startNanos = endNanos - rangeMs * 1_000_000;
        const sampleNanos = computeSampleNanos(rangeMs);

        setChartWindow({
          startMs: Math.floor(startNanos / 1_000_000),
          endMs: Math.floor(endNanos / 1_000_000),
          rangeMs,
        });
        const sqlTs = await queryTimeSeries({
          start_nanos: startNanos,
          end_nanos: endNanos,
          sample_nanos: sampleNanos,
          queries: buildDriverSqlTsQueries(),
        });
        setDriverSqlCharts(buildDriverSqlCharts(sqlTs.results, formatChartTime));

        // Always refresh the pinned TPS & Errors chart (all JDBC drivers publish jdbc.driver.tps).
        const tpsTs = await queryTimeSeries({
          start_nanos: startNanos,
          end_nanos: endNanos,
          sample_nanos: sampleNanos,
          queries: buildDriverTpsErrorsTsQueries(),
        });
        const tpsSummary = buildDriverTpsErrorsSummary(tpsTs.results, formatChartTime);

        try {
          // Prefer experiment ingest endpoints; UI-local /api/cluster/config often
          // falls back to props.postgresql.local and mislabels MySQL runs.
          const running =
            isTpccRunning(s) || isSysbenchRunning(s) || isTsbsRunning(s);
          if (!running) {
            setBenchmarkContext(null);
          } else if (exp.environment?.connections?.length) {
            const first = exp.environment.connections[0];
            const url = first.url || "";
            const inferred = inferTargetFromJdbcUrl(url);
            const snapDriver =
              typeof s?.jdbc_driver === "string" && s.jdbc_driver.trim()
                ? s.jdbc_driver.trim()
                : undefined;
            setBenchmarkContext({
              driver_type: exp.driver_type,
              benchmark_database: inferred.database || undefined,
              benchmark_endpoints: exp.environment.connections
                .filter((c) => c.url)
                .map((c) => ({ name: c.name || "ep", url: c.url! })),
              jdbc_driver_class:
                first.driver || s?.jdbc_driver_class || inferred.driverClass || undefined,
              jdbc_driver: snapDriver || inferred.driverLabel,
            });
          } else if (s?.jdbc_endpoints?.some((e) => e.url)) {
            const eps = s.jdbc_endpoints.filter((e) => e.url);
            const inferred = inferTargetFromJdbcUrl(eps[0].url!);
            setBenchmarkContext({
              driver_type: exp.driver_type,
              benchmark_database: inferred.database || undefined,
              benchmark_endpoints: eps.map((e) => ({
                name: e.name || `ep-${e.index ?? 0}`,
                url: e.url!,
              })),
              jdbc_driver_class: s.jdbc_driver_class || inferred.driverClass || undefined,
              jdbc_driver: s.jdbc_driver || inferred.driverLabel,
            });
          } else {
            try {
              const ctx = await fetchClusterConfig();
              setBenchmarkContext(ctx);
            } catch {
              setBenchmarkContext(null);
            }
          }
        } catch {
          setBenchmarkContext(null);
        }

        if (s && isTpccMode(s.mode)) {
          const ts = await queryTimeSeries({
            start_nanos: startNanos,
            end_nanos: endNanos,
            sample_nanos: sampleNanos,
            queries: [
              { name: "bmsql.driver.nopm.per.warehouse" },
              { name: "bmsql.driver.nopm.limit" },
              { name: "bmsql.driver.sut.queue.depth" },
              { name: "bmsql.driver.tps" },
            ],
          });
          const byTs = new Map<number, MetricsChartPoint>();
          mergeSeries(byTs, findPoints(ts.results, "bmsql.driver.nopm.per.warehouse"), "nopm", formatChartTime);
          mergeSeries(byTs, findPoints(ts.results, "bmsql.driver.nopm.limit"), "limit", formatChartTime);
          mergeSeries(byTs, findPoints(ts.results, "bmsql.driver.sut.queue.depth"), "queue", formatChartTime);
          mergeSeries(byTs, findPoints(ts.results, "bmsql.driver.tps"), "tps", formatChartTime);
          setTpccChartData(sortedTpccPoints(byTs));
        } else {
          setTpccChartData([]);
        }

        if (s && isSysbenchMode(s.mode)) {
          const ts = await queryTimeSeries({
            start_nanos: startNanos,
            end_nanos: endNanos,
            sample_nanos: sampleNanos,
            queries: buildSysbenchTsQueries(),
          });
          setSysbenchCharts(buildSysbenchCharts(ts.results, formatChartTime));
        } else {
          setSysbenchCharts({ throughput: [], latency: [], summary: tpsSummary });
        }

        if (s && isTsbsMode(s.mode)) {
          const ts = await queryTimeSeries({
            start_nanos: startNanos,
            end_nanos: endNanos,
            sample_nanos: sampleNanos,
            queries: buildTsbsTsQueries(),
          });
          setTsbsCharts(buildTsbsCharts(ts.results, formatChartTime));
        } else {
          setTsbsCharts({ throughput: [], cumulative: [], workers: [] });
        }
      }
    } catch (e) {
      setError(e instanceof Error ? e.message : String(e));
    }
  }, [timeRange, page]);

  useEffect(() => {
    refresh();
    const id = setInterval(refresh, 5000);
    return () => clearInterval(id);
  }, [refresh]);

  useEffect(() => {
    if (pageFromHash()) return;
    fetch("/api/experiments/status")
      .then((r) => r.json())
      .then((status: { standalone_ui?: boolean }) => {
        if (status.standalone_ui) {
          setPage("experiment-config");
          setPageHash("experiment-config");
        }
      })
      .catch(() => {});
  }, []);

  const tpccPageActive = isTpccRunning(snap) || isExperimentDriverRunning(experiment, "tpcc");
  const sysbenchPageActive = isSysbenchRunning(snap) || isExperimentDriverRunning(experiment, "sysbench");
  const tsbsPageActive = isTsbsRunning(snap) || isExperimentDriverRunning(experiment, "tsbs");
  const loadRunning =
    isTpccRunning(snap) || isSysbenchRunning(snap) || isTsbsRunning(snap);
  const tpccSnap = tpccPageSnap(snap);
  const sysbenchSnap = sysbenchPageSnap(snap);
  const tsbsSnap = tsbsPageSnap(snap);
  const tpccBlockedBy = blockingDriverForTpcc(snap);
  const sysbenchBlockedBy = blockingDriverForSysbench(snap);
  const tsbsBlockedBy = blockingDriverForTsbs(snap);
  const monitorTestKind = resolveTestKind(!loadRunning, snap, experiment);
  const experimentActive = isExperimentNavActive(
    experiment?.experiment_id,
    experiment?.phase,
    loadRunning,
  );

  return (
    <div className="app-shell">
      <nav className="sidebar">
        <div className="sidebar-brand">
          <div className="sidebar-title-row">
            <span className="sidebar-title">habench</span>
            <span className="sidebar-version">{APP_VERSION}</span>
          </div>
          <span className="sidebar-subtitle">Monitor</span>
        </div>
        <div className="nav-items">
          <button
            type="button"
            className={`nav-item${page === "monitor" ? " active" : ""}`}
            onClick={() => navigate("monitor")}
          >
            <span className="nav-text">
              <span className="nav-label">发压监控</span>
              <span className="nav-desc">目标 · SQL · 连接 · 驱动统计</span>
            </span>
            {loadRunning && (
              <span className="nav-badge live">运行中</span>
            )}
          </button>
          <button
            type="button"
            className={`nav-item${page === "experiment" ? " active" : ""}`}
            onClick={() => navigate("experiment")}
          >
            <span className="nav-text">
              <span className="nav-label">HA 实验</span>
              <span className="nav-desc">时间线 / RPO·RTO</span>
            </span>
            {experimentActive && <span className="nav-badge live">实验中</span>}
          </button>
          <button
            type="button"
            className={`nav-item${page === "statements" ? " active" : ""}`}
            onClick={() => navigate("statements")}
          >
            <span className="nav-text">
              <span className="nav-label">语句统计</span>
              <span className="nav-desc">SQL 执行时延</span>
            </span>
          </button>
          <button
            type="button"
            className={`nav-item${page === "experiment-config" ? " active" : ""}`}
            onClick={() => navigate("experiment-config")}
          >
            <span className="nav-text">
              <span className="nav-label">实验配置</span>
              <span className="nav-desc">HA / 一键启动</span>
            </span>
          </button>
        </div>
      </nav>

      <div className="main">
        <div className="header">
          <div className="header-title-block">
            <h1>{PAGE_TITLES[page]}</h1>
            {page === "monitor" && (
              <div className="monitor-page-status" aria-live="polite">
                {snap && loadRunning ? (
                  <p className="page-subtitle">
                    压测类型: {snap.mode ?? "—"} · Phase: {snap.phase}
                    {" · "}
                    测试类型: {testKindLabel(monitorTestKind)}
                  </p>
                ) : snap ? (
                  <p className="page-subtitle page-subtitle--hint">
                    暂无发压。请通过「实验配置」启动 TPC-C / Sysbench / TSBS。
                  </p>
                ) : (
                  <p className="page-subtitle">等待状态快照…</p>
                )}
              </div>
            )}
          </div>
        </div>

        {error && <div className="error-banner">{error}</div>}

        <Suspense fallback={<PageFallback />}>
        {page === "monitor" && snap && (
          <MonitorPage
            snap={snap}
            experiment={experiment}
            benchmarkContext={benchmarkContext}
            timeRange={timeRange}
            onTimeRangeChange={setTimeRange}
            chartWindow={chartWindow}
            driverSqlThroughput={driverSqlCharts.throughput}
            driverSqlLatency={driverSqlCharts.latency}
            driverSqlByteTraffic={driverSqlCharts.byteTraffic}
            tpccSnap={tpccSnap}
            tpccChartData={tpccChartData}
            tpccActive={tpccPageActive}
            tpccBlockedBy={tpccBlockedBy}
            loadTpcc={loadTpcc}
            onLoadTpccChange={onLoadTpccChange}
            sysbenchSnap={sysbenchSnap}
            sysbenchSummary={sysbenchCharts.summary}
            sysbenchActive={sysbenchPageActive}
            sysbenchBlockedBy={sysbenchBlockedBy}
            loadSysbench={loadSysbench}
            onLoadSysbenchChange={onLoadSysbenchChange}
            tsbsSnap={tsbsSnap}
            tsbsThroughput={tsbsCharts.throughput}
            tsbsCumulative={tsbsCharts.cumulative}
            tsbsWorkers={tsbsCharts.workers}
            tsbsActive={tsbsPageActive}
            tsbsBlockedBy={tsbsBlockedBy}
            loadTsbs={loadTsbs}
            onLoadTsbsChange={onLoadTsbsChange}
          />
        )}
        {page === "monitor" && !snap && (
          <div className="info-banner">等待状态快照…</div>
        )}
        {page === "statements" && <StatementsPage />}
        {page === "experiment-config" && (
          <ExperimentConfigPage onStarted={() => navigate("experiment")} />
        )}
        {page === "experiment" && (
          <ExperimentPage
            experiment={experiment}
            tpsData={experimentTps}
            formatChartTime={(ms) =>
              formatTime(ms, experimentChartWindow(experiment).rangeMs)
            }
          />
        )}
        </Suspense>
      </div>
    </div>
  );
}
