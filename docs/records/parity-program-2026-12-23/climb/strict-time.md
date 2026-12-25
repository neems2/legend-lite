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
and an error for `noon`. Two such columns legend-engine's edition compares by their
text, as legend-engine does.

**A query that holds a time.** Legend-engine runs none: asked eight queries that write one, even one that only projects
`%09:00:00`, it failed every time (F63). So legend-engine's edition reads the property as the time in the whole of such a
query, as the other editions do, and as the text in the whole of any other (`compiler.spec.TimesInText`, once a statement, at
the resolver's end). A query holds a time where something in it makes one (a literal, a parameter, a cast or a function that
computes one), or where it reads a table with a column of the database's own time type, which legend-engine compiles no store
with. In a query that holds none, a property a union's member does not map is a text that is not there, as its siblings are
text.

**The proof.** In a query that holds a time legend-engine's edition writes lite's SQL, and in one that holds none the SQL of a
String property over the same column, on every relational database lite implements. A parameter counts as a time by the same
rule, but the product binds no StrictTime parameter (PARK-21), and lite reads no StrictTime column in a table written in a
query; both are refused by name.

**What five reviews found on the way.** The first shapes read the text as a time only where the lowering put it beside one, and
missed containers (a mixed list, `list(...)`, a map). Then "holds a time" was asked of types, so a window counted. Then every
union's column took its type from the branches that are not all NULL, in place of the empty text: a Number over an INTEGER
column failed in every edition.

An assert's two sides are read apart, so the property's side is the text there: `assertEquals(%17:30:00, ...)` against it is
not judged ("TimeWithSecond vs String"), and two lists that hold the two are not equal. An `assert(... == %17:30:00)` is
one statement that holds a time, and is true.

**What is left.** A table with a BINARY column, which lite types as a Byte too, is refused by name when a query is planned (on
`main` by an internal error). The cast was not measured on Postgres, MariaDB, Trino or the warehouses. Two shapes over text are still refused at compile: a join that ends in a
view's column, and a `case` with an arm of `sqlNull()`. On MariaDB two lists or pairs of times compare as JSON text, where
a time cast from text has six decimals and a written one none, so `Desk.all()->filter(d|$d.id == 1).cutoff == %17:30:00` is
false in every edition (the second review's S2, read from the planned SQL).

**Tests.** `StrictTimeMappingIntegrationTest`; by edition, `StrictTimeTextEditionsTest`.
