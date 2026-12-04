# kwjdbc-svt (vendored for habench)

Industry JMeter scenes from [kwjdbc-svt](ssh://git@10.110.105.65:2233/kaiwuDB-Developer/kwjdbc-svt.git):

| Scene | Meaning | Default DB |
|-------|---------|------------|
| `shig` | 山东重工（机床/电表时序） | `db_shig` (+ `db_shig_meta`) |
| `baoguang` | 宝光 | `db_baoguang` |
| `digital_ent` | 数字企业 | `db_digital_ent` |
| `pipec` | 管道 | `db_pipec` |
| `sgcc` | 国网 | `db_sgcc`（需额外 `data.csv`） |

## Layout

- `scenarios/<scene>/plans/plan.jmx` — JMeter plans
- `resources/db_*` — seed templates + `setup.sh` / `gen_sql.sh`
- `lib/` — `kaiwudb-svt-sampler-*.jar` + `kaiwudb-jdbc-*.jar`
- `scripts/sync-jars.sh` — refresh jars from a kwjdbc-svt checkout

## Runtime

Requires local **Apache JMeter 5.6.3** (`JMETER_HOME` or `experiment.driver.jmeter.home`).
See [docs/JMETER-SVT-SCENES.md](../../docs/JMETER-SVT-SCENES.md).
