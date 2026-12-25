# json-type-null

| id | kind | legend-pure / legend-engine | lite | why, decided by | evidence | owner |
|---|---|---|---|---|---|---|
| json-type-null | outcome (for the owner's ruling) | A document's object whose `@type` is `null`. legend-engine 4.145.0's graph fetch over a model connection fails with a NullPointerException, whatever is read of it; its `fromJson` reads the object as one of the class asked for. legend-pure reads no documents | An object of the connection's class, or of the class its property declares: as one that has no `@type` | `null` names no class, and so says as much as no `@type` does; legend-engine's failure is an accident of its reader; for the owner's ruling | `ModelToModelSubtypesTest.aTypeThatIsNullIsTheConnectionsClass`; `docs/records/parity-program-2026-12-23/climb/pure-extras-probes/legend-engine.txt` (S); `JsonDeserializer.resolveType` | the user |
