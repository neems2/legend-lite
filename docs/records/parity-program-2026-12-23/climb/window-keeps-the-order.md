# A window's column over a sorted relation (no corpus test)

**What was wrong.** `->sort(~id->descending())->limit(4)->extend(over(~s), ~t: {p,w,r|$r.v}:y|$y->sum())` answered its rows
in the window's order on DuckDB and SQLite. A plain `extend` in its place kept them sorted.

**The cause.** A limit, or a window's column read by another window, puts the relation in a subquery, and its `ORDER BY`
stayed inside. A plain `extend` carries it out (`Sorts.isolateOrdered`); the two forms with a window did not.

**What changed.** They do.

**Test.** `WindowKeepsTheOrderIntegrationTest`. Found by the review of PR #533.
