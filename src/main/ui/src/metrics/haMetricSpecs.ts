export type HaMetricKey = "rto" | "rpo_requests" | "rpo_data" | "consistency";

export interface HaMetricSpec {
  title: string;
  short: string;
  detail: string;
}

export function haMetricSpecs(insertHa: boolean): Record<HaMetricKey, HaMetricSpec> {
  if (insertHa) {
    return {
      rto: {
        title: "RTO",
        short: "单次故障注入 → TPS 恢复",
        detail:
          "每轮故障单独测：inject → 平滑 TPS 回升并稳定 recoveryStableSec（≥稳态×recoveryTpmRatio）的时长。未在 degradeDetectTimeoutSec 内跌破 degradeTpmRatio 则 RTO=0。循环故障取各轮 RTO 的最大值（worst），report.cycle_rto_ms 保留每轮样本；不是首轮 inject 到末轮 recover 的跨度。",
      },
      rpo_requests: {
        title: "记账 INSERT",
        short: "校验窗口内成功写入行数",
        detail:
          "纯 insert HA：每条客户端确认成功的 INSERT 累加（HaInsertAccounting）。用于与库内行数对账，非 baseline−post 事务差。",
      },
      rpo_data: {
        title: "行数偏差",
        short: "|实际总行 − (baseline + 记账)|",
        detail:
          "纯 insert HA：Σ post_rows − Σ (baseline_rows + accounted_inserts) 的绝对值。0 表示库内行数与客户端记账一致。",
      },
      consistency: {
        title: "一致性",
        short: "baseline + 记账 = 库内行数",
        detail:
          "每表 expected = baseline_rows + accounted_inserts，|post_rows − expected| ≤ verify.maxRowDelta。故障前 quiesce 排空在途事务；校验前再次 quiesce 后 COUNT(*)。",
      },
    };
  }

  return {
    rto: {
      title: "RTO",
      short: "单次故障注入 → TPS 恢复",
      detail:
        "每轮故障单独测：inject → 平滑 TPS 回升并稳定 recoveryStableSec。未在 degradeDetectTimeoutSec 内跌破阈值则 RTO=0。循环故障取 worst（最大值），见 report.cycle_rto_ms。",
    },
    rpo_requests: {
      title: "RPO 请求落差",
      short: "baseline − post 成功事务数",
      detail:
        "baseline_success_count − post_success_count（驱动 total_transactions − total_errors 在 STEADY 与 STEADY_POST 时刻采样）。仅当 verify.maxRpoRequests ≥ 0 且 rpo_requests > maxRpoRequests 时一致性失败（默认 -1 不强制）。",
    },
    rpo_data: {
      title: "RPO 数据行差",
      short: "快照表 |Δ行数| 合计",
      detail:
        "snapshot 启用时：各表 |post_rows − baseline_rows| 之和。TPC-C 默认 bmsql_* 表；Sysbench 需配置 sbtest*；TSBS 用 db.cpu。",
    },
    consistency: {
      title: "一致性",
      short: "快照行差 + 可选请求落差",
      detail:
        "verify.enabled 时：各表行差 ≤ maxRowDelta；rpo_requests 仅与 maxRpoRequests 比较（与 maxRowDelta 无关）。未启用 verify 或缺少快照时不判定。",
    },
  };
}
