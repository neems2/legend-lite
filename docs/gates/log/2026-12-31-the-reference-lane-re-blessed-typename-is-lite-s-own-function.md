# 2026-12-31 — the reference lane re-blessed: typeName is lite's own function

Branch `claude/json-column-held-objects` (PR #789). `//spec:update_reference_lane_test` moved, and every moved line has
one cause: `meta::pure::functions::meta::typeName` is a function of lite's platform now, answered in the database (the
name of the class a record is read as), where it was one of legend-engine's own Pure functions that lite compiled with
the rest of its sources (`core/pure/corefunctions/metaExtension.pure:850`, `$any->type().name->toOne()`). The
platform's declaration has legend-engine's signature, and the source's function of the same name is not compiled
beside it.

| line | was | now | cause |
|---|---|---|---|
| our functions | 16,886 | 16,885 | `typeName` is no function of the sources lite compiles |
| our bodies typed | 17,991 | 17,990 | its body is not typed |
| functions in both | 12,107 | 12,106 | the same one |
| reference only | 273 | 274 | the same one: the reference has it as a function of its sources, lite as its platform's |
| AGREE | 81,073 | 81,071 | the two calls in its body (`type`, `toOne`), which are typed no longer |

No other line moved: no body that typed fails, and no call that agreed disagrees.
