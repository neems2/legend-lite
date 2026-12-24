# 2026-12-24: the reference lane re-blessed once: `typeName` is the platform's (one body fewer)

`meta::pure::functions::meta::typeName` is declared as a native of lite's platform, read by the store resolver, so
legend-engine's own Pure body of it (`$any->type().name->toOne()`, `metaExtension.pure`) is no longer typed here.

| line | moves by | cause |
|---|---|---|
| our functions, our bodies typed | one fewer each | the one body |
| functions in both; reference only | one fewer; one more | the same body |
| AGREE | two fewer | its two calls |

No body fails that typed before, and no other line moves.
