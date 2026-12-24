# 2026-12-24: the reference lane re-blessed once: `typeName` is the platform's (one body fewer)

`meta::pure::functions::meta::typeName` is declared as a native of lite's platform, read by the store resolver, so
legend-engine's own Pure body of it (`$any->type().name->toOne()`, `metaExtension.pure`) is no longer typed here.

| line | was | now | cause |
|---|---|---|---|
| our functions, our bodies typed | 16,713, 17,818 | 16,712, 17,817 | the one body |
| functions in both; reference only | 12,036; 344 | 12,035; 345 | the same body |
| AGREE | 80,657 | 80,655 | its two calls |

No body fails that typed before, and no other line moves.
