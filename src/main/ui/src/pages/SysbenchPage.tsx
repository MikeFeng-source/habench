import { ExperimentCurrent, StatusSnapshot } from "../api";

interface SysbenchPageProps {
  snap: StatusSnapshot;
  active: boolean;
  blockedBy?: string | null;
  experiment?: ExperimentCurrent | null;
}

/** Sysbench status banners only — TPS/Errors chart lives at monitor page top;
 *  OLTP Throughput / EWMA latency charts are temporarily hidden. */
export default function SysbenchPage({
  active,
  blockedBy,
  experiment,
}: SysbenchPageProps) {
  return (
    <>
      {blockedBy && (
        <div className="info-banner">
          当前正在运行 {blockedBy}，Sysbench 指标不可用。
        </div>
      )}

      {!blockedBy && !active && experiment?.phase !== "PREPARING" && (
        <div className="info-banner">
          当前未运行 Sysbench 发压。摘要与初始加载见右侧栏；TPS / Errors 见页面上方。
        </div>
      )}
    </>
  );
}
