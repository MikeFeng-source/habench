# 2026-07-20 MySQL / PostgreSQL 四场对比报告索引
| # | 场景 | 结论 | HTML |
|---|------|------|------|
| 1 | MySQL unlimited 30m | 通过 / steady≈375.7 | [report.html](./sysbench-mysql-75-unlimited-30m-20260720140458_20260720_143354/report.html) |
| 2 | PostgreSQL unlimited 30m | 通过 / steady≈744.9 | [report.html](./sysbench-postgresql-75-unlimited-30m-20260720131644_20260720_134531/report.html) |
| 3 | MySQL capped 30m | 通过 / steady≈200.7 | [report.html](./sysbench-mysql-75-30m-20260720124031_20260720_130927/report.html) |
| 4 | PostgreSQL capped 30m | 失败 / steady≈203.1 | [report.html](./sysbench-postgresql-75-30m-20260720114124_20260720_121011/report.html) |

打开 HTML 用浏览器查看 TPS 图。
