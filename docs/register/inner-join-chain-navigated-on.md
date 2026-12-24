# inner-join-chain-navigated-on

| id | kind | legend-pure / legend-engine | lite | why, decided by | evidence | owner |
|---|---|---|---|---|---|---|
| inner-join-chain-navigated-on | outcome (a bug of legend-engine's; for the user's ruling) | legend-engine 4.145.0 answers a navigation behind a property whose chain has `(INNER)` joins with another object's rows. With `division: @PD > (INNER) @DU > (INNER) @UV`, `$p.division.name` is right for every person, and `$p.division.people.name` gives Cat, of division v1, the people of v2 (Dan), and Dan, of v2, nobody; the count follows them. Without `(INNER)` the same query is right (F145) | the division's own people, as without `(INNER)`. In every edition | Pure's answer: a join's type does not change which division a person is in | `CorrelatedSubselects.reached`; `JoinChainTest` (`$t.kept.trades`); legend-engine asked by `//tools/engine-runner:testable`, 2026-12-24; `docs/UPSTREAM_FINDINGS.md` F145 | |
