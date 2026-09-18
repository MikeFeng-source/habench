import type { ExperimentCurrent, StatusSnapshot } from "../api";

export type TestKind = "steady" | "stress" | "IDLE";

/** Chinese label for overview / monitor subtitle. */
export function testKindLabel(kind: TestKind): string {
  if (kind === "steady") return "稳态测试";
  if (kind === "stress") return "压力测试";
  return "IDLE";
}

/**
 * Steady = rate-limited (governor enabled + targetTps &gt; 0).
 * Stress = unlimited full-speed baseline.
 */
export function resolveTestKind(
  idle: boolean,
  snap: StatusSnapshot | null | undefined,
  experiment: ExperimentCurrent | null | undefined,
): TestKind {
  if (idle) {
    return "IDLE";
  }
  const fromSnap = (snap?.test_kind || "").trim().toLowerCase();
  if (fromSnap === "steady" || fromSnap === "stress") {
    return fromSnap;
  }
  const fromExp = (experiment?.test_kind || "").trim().toLowerCase();
  if (fromExp === "steady" || fromExp === "stress") {
    return fromExp;
  }
  const gov = experiment?.governor;
  if (gov && gov.enabled && Number(gov.targetTps) > 0) {
    return "steady";
  }
  if (
    experiment?.driver_type?.toLowerCase() === "tpcc" &&
    gov?.enabled
  ) {
    return "steady";
  }
  return "stress";
}
