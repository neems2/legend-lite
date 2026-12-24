# `typeName()` of a document's object (12 tests)

**What the rows named.** "typeName of a semi-structured value": `$x.customer.customerAddress->typeName()`, the object read
through a `Binding`.

**What legend-engine does.** It reads the object's `@type` key, a name fixed in its source whatever the Binding's schema
says (`processTypeName`, `pureToSQLQuery.pure`), and only of a semi-structured value.

**What changed.** An instance read out of a document has one more key, its `@type`, and `typeName($x)` is a read of it, as
`elementId($x)` is a read of a primary key. So a projection, a filter, a join and a union read it as any property.

**What is refused, by name.** `typeName` of an object no document holds, and of a value that is no object. In a
model-to-model line it is refused as the object read whole.

**Of the 12:** 6 pass, over both kinds of mapping. The other 6 ask it of an element of a list, and wait for the lateral
slot (#486).

**Tests.** `BindingMappingIntegrationTest`.
