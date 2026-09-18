# HABenchmark 压力性能测试报告：fixture-0-tpcc-postgresql-wh1-mock-1m

- **生成时间**：2026-08-10 17:42:30 +0800
- **实验 ID**：`fixture-0-tpcc-postgresql-wh1-mock-1m`
- **驱动**：tpcc
- **报告模板**：压力测试（stress）
- **阶段**：已完成 (`COMPLETED`)
- **结论**：**峰值 TPS 1.0 · 平均 TPS 1.0**
- **说明**：A-suite quick synthetic fixture（不导入、不发压）。

## 1. 发压时序图

![TPS 时序](./report_tps.png)

## 2. 测试数据库

| 项 | 值 |
| --- | --- |
| 数据库名称 | PostgreSQL |
| 压测场景 | tpcc |
| 测试类型 | 压力测试（stress） |
| JDBC 端点数 | 1 |
| 连接地址（主机:端口） | 127.0.0.1:0 |
| 发压线程数（连接数） | 1 |
| 峰值 TPS（窗口 max） | 1.0 |
| 平均 TPS（窗口） | 1.0 |
| 稳态 TPS（RTO 基线） | 1.0 |
