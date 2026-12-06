#!/usr/bin/env python3
"""Regression checks for report throughput honesty (series ↔ stats)."""

from __future__ import annotations

import importlib.util
import json
import sys
import tempfile
import unittest
from pathlib import Path


def _load_mod():
    path = Path(__file__).resolve().parent / "generate_ha_report.py"
    spec = importlib.util.spec_from_file_location("generate_ha_report", path)
    assert spec and spec.loader
    mod = importlib.util.module_from_spec(spec)
    spec.loader.exec_module(mod)
    return mod


class TpsStatsIntegrityTest(unittest.TestCase):
    @classmethod
    def setUpClass(cls) -> None:
        cls.mod = _load_mod()

    def test_series_extrema(self) -> None:
        series = [(1.0, 10.0), (2.0, 30.0), (3.0, 20.0)]
        ext = self.mod.series_positive_extrema(series)
        assert ext is not None
        self.assertEqual(ext["min"], 10.0)
        self.assertEqual(ext["max"], 30.0)
        self.assertAlmostEqual(ext["avg"], 20.0)
        self.assertEqual(ext["n"], 3.0)

    def test_assert_accepts_matching_stats(self) -> None:
        series = [(1.0, 10.0), (2.0, 30.0), (3.0, 20.0)]
        stats, _, _ = self.mod._tps_stats_and_markers({}, series)
        self.mod.assert_stats_match_series(stats, series)

    def test_assert_rejects_avg_as_peak(self) -> None:
        series = [(1.0, 10.0), (2.0, 30.0), (3.0, 20.0)]
        dirty = {"min": 20.0, "max": 20.0, "avg": 20.0, "n": 3.0}
        with self.assertRaises(SystemExit) as ctx:
            self.mod.assert_stats_match_series(dirty, series)
        self.assertIn("report-integrity", str(ctx.exception))

    def test_load_honest_refuses_missing_extrema(self) -> None:
        self.assertIsNone(self.mod.load_honest_tps_stats_dict({"avg": 100.0, "n": 1}))
        ok = self.mod.load_honest_tps_stats_dict(
            {"avg": 100.0, "min": 80.0, "max": 120.0, "n": 50}
        )
        assert ok is not None
        self.assertEqual(ok["max"], 120.0)

    def test_conclusion_omits_peak_when_missing(self) -> None:
        parts = self.mod.tps_conclusion_metrics(
            {},
            stress=True,
            tps_stats=None,
            tpcc_success={"success_tps_avg": 100.0, "success_tps_max": 0},
        )
        joined = " ".join(parts)
        self.assertIn("平均", joined)
        self.assertNotIn("峰值", joined)

    def test_assert_rejects_forged_flat_stats_vs_series(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            series = [[i * 1000.0, float(10 + i)] for i in range(20)]
            (root / "tps_series.json").write_text(
                json.dumps(series) + "\n", encoding="utf-8"
            )
            dirty = {"min": 20.0, "max": 20.0, "avg": 20.0, "n": 20.0}
            xy = [(float(a), float(b)) for a, b in series]
            with self.assertRaises(SystemExit) as ctx:
                self.mod.assert_stats_match_series(dirty, xy)
            self.assertIn("report-integrity", str(ctx.exception))

    def test_copy_experiment_yaml_into_report(self) -> None:
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            src = root / "src-exp.yaml"
            src.write_text("experiment:\n  name: demo\n", encoding="utf-8")
            report = root / "report_dir"
            dest = self.mod.copy_experiment_yaml_into_report(report, str(src))
            assert dest is not None
            self.assertEqual(dest.name, "experiment.yaml")
            self.assertTrue(dest.is_file())
            self.assertIn("demo", dest.read_text(encoding="utf-8"))

    def test_l2_gate_requires_stats_when_series_present(self) -> None:
        """Mirrors hab_report_l2_lite: series without stats → exit 6."""
        with tempfile.TemporaryDirectory() as td:
            root = Path(td)
            series = [[i * 1000.0, float(10 + i)] for i in range(5)]
            series_path = root / "tps_series.json"
            series_path.write_text(json.dumps(series) + "\n", encoding="utf-8")
            stats_path = root / "tps_stats.json"  # intentionally absent
            code = self._run_l2_snippet(series_path, stats_path)
            self.assertEqual(code, 6)

    @staticmethod
    def _run_l2_snippet(series_path: Path, stats_path: Path) -> int:
        import subprocess

        script = r"""
import json, sys
from pathlib import Path
series_path = Path(sys.argv[1])
stats_path = Path(sys.argv[2])
d = json.loads(series_path.read_text())
points = d if isinstance(d, list) else []
vals = []
for row in points:
    if isinstance(row, (list, tuple)) and len(row) >= 2:
        v = float(row[1])
        if v > 0:
            vals.append(v)
if not vals:
    sys.exit(0)
if not stats_path.is_file():
    sys.exit(6)
sys.exit(0)
"""
        proc = subprocess.run(
            [sys.executable, "-c", script, str(series_path), str(stats_path)],
            check=False,
        )
        return int(proc.returncode)


if __name__ == "__main__":
    unittest.main()
