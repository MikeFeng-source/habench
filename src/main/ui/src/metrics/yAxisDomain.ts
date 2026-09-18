/** Nice upper bound for chart Y domain (never below `floor`). */
export function niceYMax(rawMax: number, floor = 1): number {
  if (!Number.isFinite(rawMax) || rawMax <= 0) {
    return floor;
  }
  const padded = rawMax * 1.12;
  const magnitude = 10 ** Math.floor(Math.log10(padded));
  const nice = Math.ceil(padded / magnitude) * magnitude;
  return Math.max(floor, nice);
}

/** Max numeric value across all series keys except time labels. */
export function maxNumericInRows(
  data: object[],
  skipKeys: ReadonlySet<string> = new Set(["t", "ts"]),
): number {
  let max = 0;
  for (const row of data) {
    for (const [key, value] of Object.entries(row as Record<string, unknown>)) {
      if (skipKeys.has(key)) continue;
      const n = Number(value);
      if (Number.isFinite(n) && n > max) {
        max = n;
      }
    }
  }
  return max;
}

/** Max among an explicit set of series keys. */
export function maxNumericForKeys(data: object[], keys: ReadonlyArray<string>): number {
  let max = 0;
  for (const row of data) {
    const rec = row as Record<string, unknown>;
    for (const key of keys) {
      const n = Number(rec[key]);
      if (Number.isFinite(n) && n > max) {
        max = n;
      }
    }
  }
  return max;
}
