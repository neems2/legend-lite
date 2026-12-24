# A model-to-model local property that has a declared name (2 tests)

**What the rows named.** MX_LocalProperty and MX_LocalPropertyTree, "a file lite leaves out": `+localTag: String[0..1]:
...` over a class that declares `localTag`.

**What was wrong.** Lite refused every local property whose name the class has. Legend-engine reads a mapping by the
property's name, so a query of the class's `localTag` answers the local's value (asked, 4.145.0).

**What changed.** A local that alone writes a property of the class, with its type and a multiplicity within its own, is that
property. Written beside an ordinary line (legend-engine fails the query: "Found 2 property mappings"), of another type
(it answers the other type's value) or of a wider multiplicity, it is refused by name, as is one with an explosion or an
enumeration marker, like an ordinary line. Lite loads `75-surface-gaps.pure`, and its services are in
`99-m2m-services.pure`.

**How the rows moved.** MXR_LocalProperty, the relational twin, is `same`. The two still are not: their value is
`$src.v->map(...)`, and a `map` inside a model-to-model expression is not supported yet, as in MX_TradeView.

**Tests.** `M2mLocalPropertyIntegrationTest`, `LegendLiteGapTest`, `MappingNormalizerTest`.
