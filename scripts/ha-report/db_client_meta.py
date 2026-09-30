"""Database product version + JDBC/HTTP client metadata for ha reports.

Used by generate_ha_report.py / evidence_export.py so every report records:
  - database version (SSH probe → lab matrix fallback)
  - JDBC artifact coordinates / driver class (from connection + pom.xml)
"""
from __future__ import annotations

import re
import xml.etree.ElementTree as ET
from pathlib import Path
from typing import Any, Dict, List, Optional, Tuple

# Lab matrix snapshot (2026-09-29). Used only when live collect_db_version fails.
# Strings are chosen to pass sanitize_db_version() product checks.
LAB_DB_VERSIONS: Dict[str, str] = {
    "PostgreSQL": "16.4",
    "MySQL": "8.0.41",
    "TiDB": "8.0.11-TiDB-v8.5.0",
    "KaiwuDB": "KaiwuDB CCLV3.2.2_BETA1-325-ga9bf6d7a4f",
    "OceanBase": "OceanBase 4.5.0.0",
    "CockroachDB": "CockroachDB v25.4.3",
    "YugabyteDB": "YugabyteDB 2026.1.0.0",
    "TDengine": "TDengine 3.3.6.13",
    "IoTDB": "Apache IoTDB 2.0.10",
    "InfluxDB": "InfluxDB 3 Core 3.11.2",
}

# Default client driver when connection.driver is empty / ambiguous.
# Versions filled from pom.xml when available; else POM_FALLBACK_VERSIONS.
JDBC_BY_PRODUCT: Dict[str, Dict[str, str]] = {
    "PostgreSQL": {
        "group_id": "org.postgresql",
        "artifact_id": "postgresql",
        "driver_class": "org.postgresql.Driver",
        "protocol": "jdbc:postgresql",
    },
    "MySQL": {
        "group_id": "mysql",
        "artifact_id": "mysql-connector-java",
        "driver_class": "com.mysql.cj.jdbc.Driver",
        "protocol": "jdbc:mysql",
    },
    "TiDB": {
        "group_id": "mysql",
        "artifact_id": "mysql-connector-java",
        "driver_class": "com.mysql.cj.jdbc.Driver",
        "protocol": "jdbc:mysql",
    },
    "OceanBase": {
        "group_id": "mysql",
        "artifact_id": "mysql-connector-java",
        "driver_class": "com.mysql.cj.jdbc.Driver",
        "protocol": "jdbc:mysql",
    },
    "KaiwuDB": {
        "group_id": "org.postgresql",
        "artifact_id": "postgresql",
        "driver_class": "org.postgresql.Driver",
        "protocol": "jdbc:postgresql",
    },
    "CockroachDB": {
        "group_id": "org.postgresql",
        "artifact_id": "postgresql",
        "driver_class": "org.postgresql.Driver",
        "protocol": "jdbc:postgresql",
    },
    "YugabyteDB": {
        "group_id": "org.postgresql",
        "artifact_id": "postgresql",
        "driver_class": "org.postgresql.Driver",
        "protocol": "jdbc:postgresql",
    },
    "TDengine": {
        "group_id": "com.taosdata.jdbc",
        "artifact_id": "taos-jdbcdriver",
        "driver_class": "com.taosdata.jdbc.rs.RestfulDriver",
        "protocol": "jdbc:TAOS-RS",
    },
    "IoTDB": {
        "group_id": "org.apache.iotdb",
        "artifact_id": "iotdb-jdbc",
        "driver_class": "org.apache.iotdb.jdbc.IoTDBDriver",
        "protocol": "jdbc:iotdb",
    },
    "InfluxDB": {
        "group_id": "",
        "artifact_id": "",
        "driver_class": "",
        "protocol": "http",
        "note": "InfluxDB 3 HTTP API (Bearer token); not JDBC",
    },
}

# Align with habench/pom.xml when pom cannot be read.
POM_FALLBACK_VERSIONS: Dict[Tuple[str, str], str] = {
    ("org.postgresql", "postgresql"): "42.7.1",
    ("mysql", "mysql-connector-java"): "8.0.23",
    ("com.taosdata.jdbc", "taos-jdbcdriver"): "3.2.11",
    ("org.apache.iotdb", "iotdb-jdbc"): "2.0.11",
    ("org.mariadb.jdbc", "mariadb-java-client"): "2.7.2",
}

DRIVER_CLASS_TO_ARTIFACT: Dict[str, Tuple[str, str]] = {
    "org.postgresql.Driver": ("org.postgresql", "postgresql"),
    "com.mysql.cj.jdbc.Driver": ("mysql", "mysql-connector-java"),
    "com.mysql.jdbc.Driver": ("mysql", "mysql-connector-java"),
    "org.mariadb.jdbc.Driver": ("org.mariadb.jdbc", "mariadb-java-client"),
    "com.taosdata.jdbc.rs.RestfulDriver": ("com.taosdata.jdbc", "taos-jdbcdriver"),
    "com.taosdata.jdbc.TSDBDriver": ("com.taosdata.jdbc", "taos-jdbcdriver"),
    "com.taosdata.jdbc.ws.WebSocketDriver": ("com.taosdata.jdbc", "taos-jdbcdriver"),
    "org.apache.iotdb.jdbc.IoTDBDriver": ("org.apache.iotdb", "iotdb-jdbc"),
}


def normalize_product_name(name: str) -> str:
    n = (name or "").strip()
    if not n or n in ("—", "-"):
        return ""
    low = n.lower()
    aliases = {
        "postgresql": "PostgreSQL",
        "postgres": "PostgreSQL",
        "mysql": "MySQL",
        "tidb": "TiDB",
        "kaiwudb": "KaiwuDB",
        "kaiwu": "KaiwuDB",
        "kwbase": "KaiwuDB",
        "oceanbase": "OceanBase",
        "cockroachdb": "CockroachDB",
        "cockroach": "CockroachDB",
        "yugabytedb": "YugabyteDB",
        "yugabyte": "YugabyteDB",
        "tdengine": "TDengine",
        "taos": "TDengine",
        "iotdb": "IoTDB",
        "apache iotdb": "IoTDB",
        "influxdb": "InfluxDB",
        "influx": "InfluxDB",
    }
    return aliases.get(low, n)


def find_repo_root(start: Optional[Path] = None) -> Optional[Path]:
    cur = (start or Path(__file__).resolve()).resolve()
    for p in [cur, *cur.parents]:
        if (p / "pom.xml").is_file():
            return p
    return None


def parse_pom_dependency_versions(pom_path: Path) -> Dict[Tuple[str, str], str]:
    """Parse groupId:artifactId → version from Maven pom.xml (direct deps)."""
    out: Dict[Tuple[str, str], str] = {}
    if not pom_path.is_file():
        return out
    try:
        tree = ET.parse(pom_path)
        root = tree.getroot()
    except (OSError, ET.ParseError):
        return out
    ns = ""
    if root.tag.startswith("{"):
        ns = root.tag.split("}")[0] + "}"
    for dep in root.iter(f"{ns}dependency"):
        g = (dep.findtext(f"{ns}groupId") or "").strip()
        a = (dep.findtext(f"{ns}artifactId") or "").strip()
        v = (dep.findtext(f"{ns}version") or "").strip()
        if g and a and v and not v.startswith("${"):
            out[(g, a)] = v
    return out


_POM_CACHE: Optional[Dict[Tuple[str, str], str]] = None


def pom_versions(repo_root: Optional[Path] = None) -> Dict[Tuple[str, str], str]:
    global _POM_CACHE
    if _POM_CACHE is not None:
        return _POM_CACHE
    root = repo_root or find_repo_root()
    parsed: Dict[Tuple[str, str], str] = {}
    if root:
        parsed = parse_pom_dependency_versions(root / "pom.xml")
    # Prefer pom; fill gaps from fallback.
    merged = dict(POM_FALLBACK_VERSIONS)
    merged.update(parsed)
    _POM_CACHE = merged
    return merged


def resolve_jdbc_artifact(
    product: str,
    driver_class: str = "",
    jdbc_url: str = "",
    repo_root: Optional[Path] = None,
) -> Dict[str, Any]:
    """Resolve JDBC/HTTP client metadata for a product / connection."""
    product = normalize_product_name(product)
    dc = (driver_class or "").strip()
    url = (jdbc_url or "").lower()

    group_id = ""
    artifact_id = ""
    protocol = ""
    note = ""

    if dc in DRIVER_CLASS_TO_ARTIFACT:
        group_id, artifact_id = DRIVER_CLASS_TO_ARTIFACT[dc]
    elif product in JDBC_BY_PRODUCT:
        spec = JDBC_BY_PRODUCT[product]
        group_id = spec.get("group_id") or ""
        artifact_id = spec.get("artifact_id") or ""
        dc = dc or (spec.get("driver_class") or "")
        protocol = spec.get("protocol") or ""
        note = spec.get("note") or ""
    elif "taos-rs" in url or "taos://" in url:
        group_id, artifact_id = "com.taosdata.jdbc", "taos-jdbcdriver"
        dc = dc or "com.taosdata.jdbc.rs.RestfulDriver"
        protocol = "jdbc:TAOS-RS"
        product = product or "TDengine"
    elif "iotdb" in url:
        group_id, artifact_id = "org.apache.iotdb", "iotdb-jdbc"
        dc = dc or "org.apache.iotdb.jdbc.IoTDBDriver"
        protocol = "jdbc:iotdb"
        product = product or "IoTDB"
    elif url.startswith("http://") or url.startswith("https://"):
        product = product or "InfluxDB"
        protocol = "http"
        note = "HTTP API (not JDBC)"

    if product in JDBC_BY_PRODUCT and not protocol:
        protocol = JDBC_BY_PRODUCT[product].get("protocol") or ""
        note = note or JDBC_BY_PRODUCT[product].get("note") or ""
        if not dc:
            dc = JDBC_BY_PRODUCT[product].get("driver_class") or ""
        if not group_id:
            group_id = JDBC_BY_PRODUCT[product].get("group_id") or ""
            artifact_id = JDBC_BY_PRODUCT[product].get("artifact_id") or ""

    versions = pom_versions(repo_root)
    version = ""
    version_source = ""
    if group_id and artifact_id:
        if (group_id, artifact_id) in versions:
            version = versions[(group_id, artifact_id)]
            # Distinguish live pom parse vs baked-in fallback.
            root = repo_root or find_repo_root()
            parsed = parse_pom_dependency_versions(root / "pom.xml") if root else {}
            version_source = "pom.xml" if (group_id, artifact_id) in parsed else "pom_fallback"

    maven_coord = ""
    if group_id and artifact_id and version:
        maven_coord = f"{group_id}:{artifact_id}:{version}"
    elif group_id and artifact_id:
        maven_coord = f"{group_id}:{artifact_id}"

    return {
        "product": product or "",
        "driver_class": dc or "",
        "group_id": group_id,
        "artifact_id": artifact_id,
        "version": version,
        "maven_coordinate": maven_coord,
        "protocol": protocol,
        "note": note,
        "version_source": version_source,
    }


def lab_fallback_version(product: str) -> str:
    key = normalize_product_name(product)
    return LAB_DB_VERSIONS.get(key, "")


def apply_lab_version_fallback(
    product: str,
    version: str,
    *,
    allow: bool = True,
) -> Tuple[str, str]:
    """Return (version, source). source is 'lab_matrix' when fallback applied."""
    if (version or "").strip() and (version or "").strip() not in ("—", "-"):
        return version.strip(), "collected"
    if not allow:
        return "", ""
    fb = lab_fallback_version(product)
    if fb:
        return fb, "lab_matrix"
    return "", ""


def first_connection(env: dict) -> Dict[str, Any]:
    for c in env.get("connections") or []:
        if isinstance(c, dict) and (c.get("url") or c.get("driver")):
            return c
    return {}


def build_client_meta(
    product: str,
    env: Optional[dict] = None,
    *,
    db_version: str = "",
    version_source: str = "",
    repo_root: Optional[Path] = None,
) -> Dict[str, Any]:
    """Assemble client + database metadata block for report / evidence."""
    env = env or {}
    conn = first_connection(env)
    jdbc_url = str(conn.get("url") or "")
    driver_class = str(conn.get("driver") or "")
    jdbc = resolve_jdbc_artifact(product, driver_class, jdbc_url, repo_root=repo_root)
    product = normalize_product_name(product or jdbc.get("product") or "")

    ver = (db_version or "").strip()
    src = (version_source or "").strip()
    if not ver or ver in ("—", "-"):
        ver, src = apply_lab_version_fallback(product, ver)

    return {
        "database_name": product,
        "database_version": ver,
        "database_version_source": src or ("collected" if ver else ""),
        "connection_strategy": str(env.get("connection_strategy") or ""),
        "jdbc_url": jdbc_url,
        "jdbc_driver_class": jdbc.get("driver_class") or driver_class,
        "jdbc_maven_coordinate": jdbc.get("maven_coordinate") or "",
        "jdbc_group_id": jdbc.get("group_id") or "",
        "jdbc_artifact_id": jdbc.get("artifact_id") or "",
        "jdbc_driver_version": jdbc.get("version") or "",
        "jdbc_protocol": jdbc.get("protocol") or "",
        "jdbc_note": jdbc.get("note") or "",
        "jdbc_version_source": jdbc.get("version_source") or "",
    }


def client_meta_report_rows(client: Dict[str, Any]) -> List[List[str]]:
    """Rows for report.md §2 database table (产品与驱动)."""
    rows: List[List[str]] = [
        ["数据库名称", client.get("database_name") or "—"],
        ["数据库版本", client.get("database_version") or "—"],
    ]
    src = client.get("database_version_source") or ""
    if src == "lab_matrix":
        rows.append(
            [
                "版本来源",
                "实验室矩阵默认（本次未采集到 SSH 版本；见 DB-VERSIONS-AND-CONFIG.md）",
            ]
        )
    elif src == "collected":
        rows.append(["版本来源", "SSH/探针采集"])
    rows.append(["连接策略", client.get("connection_strategy") or "—"])
    jdbc_url = client.get("jdbc_url") or ""
    rows.append(["JDBC / 连接 URL", f"`{jdbc_url}`" if jdbc_url else "—"])
    coord = client.get("jdbc_maven_coordinate") or ""
    if coord:
        rows.append(["JDBC 驱动（Maven）", f"`{coord}`"])
    elif client.get("jdbc_note"):
        rows.append(["客户端协议", client.get("jdbc_note") or "—"])
    dc = client.get("jdbc_driver_class") or ""
    if dc:
        rows.append(["JDBC 驱动类", f"`{dc}`"])
    proto = client.get("jdbc_protocol") or ""
    if proto and proto != "http":
        rows.append(["协议", proto])
    return rows
