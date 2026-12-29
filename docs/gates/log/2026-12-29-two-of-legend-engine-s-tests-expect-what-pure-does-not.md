# 2026-12-29 — the corpus rosters, the boards and the SQL baseline re-blessed: questions of a person's lists

Branch `claude/vigilant-turing-rwwmn2` (PR #751). The cause is one: a question asked of a list is asked of the list Pure
says it is, once a person (`docs/register/a-list-some-rows-have.md` and
`docs/register/not-equal-behind-two-filters.md`, which wait for the user's ruling; this entry lands only on it).

**legend-engine's own tests: two are lost, none gained.** Both join the fail rosters
(`rcorpus/{duckdb,h2}-fail-roster.txt`: LOST 2, GAINED 0) and are `FAIL` on the two host boards
(`edge/corpus_*_host_judge-host.tsv`):

- `meta::relational::tests::advanced::structure::testIfIncludingQualifiers`: its golden SQL joins the list the `if` does not
  choose too, and gives 16 rows; lite gives the 4 of the list chosen;
- `meta::relational::tests::projection::filter::testChainedFiltersQuery`: a comparison by `!=` behind two filters. It expects
  one firm; lite gives the four that Pure keeps. Its line of `rcorpus/*-unordered-register.txt` goes, for a test that passes.

**The product's SQL** (`rcorpus/lean-sql-baseline.tsv`). DuckDB is 120 characters shorter over these families, H2 287 longer:

| family | characters, DuckDB | characters, H2 | subselects | repeated, DuckDB / H2 |
|---|---|---|---|---|
| `advanced::structure` | 13,197 -> 13,027 | 14,739 -> 14,555 | 42 -> 41 | 0 |
| `map` | 8,086 -> 8,030 | 9,065 -> 9,005 | 21 | 324 |
| `projection::enumeration` | 4,191 -> 4,260 | 4,493 -> 4,564 | 3 | 0 |
| `projection::filter` | 2,506 -> 2,410 | 2,340 -> 2,275 | 9 / 8 | 0 |
| `projection::filter::isolation` | 1,887 -> 1,883 | 2,105 -> 2,144 | 5 | 0 -> 32 / 36 |
| `query::filter::isempty` | 2,584 -> 2,580 | 2,848 -> 2,887 | 7 | 0 -> 32 / 36 |
| `query::qualifier::advanced` | 8,235 -> 8,376 | 9,102 -> 9,549 | 22 -> 24 | 0 -> 128 / 144 |

What grew, and why:

- the `first()` of a list a filter keeps was left out, and every object joined; it is one numbered row now, and what the
  filter compares is written twice, in the column and in the number's partition (`isolation`, `isempty`,
  `qualifier::advanced`);
- a list that one side of an `if` reads is joined only where that side is chosen, where it was joined always
  (`enumeration`).

**One line of `MappingLineCallsTest` expects other SQL:** `take(T.B, 1)`, a cut of one number, was `array_slice` of the
number, which DuckDB refuses; it is a cut of the list of it.

**The rest:** `native-claims.tsv` names `Questions` and `QuestionJoins` for the natives they write; `lanes/h2.txt` has five
lines for new tests whose lists H2's dialect does not write yet, and loses four for queries H2 answers now; the door's plans, the Cypher showcase and the warehouse's
verdict are as they were.
