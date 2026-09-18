import React from "react";
import { ExperimentCurrent, StatusSnapshot, BenchmarkContext } from "../api";
import DriverSqlOverview from "../components/DriverSqlOverview";
import { jdbcEndpointsFromSnap } from "../components/JdbcPoolPanel";
import LoadProgressPanel from "../components/LoadProgressPanel";
import MonitorSummaryRail from "../components/MonitorSummaryRail";
import SysbenchTpsErrorsChart from "../components/SysbenchTpsErrorsChart";
import TimeRangeControls, { TimeRange, formatTime } from "../components/TimeRangeControls";
import { ChartTimeWindow, MetricsChartPoint } from "../metrics/chartTypes";
import { isSysbenchMode } from "../metrics/sysbenchConstants";
import { isTsbsMode } from "../metrics/tsbsConstants";
import {
  isSysbenchRunning,
  isTsbsRunning,
  isTpccMode,
  isTpccRunning,
} from "../metrics/driverStatus";
import TpccPage, { ChartPoint as TpccChartPoint } from "./TpccPage";
import TsbsPage from "./TsbsPage";

interface MonitorPageProps {
  snap: StatusSnapshot;
  experiment: ExperimentCurrent | null;
  benchmarkContext: BenchmarkContext | null;
  timeRange: TimeRange;
  onTimeRangeChange: (range: TimeRange) => void;
  chartWindow: ChartTimeWindow | null;
  driverSqlThroughput: MetricsChartPoint[];
  driverSqlLatency: MetricsChartPoint[];
  driverSqlByteTraffic: MetricsChartPoint[];
  // TPC-C
  tpccSnap: StatusSnapshot;
  tpccChartData: TpccChartPoint[];
  tpccActive: boolean;
  tpccBlockedBy: string | null;
  loadTpcc: boolean;
  onLoadTpccChange: (v: boolean) => void;
  // Sysbench
  sysbenchSnap: StatusSnapshot;
  sysbenchSummary: MetricsChartPoint[];
  sysbenchActive: boolean;
  sysbenchBlockedBy: string | null;
  loadSysbench: boolean;
  onLoadSysbenchChange: (v: boolean) => void;
  // TSBS
  tsbsSnap: StatusSnapshot;
  tsbsThroughput: MetricsChartPoint[];
  tsbsCumulative: MetricsChartPoint[];
  tsbsWorkers: MetricsChartPoint[];
  tsbsActive: boolean;
  tsbsBlockedBy: string | null;
  loadTsbs: boolean;
  onLoadTsbsChange: (v: boolean) => void;
}

export default function MonitorPage(props: MonitorPageProps) {
  const mode = (props.snap.mode ?? "").toUpperCase();
  const driverType = (
    props.benchmarkContext?.driver_type
    || props.experiment?.driver_type
    || props.snap.mode
    || ""
  ).toLowerCase();

  const showTpcc =
    props.tpccActive
    || isTpccRunning(props.snap)
    || isTpccMode(mode)
    || driverType === "tpcc"
    || mode === "LOAD";
  const showSysbench =
    props.sysbenchActive
    || isSysbenchRunning(props.snap)
    || isSysbenchMode(mode)
    || driverType === "sysbench";
  const showTsbs =
    props.tsbsActive
    || isTsbsRunning(props.snap)
    || isTsbsMode(mode)
    || driverType === "tsbs";

  // Prefer the actively running driver section; fall back to configured type.
  let driverSection: "tpcc" | "sysbench" | "tsbs" | "none" = "none";
  if (props.tpccActive || (isTpccMode(mode) && !props.sysbenchActive && !props.tsbsActive)) {
    driverSection = "tpcc";
  } else if (props.sysbenchActive || isSysbenchMode(mode)) {
    driverSection = "sysbench";
  } else if (props.tsbsActive || isTsbsMode(mode)) {
    driverSection = "tsbs";
  } else if (showTpcc && driverType === "tpcc") {
    driverSection = "tpcc";
  } else if (showSysbench && driverType === "sysbench") {
    driverSection = "sysbench";
  } else if (showTsbs && driverType === "tsbs") {
    driverSection = "tsbs";
  } else if (mode === "LOAD") {
    driverSection = "tpcc";
  }

  const poolRows = jdbcEndpointsFromSnap(props.snap);

  const driverSnap =
    driverSection === "tpcc"
      ? props.tpccSnap
      : driverSection === "sysbench"
        ? props.sysbenchSnap
        : driverSection === "tsbs"
          ? props.tsbsSnap
          : props.snap;

  const loadSection: "tpcc" | "sysbench" | "tsbs" =
    driverSection !== "none"
      ? driverSection
      : (() => {
          const dt = (
            props.benchmarkContext?.driver_type
            || props.experiment?.driver_type
            || ""
          ).toLowerCase();
          if (dt === "tpcc" || dt === "tsbs" || dt === "sysbench") {
            return dt;
          }
          return "sysbench";
        })();

  const loadDataEnabled =
    loadSection === "tpcc"
      ? props.loadTpcc || !!props.experiment?.prepare_schema
      : loadSection === "sysbench"
        ? props.loadSysbench || !!props.experiment?.recreate_schema
        : props.loadTsbs;

  const onLoadDataEnabledChange =
    loadSection === "tpcc"
      ? props.onLoadTpccChange
      : loadSection === "sysbench"
        ? props.onLoadSysbenchChange
        : props.onLoadTsbsChange;

  const loadLabel =
    loadSection === "tpcc"
      ? "勾选后写入 prepareSchema：实验启动时若无 warehouse 会先灌数"
      : loadSection === "sysbench"
        ? "勾选后与 recreateSchema 同步：PREPARING 阶段建表并灌数"
        : "TSBS：PREPARING 生成数据；LOADING 阶段 JDBC 批量写入";

  const formatXTick = (ms: number) =>
    formatTime(ms, props.chartWindow?.rangeMs ?? 600_000);

  return (
    <div className="section section--metrics monitor-layout">
      <div className="monitor-layout__load">
        <div className="monitor-load-bar">
          <span className="monitor-load-bar__title">初始数据加载</span>
          <LoadProgressPanel
            variant="bar"
            snap={driverSnap}
            experiment={props.experiment}
            warehousesTarget={driverSnap.warehouses}
            loadLabel={loadLabel}
            enabled={loadDataEnabled}
            onEnabledChange={onLoadDataEnabledChange}
          />
        </div>
      </div>

      <div className="monitor-layout__toolbar">
        <div className="monitor-metrics-intro">
          <p className="cluster-sql-source">
            <span>发压端统计 · 含客户端与网络时延</span>
            <span className="monitor-metrics-help" tabIndex={0}>
              指标说明
              <span className="monitor-metrics-help__panel" role="tooltip">
                <ul className="monitor-metrics-help__list">
                  <li>
                    <strong>TPS / Errors</strong>
                    ：当前负载驱动（TPC-C / Sysbench / TSBS）的事务吞吐与错误速率，由发压进程上报。
                  </li>
                  <li>
                    <strong>SQL ops / s</strong>
                    ：发压端 JDBC 成功执行的 SELECT / INSERT / UPDATE / DELETE 速率（次/秒），与 TPS 同单位；insert-only 时 INSERT ≈ TPS。
                  </li>
                  <li>
                    <strong>SQL Byte Traffic</strong>
                    ：客户端估算流量速率（Bytes In ≈ SQL 文本，Bytes Out ≈ 结果集读取），单位 B/s。
                  </li>
                  <li>
                    <strong>客户端延迟：SQL Max</strong>
                    ：采样窗口内发压端观测到的 SQL 最大时延（毫秒），含 JDBC 与网络，非数据库服务端 P99。
                  </li>
                  <li>
                    右侧概览为压测目标、JDBC 驱动版本、连接占用与驱动摘要；与集群 Console 监控互补，不替代库内指标。
                  </li>
                </ul>
              </span>
            </span>
          </p>
        </div>
        <TimeRangeControls
          className="monitor-time-range"
          timeRange={props.timeRange}
          onChange={props.onTimeRangeChange}
        />
      </div>

      <div className="monitor-layout__charts">
        <SysbenchTpsErrorsChart
          data={props.sysbenchSummary}
          timeWindow={props.chartWindow ?? undefined}
          formatXTick={formatXTick}
        />

        <DriverSqlOverview
          sqlThroughput={props.driverSqlThroughput}
          sqlLatency={props.driverSqlLatency}
          sqlByteTraffic={props.driverSqlByteTraffic}
          timeWindow={props.chartWindow ?? undefined}
          formatXTick={formatXTick}
        />

        <div className="monitor-layout__driver-slot">
          {(driverSection === "tpcc" || driverSection === "tsbs") && (
            <div className="section-heading-inline">
              <h2 className="section-inline-title">发压驱动图表</h2>
              <span className="section-inline-hint">
                当前：{driverSection.toUpperCase()}
              </span>
            </div>
          )}

          {driverSection === "tpcc" && (
            <TpccPage
              snap={props.tpccSnap}
              chartData={props.tpccChartData}
              active={props.tpccActive}
              blockedBy={props.tpccBlockedBy}
              timeWindow={props.chartWindow ?? undefined}
              formatXTick={formatXTick}
              compact
            />
          )}
          {driverSection === "tsbs" && (
            <TsbsPage
              snap={props.tsbsSnap}
              throughputData={props.tsbsThroughput}
              cumulativeData={props.tsbsCumulative}
              workersData={props.tsbsWorkers}
              active={props.tsbsActive}
              blockedBy={props.tsbsBlockedBy}
              experiment={props.experiment}
              timeWindow={props.chartWindow ?? undefined}
              formatXTick={formatXTick}
              compact
            />
          )}
        </div>
      </div>

      <div className="monitor-layout__rail">
        <MonitorSummaryRail
          snap={props.snap}
          driverSnap={driverSnap}
          experiment={props.experiment}
          benchmarkContext={props.benchmarkContext}
          driverType={
            props.benchmarkContext?.driver_type
            ?? props.experiment?.driver_type
            ?? props.snap.mode
          }
          driverSection={driverSection}
          endpoints={poolRows}
          totalOpen={props.snap.jdbc_connections_open_total}
        />
      </div>
    </div>
  );
}
