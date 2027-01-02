# 2027-01-02 — the accepted rosters and the Pure tests' rows: a dated class filled from one that keeps no dates

Branch `claude/dated-classes-over-json`. Every line that moved has one cause, the user's ruling of 2026-12-29 (the
model-to-model plan's table of rulings; register `dated-class-from-one-that-keeps-no-dates`): a dated class filled
from a class that keeps no dates is there at every date, over tables too.

**legend-engine's own tests that pass now, refused before: 4** (`parity/pure-rows.tsv`):
`alloy::milestoning::model::testM2MMappingWithNestedMilestonedTargetAndNonMilestonedSource`, `…WithVariableDate`,
`…NestedOptionalMilestonedTargetAndNonMilestonedSource`, `…NestedManyMilestonedTargetAndNonMilestonedSource`. Each
read the source's objects at a date the source does not keep and fell to the old code ("0 mappings binding class").

**One of legend-engine's tests that passed fails now, as the ruling said it would, and is an accepted row on both
lanes** (`rcorpus/{duckdb,h2}-accepted-roster.txt`, bucket `by-design:dated-class-from-one-that-keeps-no-dates`):
`m2m2r::milestoning::nonMilestonedSourceToMilestonedTargetProperty::testWithHardcodedDate`. It expects an empty list
over tables, under its own comment "empty target property in result because source is not milestoned"; lite answers
the source's objects, as legend-engine itself does from JSON. The row's witness is the whole message, both sides,
the same on DuckDB and H2.

Nothing else moved on either fail roster.
