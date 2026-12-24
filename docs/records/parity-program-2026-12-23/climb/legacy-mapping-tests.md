# A mapping's legacy tests

**What was missing.** `MappingTests [ name ( query: ...; data: [ <Relational, CSV, db, '...'> ]; assert: '...'; ) ]`, the
form legend-engine keeps beside a mapping's test suites, was not run: four of legend-engine's own model tests (EMIT) were
"the test runner: a mapping's tests".

**What changed.** The runner runs each legacy test as legend-engine's deprecated `MappingTestRunner` does (4.145.0): the
query over the mapping, its one input given to its store (`Relational CSV`, the blocks a `LocalH2` connection's
`testDataSetupCSV` holds) or to the model store (`Object JSON`, the source class's document), and the answer's values
compared with the JSON the test expects. The values are a graph fetch's objects, or a relation's rows as legend-engine's
default format holds them, `{"values":[...]}` each (`TdsObjectsWriter.rowsOfValues`). The comparison is that runner's
(`EqualToJson.diffInOrder`, `JsonNodeComparator.MISSING_BEFORE_NULL`): both sides read as lists, one value a list of
one; arrays in order; a field that is null is no missing field; numbers by value. A `\n` the expected text writes is a
line break, as there. The query is planned with no execution context, as that runner plans it: a Relation's
`substring` is the database's, where a test suite's has Pure's indexes.

**How the rows moved.** EMIT: tests 147: same 95 to 99, refused 52 to 48. No other row moved.

**Refused by name.** More or fewer than one input (legend-engine's own words); an input of `Relational SQL` or
`Object XML`; test data with a quoted cell; an expected text single-quoted outside its texts (legend-engine's legacy
reader takes that as JSON), or with a line break inside a text (that reader refuses it). A query that answers values is
skipped by name.

**Not here.** A service's legacy test (`test: Single { data; asserts: [ { [], res|... } ] }`): its asserts are Pure
functions of the result, which this runner does not compute (one EMIT test).

**Tests.** `LegacyMappingTestsTest`.
