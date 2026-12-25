# equal-values-of-a-fetched-list

| id | kind | legend-pure / legend-engine | lite | why, decided by | evidence | owner |
|---|---|---|---|---|---|---|
| equal-values-of-a-fetched-list | outcome (a bug of legend-engine's: Pure's answer in every edition; put to the user, 2026-12-25, not answered yet: it does not land before they have) | legend-engine 4.145.0's graph fetch writes each value of a list once where a join gathers it: a person whose three tags are `p`, `p` and `q` (`tags: @Person_Tag \| TAG.NAME`) has `"tags":["p","q"]`. Asked in a query, the same list has all three: `->joinStrings('+')` is `p+p+q` and `->count()` is 3 (F149) | the fetch writes the list as the query reads it, `["p","p","q"]`, in every edition | Pure's list keeps equal values, and legend-engine's own query does. `main` writes them all too, with no row of its own | `GatheredListTest.aFetchWritesTheList`; legend-engine asked by `//tools/engine-runner:testable`, 2026-12-25; `docs/UPSTREAM_FINDINGS.md` F149 | |
