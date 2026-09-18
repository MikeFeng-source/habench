#!/usr/bin/env python3
"""Database capability registry loader and hard-constraint validator.

Source of truth: config/db-capabilities.yaml

CLI:
  python3 scripts/lib/db_capabilities.py validate
  python3 scripts/lib/db_capabilities.py list [--ha] [--tsbs-formal] [--scene SCENE]
  python3 scripts/lib/db_capabilities.py check --db ID --scene SCENE [--ha] [--goal GOAL]
  python3 scripts/lib/db_capabilities.py policy
"""

from __future__ import annotations

import argparse
import sys
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any, Dict, List, Optional, Sequence, Set


def repo_root() -> Path:
    return Path(__file__).resolve().parents[2]


def default_capabilities_path() -> Path:
    env = Path(__file__).resolve()
    # Prefer repo config/; allow override via HAB_DB_CAPABILITIES
    import os

    override = os.environ.get("HAB_DB_CAPABILITIES", "").strip()
    if override:
        return Path(override)
    return repo_root() / "config" / "db-capabilities.yaml"


@dataclass(frozen=True)
class TransactionsCap:
    enabled: bool
    isolation_levels: List[str] = field(default_factory=list)


@dataclass(frozen=True)
class DbCapability:
    id: str
    display_name: str
    topology: str  # distributed | standalone
    models: List[str]  # relational | timeseries | other
    scenes: List[str]
    transactions: TransactionsCap
    ha: bool
    tsbs_formal: bool
    tsbs_impl: bool
    tsbs_target: str
    notes: str = ""

    @property
    def is_distributed(self) -> bool:
        return self.topology == "distributed"

    def has_model(self, model: str) -> bool:
        return model in self.models


@dataclass
class CapabilityRegistry:
    version: int
    policy: Dict[str, Any]
    scene_rules: Dict[str, Dict[str, Any]]
    goal_rules: Dict[str, Dict[str, Any]]
    aliases: Dict[str, str]
    databases: Dict[str, DbCapability]

    def normalize_id(self, raw: str) -> str:
        key = (raw or "").strip().lower()
        return self.aliases.get(key, key)

    def get(self, db_id: str) -> DbCapability:
        key = self.normalize_id(db_id)
        if key not in self.databases:
            known = ", ".join(sorted(self.databases))
            raise KeyError(f"unknown database {db_id!r}; known: {known}")
        return self.databases[key]

    def list_ids(
        self,
        *,
        ha: Optional[bool] = None,
        tsbs_formal: Optional[bool] = None,
        scene: Optional[str] = None,
        model: Optional[str] = None,
    ) -> List[str]:
        out: List[str] = []
        for db_id, cap in sorted(self.databases.items()):
            if ha is not None and cap.ha != ha:
                continue
            if tsbs_formal is not None and cap.tsbs_formal != tsbs_formal:
                continue
            if model is not None and model not in cap.models:
                continue
            if scene is not None and scene not in cap.scenes:
                continue
            out.append(db_id)
        return out


_REGISTRY: Optional[CapabilityRegistry] = None


def load_registry(path: Optional[Path] = None) -> CapabilityRegistry:
    global _REGISTRY
    cap_path = path or default_capabilities_path()
    try:
        import yaml
    except ImportError as e:
        raise SystemExit(
            "PyYAML required to load db-capabilities.yaml "
            f"(pip install pyyaml): {e}"
        ) from e

    if not cap_path.is_file():
        raise FileNotFoundError(f"db capabilities file not found: {cap_path}")

    with cap_path.open(encoding="utf-8") as f:
        raw = yaml.safe_load(f) or {}

    databases: Dict[str, DbCapability] = {}
    for db_id, entry in (raw.get("databases") or {}).items():
        tx = entry.get("transactions") or {}
        databases[db_id] = DbCapability(
            id=db_id,
            display_name=str(entry.get("display_name") or db_id),
            topology=str(entry.get("topology") or "").strip().lower(),
            models=[str(m).lower() for m in (entry.get("models") or [])],
            scenes=[str(s).lower() for s in (entry.get("scenes") or [])],
            transactions=TransactionsCap(
                enabled=bool(tx.get("enabled", False)),
                isolation_levels=[
                    str(x).lower() for x in (tx.get("isolation_levels") or [])
                ],
            ),
            ha=bool(entry.get("ha", False)),
            tsbs_formal=bool(entry.get("tsbs_formal", False)),
            tsbs_impl=bool(entry.get("tsbs_impl", False)),
            tsbs_target=str(entry.get("tsbs_target") or ""),
            notes=str(entry.get("notes") or ""),
        )

    reg = CapabilityRegistry(
        version=int(raw.get("version") or 1),
        policy=dict(raw.get("policy") or {}),
        scene_rules={
            str(k).lower(): dict(v or {})
            for k, v in (raw.get("scene_rules") or {}).items()
        },
        goal_rules={
            str(k).lower(): dict(v or {})
            for k, v in (raw.get("goal_rules") or {}).items()
        },
        aliases={
            str(k).lower(): str(v).lower()
            for k, v in (raw.get("aliases") or {}).items()
        },
        databases=databases,
    )
    if path is None:
        _REGISTRY = reg
    return reg


def get_registry() -> CapabilityRegistry:
    if _REGISTRY is None:
        return load_registry()
    return _REGISTRY


class CapabilityViolation(Exception):
    """Hard constraint violation."""


def _models_ok(cap: DbCapability, required: Sequence[str]) -> bool:
    need = {str(m).lower() for m in required}
    have = set(cap.models)
    return bool(need & have)


def validate_registry(reg: CapabilityRegistry) -> List[str]:
    """Return list of internal consistency errors (empty = ok)."""
    errors: List[str] = []
    ha_topo = str(reg.policy.get("ha_requires_topology") or "distributed")
    tsbs_model = str(reg.policy.get("tsbs_formal_requires_model") or "timeseries")
    tx_model = str(reg.policy.get("transaction_requires_model") or "relational")

    for db_id, cap in reg.databases.items():
        if cap.topology not in ("distributed", "standalone"):
            errors.append(f"{db_id}: topology must be distributed|standalone")
        if not cap.models:
            errors.append(f"{db_id}: models must be non-empty")
        for m in cap.models:
            if m not in ("relational", "timeseries", "other"):
                errors.append(f"{db_id}: unknown model {m!r}")
        if cap.ha and cap.topology != ha_topo:
            errors.append(
                f"{db_id}: ha=true requires topology={ha_topo} (got {cap.topology})"
            )
        if not cap.ha and cap.topology == "distributed":
            # allowed (e.g. not yet wired) but warn-as-error for formal matrix completeness?
            pass
        if cap.topology == "standalone" and cap.ha:
            errors.append(f"{db_id}: standalone cannot have ha=true")
        if cap.tsbs_formal and tsbs_model not in cap.models:
            errors.append(
                f"{db_id}: tsbs_formal=true requires model {tsbs_model}"
            )
        if "tsbs" in cap.scenes and tsbs_model not in cap.models:
            errors.append(f"{db_id}: scenes includes tsbs but models lack {tsbs_model}")
        for scene in cap.scenes:
            rule = reg.scene_rules.get(scene)
            if rule is None:
                errors.append(f"{db_id}: scene {scene!r} not in scene_rules")
                continue
            req = rule.get("requires_models") or []
            if req and not _models_ok(cap, req):
                errors.append(
                    f"{db_id}: scene {scene} requires models {req}, have {cap.models}"
                )
        if cap.transactions.enabled and tx_model not in cap.models:
            errors.append(
                f"{db_id}: transactions.enabled requires model {tx_model}"
            )
        if cap.transactions.enabled and not cap.transactions.isolation_levels:
            errors.append(f"{db_id}: transactions.enabled but isolation_levels empty")
        # Derive: relational scenes should not appear on pure timeseries
        for scene in ("sysbench", "tpcc", "jmeter"):
            if scene in cap.scenes and "relational" not in cap.models:
                errors.append(
                    f"{db_id}: scene {scene} requires relational model"
                )
    # Require disk_compression metadata on every product (compare goal)
    try:
        import yaml

        with default_capabilities_path().open(encoding="utf-8") as f:
            raw_root = yaml.safe_load(f) or {}
        for db_id, entry in (raw_root.get("databases") or {}).items():
            dc = entry.get("disk_compression") if isinstance(entry, dict) else None
            if not isinstance(dc, dict):
                errors.append(f"{db_id}: missing disk_compression section")
            elif "supported" not in dc or "formal_compare" not in dc:
                errors.append(
                    f"{db_id}: disk_compression needs supported + formal_compare"
                )
    except Exception as e:
        errors.append(f"disk_compression metadata check failed: {e}")
    return errors


def check_experiment(
    db: str,
    scene: str,
    *,
    ha: bool = False,
    goals: Optional[Sequence[str]] = None,
    allow_impl_tsbs: bool = False,
    formal_compare: bool = True,
    registry: Optional[CapabilityRegistry] = None,
) -> None:
    """Raise CapabilityViolation if the request violates hard constraints."""
    reg = registry or get_registry()
    try:
        cap = reg.get(db)
    except KeyError as e:
        raise CapabilityViolation(str(e)) from e

    scene_l = (scene or "").strip().lower()
    if scene_l not in reg.scene_rules:
        raise CapabilityViolation(
            f"unknown scene {scene!r}; known: {', '.join(sorted(reg.scene_rules))}"
        )

    rule = reg.scene_rules[scene_l]
    impl_tsbs_smoke = (
        allow_impl_tsbs and scene_l == "tsbs" and cap.tsbs_impl
    )

    req_models = rule.get("requires_models") or []
    if req_models and not _models_ok(cap, req_models) and not impl_tsbs_smoke:
        raise CapabilityViolation(
            f"database {cap.id} models={cap.models} cannot run scene {scene_l} "
            f"(requires one of {req_models}). "
            f"Hint: TDengine/Influx/IoTDB are timeseries-only; "
            f"TiDB/MySQL/... are relational-only."
        )

    if scene_l not in cap.scenes and not impl_tsbs_smoke:
        raise CapabilityViolation(
            f"database {cap.id} does not allow scene {scene_l}; "
            f"allowed scenes: {cap.scenes or '(none)'}"
        )

    # TSBS formal matrix
    if scene_l == "tsbs" or rule.get("formal_matrix"):
        if formal_compare and not cap.tsbs_formal and not impl_tsbs_smoke:
            raise CapabilityViolation(
                f"database {cap.id} is not in the formal TSBS matrix "
                f"(tsbs_formal=false; models={cap.models}). "
                f"TSBS formal compare is timeseries products only. "
                f"Use --allow-impl-tsbs for implementation smoke if tsbs_impl=true."
            )
        if not cap.tsbs_impl and not cap.tsbs_formal:
            raise CapabilityViolation(
                f"database {cap.id} has no TSBS loader (tsbs_impl=false)"
            )
        if scene_l == "tsbs" and not (cap.tsbs_target or "").strip():
            if not impl_tsbs_smoke:
                raise CapabilityViolation(
                    f"database {cap.id} has empty tsbs_target (loader not ready)"
                )

    # HA
    if ha:
        if not cap.ha or not cap.is_distributed:
            raise CapabilityViolation(
                f"database {cap.id} is not HA-eligible "
                f"(topology={cap.topology}, ha={cap.ha}). "
                f"Formal HA reports are distributed databases only."
            )

    for goal in goals or []:
        g = goal.strip().lower()
        if not g:
            continue
        gr = reg.goal_rules.get(g)
        if gr is None:
            raise CapabilityViolation(
                f"unknown goal {goal!r}; known: {', '.join(sorted(reg.goal_rules))}"
            )
        if gr.get("always"):
            continue
        req_topo = gr.get("requires_topology")
        if req_topo and cap.topology != req_topo:
            raise CapabilityViolation(
                f"goal {g} requires topology={req_topo}, {cap.id} is {cap.topology}"
            )
        req_m = gr.get("requires_models") or []
        if req_m and not _models_ok(cap, req_m):
            raise CapabilityViolation(
                f"goal {g} requires models {req_m}, {cap.id} has {cap.models}"
            )
        if gr.get("requires_transactions") and not cap.transactions.enabled:
            raise CapabilityViolation(
                f"goal {g} (transaction/Jepsen) requires transactions.enabled; "
                f"{cap.id} has transactions.enabled=false. "
                f"Only relational databases allow transaction verification."
            )


def policy_blurb(reg: Optional[CapabilityRegistry] = None) -> str:
    reg = reg or get_registry()
    lines = list(reg.policy.get("summary") or [])
    return "\n".join(f"- {x}" for x in lines)


def _cmd_validate(_: argparse.Namespace) -> int:
    reg = load_registry()
    errs = validate_registry(reg)
    if errs:
        print("db-capabilities validation FAILED:", file=sys.stderr)
        for e in errs:
            print(f"  - {e}", file=sys.stderr)
        return 1
    print(f"OK: {len(reg.databases)} databases in {default_capabilities_path()}")
    return 0


def _cmd_list(args: argparse.Namespace) -> int:
    reg = load_registry()
    ids = reg.list_ids(
        ha=True if args.ha else None,
        tsbs_formal=True if args.tsbs_formal else None,
        scene=args.scene,
        model=args.model,
    )
    for db_id in ids:
        cap = reg.databases[db_id]
        print(
            f"{db_id}\t{cap.topology}\t{','.join(cap.models)}\t"
            f"scenes={','.join(cap.scenes)}\tha={cap.ha}\t"
            f"tsbs_formal={cap.tsbs_formal}"
        )
    return 0


def _cmd_check(args: argparse.Namespace) -> int:
    reg = load_registry()
    goals = [g for g in (args.goal or []) if g]
    try:
        check_experiment(
            args.db,
            args.scene,
            ha=bool(args.ha),
            goals=goals,
            allow_impl_tsbs=bool(args.allow_impl_tsbs),
            formal_compare=not bool(args.allow_impl_tsbs),
            registry=reg,
        )
    except CapabilityViolation as e:
        print(f"REJECT: {e}", file=sys.stderr)
        return 1
    cap = reg.get(args.db)
    print(
        f"ALLOW: db={cap.id} scene={args.scene} ha={bool(args.ha)} "
        f"models={cap.models} topology={cap.topology}"
    )
    return 0


def _cmd_policy(_: argparse.Namespace) -> int:
    reg = load_registry()
    print(policy_blurb(reg))
    return 0


def main(argv: Optional[Sequence[str]] = None) -> int:
    p = argparse.ArgumentParser(description="Habench DB capability rules")
    sub = p.add_subparsers(dest="cmd", required=True)

    sp = sub.add_parser("validate", help="Validate registry internal consistency")
    sp.set_defaults(func=_cmd_validate)

    sp = sub.add_parser("list", help="List databases (optional filters)")
    sp.add_argument("--ha", action="store_true", help="Only HA-eligible")
    sp.add_argument("--tsbs-formal", action="store_true", help="Only formal TSBS")
    sp.add_argument("--scene", default=None)
    sp.add_argument("--model", default=None, choices=["relational", "timeseries", "other"])
    sp.set_defaults(func=_cmd_list)

    sp = sub.add_parser("check", help="Check db×scene×ha×goal against rules")
    sp.add_argument("--db", required=True)
    sp.add_argument("--scene", required=True)
    sp.add_argument("--ha", action="store_true")
    sp.add_argument("--goal", action="append", default=[])
    sp.add_argument(
        "--allow-impl-tsbs",
        action="store_true",
        help="Allow tsbs_impl smoke outside formal TSBS matrix",
    )
    sp.set_defaults(func=_cmd_check)

    sp = sub.add_parser("policy", help="Print hard-constraint summary")
    sp.set_defaults(func=_cmd_policy)

    args = p.parse_args(argv)
    return int(args.func(args))


if __name__ == "__main__":
    sys.exit(main())
