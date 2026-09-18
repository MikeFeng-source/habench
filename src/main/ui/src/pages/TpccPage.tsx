import { formatMetricFixed1 } from "../metrics/formatMetric";
import { Line } from "recharts";
import { StatusSnapshot } from "../api";
import MetricLineChart from "../components/MetricLineChart";
import { ChartTimeWindow } from "../metrics/chartTypes";

const TX_TYPES = ["NEW_ORDER", "PAYMENT", "ORDER_STATUS", "STOCK_LEVEL", "DELIVERY", "DELIVERY_BG"];
const P90_LIMITS: Record<string, number> = {
  NEW_ORDER: 5,
  PAYMENT: 5,
  ORDER_STATUS: 5,
  STOCK_LEVEL: 20,
  DELIVERY: 5,
  DELIVERY_BG: 85,
};

export interface ChartPoint {
  t: string;
  ts?: number;
  nopm?: number;
  limit?: number;
  queue?: number;
  tps?: number;
}

interface TpccPageProps {
  snap: StatusSnapshot;
  chartData: ChartPoint[];
  active: boolean;
  blockedBy?: string | null;
  timeWindow?: ChartTimeWindow;
  formatXTick?: (ms: number) => string;
  /** Hide idle/blocked banners (unified monitor page). */
  compact?: boolean;
}

export default function TpccPage({
  snap,
  chartData,
  active,
  blockedBy,
  timeWindow,
  formatXTick,
  compact = false,
}: TpccPageProps) {
  const showMetrics = !blockedBy;

  return (
    <>
      {!compact && blockedBy && (
        <div className="info-banner">
          当前正在运行 {blockedBy} 发压，TPC-C 指标不可用。
        </div>
      )}

      {!compact && !blockedBy && !active && (
        <div className="info-banner">
          当前未运行 TPC-C 发压。摘要与初始加载见右侧栏。
        </div>
      )}

      {showMetrics && (
        <div className="charts">
          <div className="chart-panel">
            <h2>tpmC / NOPM per Warehouse vs 12.86 Limit</h2>
            <MetricLineChart data={chartData} timeWindow={timeWindow} formatXTick={formatXTick}>
              <Line type="monotone" dataKey="nopm" name="tpmC/W" stroke="#0788ff" dot={false} strokeWidth={2} />
              <Line type="monotone" dataKey="limit" name="Limit" stroke="#ff3b4e" dot={false} strokeDasharray="4 4" strokeWidth={2} />
            </MetricLineChart>
          </div>
          <div className="chart-panel">
            <h2>TPS &amp; SUT Queue Depth</h2>
            <MetricLineChart data={chartData} timeWindow={timeWindow} formatXTick={formatXTick}>
              <Line type="monotone" dataKey="tps" name="TPS" stroke="#37a806" dot={false} strokeWidth={2} />
              <Line type="monotone" dataKey="queue" name="Queue" stroke="#F2BE2C" dot={false} strokeWidth={2} />
            </MetricLineChart>
          </div>
          <div className="chart-panel chart-panel--table" style={{ gridColumn: "1 / -1" }}>
            <h2>Transaction Latency (seconds, EWMA)</h2>
            <table className="latency-table">
              <thead>
                <tr>
                  <th>Type</th>
                  <th>EWMA Latency</th>
                  <th>TPC-C Limit</th>
                  <th>Count</th>
                  <th>Status</th>
                </tr>
              </thead>
              <tbody>
                {TX_TYPES.map((tt) => {
                  const ewma = snap.ewma_latency_sec?.[tt] ?? 0;
                  const limit = P90_LIMITS[tt];
                  const ok = ewma <= limit || ewma === 0;
                  return (
                    <tr key={tt}>
                      <td>{tt}</td>
                      <td>{formatMetricFixed1(ewma)}</td>
                      <td>{limit}s</td>
                      <td>{snap.tx_count_by_type?.[tt] ?? 0}</td>
                      <td style={{ color: ok ? "#37a806" : "#ff3b4e" }}>{ok ? "OK" : "BREACH"}</td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </>
  );
}
