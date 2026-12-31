# A reminder that the old account holds: move lite to DuckDB 2.0.2

The owner asked for it on 25 December ("Yes set reminder"). It is a scheduled task of the old account: it runs once, on 13 January 2027 at
18:00 UTC, in a session of its own. If the new account takes over before then, the owner either lets the old one run, or deletes it there
and has the new account make one with the text below, word for word. Never both.

---

Reminder the user asked for on 2026-12-25 ("Yes set reminder"): move neems2/legend-lite from DuckDB 2.0.1 to DuckDB 2.0.2, whose planned release day is today, 13 January 2027 (DuckDB calls its dates tentative).

Why it matters. DuckDB 2.0.1 runs the last step of a prepared statement on one core, and lite prepares every statement it sends. So every DuckDB query that answers many rows is slower than it should be: over 3 million rows, 1.7 to 6.5 times as long as on DuckDB's 2.0.2 test build (rows of two queries put together 285 ms against 44, a filter 86 against 22, a join 156 against 46, distinct 189 against 74, sorted 252 against 144; a count is the same). Through lite, a graph fetch of a million objects took 221 ms on 2.0.1 and 110 ms on the test build 2.0.2.dev2612181210. The background is in docs/designs/2026-12-24-graph-fetch-order.md (pull request 591).

What to do:
1. If the repository neems2/legend-lite is not in this session, attach it. Read AGENTS.md and follow it.
2. Check whether 2.0.2 is released, and whether its Java driver (org.duckdb:duckdb_jdbc, 2.0.2.0 or whatever its 2.0.2 version is called) is on Maven Central: lite takes DuckDB's library from that jar. Pull request 405 is how lite moved to 2.0.1: use it as the example of what has to change.
3. If it is released, make the upgrade on a branch of this session's own and open a DRAFT pull request. Keep to the version change and step 4. Measure a large unsorted query on 2.0.1 and on 2.0.2 the way lite sends it (prepared, streamed), and say in plain words how much faster it got. If any test's answer changes, bring that to the user instead of changing the test. Do not merge without the user's word.
4. In the same pull request, look for a setting called streaming_buffer_size in DuckDatabase.connect (duckdb/src/main/java/com/legend/duckdb/DuckDatabase.java). If it is there, remove it and its test (aConnectionBuffersOneMegabyteOfAStreamedAnswer in DuckRoundTripTest): it is a stopgap for 2.0.1 that holds 2.0.2 back. Measured on 2026-12-25 on the test build, DuckDB alone, a million rows: 12 ms without the setting against 25 with it unsorted, about 30 against 48 sorted. Then run the timing test //core:arrow_scorecard_timing_test: without the setting, on the test build, its two first-byte rows read 89 to 93 (Arrow) and 99 to 106 (JSON) against a limit of 115. The background is in docs/gates/log/2026-12-25-duckdb-2-s-larger-buffer-slowed-every-streamed-answer.md. If the setting is not in the code, skip this step.
5. If it is not released yet, say so with the new planned date if there is one, and offer to look again a week later.

Write to the user in short, plain English, with the result first.
