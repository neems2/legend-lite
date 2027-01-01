# group-total-of-nothing

| id | kind | legend-pure / legend-engine | lite | why, decided by | evidence | owner |
|---|---|---|---|---|---|---|
| group-total-of-nothing | outcome (left as it is on `main`; `docs/designs/2026-12-31-a-list-of-nothing.md`, its second choice) | `groupBy(..., agg(e\|$e.bonus, y\|$y->sum()))`, a group where no row has a bonus: legend-pure answers `0` (and `''` for a `joinStrings`); legend-engine's SQL answers no value | no value, in every edition | the SQL door writes Pure's `sum` for SQL's `SUM` and Pure's `joinStrings` for its `string_agg`, in lite's edition, and SQL's own answer for such a group is `NULL`: the aggregate cannot mean Pure's until that door writes the function that answers as the database does | `use-cases/list-of-nothing` (`Grp/sum`, `Grp/sumPlus`, `Grp/join`, `Grp/relSum`, `Own/groupNote`, each marked wrong); `protocol/sql/SqlToPure` | the SQL door writing its own function, then Pure's answer for Pure's code |
