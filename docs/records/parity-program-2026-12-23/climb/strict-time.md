# A StrictTime property over a text column (10 tests)

**What the rows named.** 10 tests refused, "a StrictTime property over a column lite reads as text": the eight
`TL_Cutoff` and `TP_Cutoff` comparisons, which legend-engine itself fails (finding F63, so the calculator's answer is the
right one), and the two `TV_TimeAndOctet` controls, which it answers.

**What was missing.** A mapping casts a column to the property's declared type where the two differ, and had no rule for
a StrictTime over text, nor for a Byte over a whole number, which the two controls also read. Lite had no SQL type for a
Byte at all.

**What changed.** The time is read out of the text by a cast to the database's TIME (register S63): for a plain column,
an expression of text, and the column or expression at the end of a join. A value of another type is refused at compile, by
its type. SQLite, which has no time type, refuses the property by name. A Byte is the column's number.

**How the rows moved.** All 10 are `same`.

**By edition** (register `strict-time-over-text`). Legend-engine never reads the text: it answers, sorts, groups and
prints `17:30`, `7:30:00` and `noon` as they are written. Its edition's code does too, by the row a String property
read through a join already has (the type alone). Lite's and legend-pure's code reads the time: `17:30:00`, `07:30:00`,
and an error for `noon`. Beside a time every edition compares the time, which legend-engine cannot (F63); two such columns
legend-engine's edition compares by their text, as legend-engine does. "Beside a time" is one rule for every call, list and
`if` that puts the two together (`CastPolicy.timesAlike`), so `==`, `in`, `contains`, `indexOf`, a list, a pair and a
default all read the text as the time there.

**What is left.** A BINARY column, which lite types as a Byte too, still fails where its cell is read. The cast was not measured on
Postgres, MariaDB, Trino or the warehouses. Two shapes over text are still refused at compile: a join that ends in a
view's column, and a `case` with an arm of `sqlNull()`.

**Tests.** `StrictTimeMappingIntegrationTest`; by edition, `StrictTimeTextEditionsTest`.
