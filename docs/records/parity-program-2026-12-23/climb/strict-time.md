# A StrictTime property over a text column (10 tests)

**What the rows named.** 10 tests refused, "a StrictTime property over a column lite reads as text": the eight
`TL_Cutoff` and `TP_Cutoff` comparisons, which legend-engine itself fails (finding F63, so the calculator's answer is the
right one), and the two `TV_TimeAndOctet` controls, which it answers.

**What was missing.** A mapping casts a column to the property's declared type where the two differ, and had no rule for
a StrictTime over text, nor for a Byte over a whole number, which the two controls also read. Lite had no SQL type for a
Byte at all.

**What changed.** The time is read out of the text by a cast to the database's TIME (register S63): for a plain column,
an expression and the column at the end of a join. A Byte is the column's number.

**How the rows moved.** All 10 are `same`.

**What differs from legend-engine** (register `strict-time-over-text`). Legend-engine never reads the text: it answers
`17:30`, `7:30:00` and `noon` as they are written, where lite answers `17:30:00`, `07:30:00` and an error.

**What is left.** A BINARY column, which lite types as a Byte too, still fails where its cell is read.

**Tests.** `StrictTimeMappingIntegrationTest`.
