import React from "react";
import { ConnectionForm, ExperimentForm, ExperimentUpdate } from "./types";

interface ConnectionsSectionProps {
  exp: ExperimentForm;
  update: ExperimentUpdate;
}

const HA_QUERY_DEFAULTS: Record<string, string> = {
  sslmode: "disable",
  loadBalanceHosts: "true",
  targetServerType: "any",
  connectTimeout: "2",
  loginTimeout: "2",
  socketTimeout: "30",
};

function parsePgUrl(url: string): { hosts: string[]; path: string; query: Record<string, string> } | null {
  const m = url.trim().match(/^(jdbc:postgresql:\/\/)([^/?]+)(\/[^?]*)?(\?.*)?$/i);
  if (!m) return null;
  const hosts = m[2]
    .split(",")
    .map((h) => h.trim())
    .filter(Boolean);
  const path = m[3] || "/";
  const query: Record<string, string> = {};
  if (m[4] && m[4].length > 1) {
    for (const pair of m[4].slice(1).split("&")) {
      if (!pair) continue;
      const eq = pair.indexOf("=");
      if (eq <= 0) query[pair] = "";
      else query[pair.slice(0, eq)] = pair.slice(eq + 1);
    }
  }
  return { hosts, path, query };
}

function mergePostgresUrls(conns: ConnectionForm[]): ConnectionForm | null {
  const parsed = conns.map((c) => ({ conn: c, pg: parsePgUrl(c.url ?? "") }));
  if (parsed.some((p) => !p.pg)) return null;
  const hosts: string[] = [];
  const seen = new Set<string>();
  let path = "/";
  const query: Record<string, string> = {};
  for (const p of parsed) {
    for (const h of p.pg!.hosts) {
      if (!seen.has(h)) {
        seen.add(h);
        hosts.push(h);
      }
    }
    if (p.pg!.path && p.pg!.path !== "/") path = p.pg!.path;
    for (const [k, v] of Object.entries(p.pg!.query)) {
      if (!(k in query)) query[k] = v;
    }
  }
  for (const [k, v] of Object.entries(HA_QUERY_DEFAULTS)) {
    const exists = Object.keys(query).some((key) => key.toLowerCase() === k.toLowerCase());
    if (!exists) query[k] = v;
  }
  const qs = Object.entries(query)
    .map(([k, v]) => `${k}=${v}`)
    .join("&");
  const base = conns[0];
  return {
    name: "cluster",
    url: `jdbc:postgresql://${hosts.join(",")}${path}?${qs}`,
    driver: base.driver || "org.postgresql.Driver",
    user: base.user,
    password: base.password,
    role: "primary",
    failover: "on-error",
  };
}

export function ConnectionsSection({ exp, update }: ConnectionsSectionProps) {
  const connections = exp.connections ?? [];

  const updateConnections = (next: ConnectionForm[]) => {
    update({ connections: next });
  };

  const updateConn = (index: number, patch: Partial<ConnectionForm>) => {
    updateConnections(connections.map((c, i) => (i === index ? { ...c, ...patch } : c)));
  };

  const addConnection = () => {
    const base = connections[0];
    updateConnections([
      ...connections,
      {
        name: `node-${connections.length + 1}`,
        url: base?.url ?? "jdbc:postgresql://127.0.0.1:5432/postgres?sslmode=disable",
        driver: base?.driver ?? "org.postgresql.Driver",
        user: base?.user ?? "postgres",
        password: base?.password ?? "postgres",
        role: "replica",
        failover: "on-error",
      },
    ]);
  };

  const removeConnection = (index: number) => {
    if (connections.length <= 1) return;
    updateConnections(connections.filter((_, i) => i !== index));
  };

  const mergeToMultiHost = () => {
    const merged = mergePostgresUrls(connections);
    if (!merged) {
      window.alert("仅支持将 postgresql JDBC URL 合并为单 URL 多主机");
      return;
    }
    update({
      connectionStrategy: "multi-host",
      connections: [merged],
    });
  };

  const canMerge =
    connections.length > 1 && connections.every((c) => parsePgUrl(c.url ?? "") != null);

  return (
    <section className="config-section">
      <h2>数据库连接</h2>
      <div className="config-row config-row--3">
        <label className="config-field">
          <span>负载均衡策略</span>
          <select
            value={exp.connectionStrategy ?? "failover"}
            onChange={(e) => update({ connectionStrategy: e.target.value })}
          >
            <option value="multi-host">multi-host（单 URL 多主机，驱动 failover）</option>
            <option value="failover">failover（多 URL，主优先换址）</option>
            <option value="round-robin">round-robin（按 worker 轮询）</option>
            <option value="random">random（随机节点）</option>
          </select>
        </label>
        <label className="config-field">
          <span>连接重试次数</span>
          <input
            type="number"
            min={1}
            value={exp.connectionRetries ?? 3}
            onChange={(e) => update({ connectionRetries: Number(e.target.value) })}
          />
        </label>
        <label className="config-field">
          <span>重试间隔 (ms)</span>
          <input
            type="number"
            min={0}
            value={exp.connectionRetryDelayMs ?? 1000}
            onChange={(e) => update({ connectionRetryDelayMs: Number(e.target.value) })}
          />
        </label>
      </div>
      <p className="config-hint">
        推荐 multi-host：一条 URL 写多个主机，例如{" "}
        <code>
          jdbc:postgresql://h1:26267,h2:26268,h3:26269/defaultdb?sslmode=disable&amp;loadBalanceHosts=true&amp;targetServerType=any&amp;connectTimeout=2&amp;socketTimeout=30
        </code>
        。杀节点后仅受损连接会重连，驱动自动换活主机。也可配置多条 URL + round-robin/failover。
      </p>
      {canMerge && (
        <button type="button" className="btn-secondary" onClick={mergeToMultiHost}>
          合并为单 URL 多主机
        </button>
      )}
      {connections.map((conn, index) => (
        <div key={index} className="config-subsection">
          <div className="config-row">
            <label className="config-field">
              <span>名称</span>
              <input
                value={conn.name}
                onChange={(e) => updateConn(index, { name: e.target.value })}
              />
            </label>
            <label className="config-field">
              <span>角色</span>
              <select
                value={conn.role ?? "primary"}
                onChange={(e) => updateConn(index, { role: e.target.value })}
              >
                <option value="primary">primary</option>
                <option value="replica">replica</option>
              </select>
            </label>
            <label className="config-field">
              <span>故障转移</span>
              <select
                value={conn.failover ?? "on-error"}
                onChange={(e) => updateConn(index, { failover: e.target.value })}
              >
                <option value="on-error">on-error</option>
                <option value="never">never</option>
              </select>
            </label>
            {connections.length > 1 && (
              <button
                type="button"
                className="btn-secondary"
                onClick={() => removeConnection(index)}
              >
                删除
              </button>
            )}
          </div>
          <label className="config-field">
            <span>JDBC URL</span>
            <input
              value={conn.url}
              onChange={(e) => updateConn(index, { url: e.target.value })}
            />
          </label>
          <div className="config-row">
            <label className="config-field">
              <span>用户</span>
              <input
                value={conn.user}
                onChange={(e) => updateConn(index, { user: e.target.value })}
              />
            </label>
            <label className="config-field">
              <span>密码</span>
              <input
                type="password"
                value={conn.password}
                onChange={(e) => updateConn(index, { password: e.target.value })}
              />
            </label>
          </div>
        </div>
      ))}
      <button type="button" className="btn-secondary" onClick={addConnection}>
        + 添加连接地址
      </button>
    </section>
  );
}
