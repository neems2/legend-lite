# 2027-01-02 — the reference lane re-blessed: typePath is lite's own function

Branch `claude/type-path` (PR #829). `//spec:update_reference_lane_test` moved, and every moved line has one cause:
`meta::pure::functions::meta::typePath` is a function of lite's platform now, answered in the database beside
`typeName` (the path of the class a record is read as), where it was one of legend-engine's own Pure functions that
lite compiled with the rest of its sources (`core/pure/corefunctions/metaExtension.pure:855`,
`$any->type()->elementToPath()`). The platform's declaration has legend-engine's signature, and the source's function
of the same name is not compiled beside it. The lines are the five that `typeName` moved on 2026-12-31, by the same
amounts.

| line | was | now | cause |
|---|---|---|---|
| our functions | 16,884 | 16,883 | `typePath` is no function of the sources lite compiles |
| our bodies typed | 17,989 | 17,988 | its body is not typed |
| functions in both | 12,106 | 12,105 | the same one |
| reference only | 274 | 275 | the same one: the reference has it as a function of its sources, lite as its platform's |
| AGREE | 81,071 | 81,069 | the two calls in its body (`type`, `elementToPath`), which are typed no longer |

No other line moved: no body that typed fails, and no call that agreed disagrees.
