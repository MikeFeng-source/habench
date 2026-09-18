# 跨库对比配置套件

| 目录 | 内容 |
|------|------|
| [sysbench-stress/](sysbench-stress/) | 五库 Sysbench 极限（32 线程 / unlimited），10m 冒烟 + 30m 正式 |
| [tpcc/](tpcc/) | TPC-C 10/50 仓对照 + 1000 仓 checklist |
| [tsbs-write/](tsbs-write/) | TSBS 写：kaiwudb / PostgreSQL / TDengine |

对比报告工具：

```bash
python3 .cursor/skills/habenchmark-ha-report/scripts/generate_compare_report.py \
  --inputs generated/reports/<a>,generated/reports/<b> \
  -o generated/reports/compare-out/
```

演示输出：`generated/reports/compare-sysbench-stress-demo/compare.html`
