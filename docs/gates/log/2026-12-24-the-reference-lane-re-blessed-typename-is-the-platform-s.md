# 2026-12-24: the reference lane re-blessed once: `typeName` is the platform's (one body fewer)

`meta::pure::functions::meta::typeName` is declared as a native of lite's platform, read by the store resolver, so
legend-engine's own Pure body of it (`$any->type().name->toOne()`, `metaExtension.pure`) is no longer typed here.

| line | was | now | cause |
|---|---|---|---|
| our functions, our bodies typed | 16,837, 17,943 | 16,836, 17,942 | the one body |
| functions in both; reference only | 12,108; 272 | 12,107; 273 | the same body |
| AGREE | 81,071 | 81,069 | its two calls |

No body fails that typed before, and no other line moves.
