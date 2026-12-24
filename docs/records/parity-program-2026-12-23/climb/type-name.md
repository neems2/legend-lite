# `typeName()` of a document's object (12 tests)

**What the rows named.** "typeName of a semi-structured value": `$x.customer.customerAddress->typeName()`, the object read
through a `Binding`.

**What legend-engine does.** It reads the object's `@type` key, a name fixed in its source whatever the Binding's schema
says (`processTypeName`, `pureToSQLQuery.pure`), and only of a semi-structured value.

**What changed.** An instance read out of a document has one more key, its `@type`, and `typeName($x)` is a read of it, as
`elementId($x)` is a read of a primary key. So a projection, a filter, a join and a union read it as any property.

**What is refused, by name.** `typeName` of an object no document holds, and of a value that is no object. In a
model-to-model line it is refused as the object read whole.

**Of the 12:** 6 pass, over both kinds of mapping. The other 6 are refused for their next cause: four navigate several
steps into a document, and two read a property of an embedded object that the mapping does not hold.

**Where legend-engine and Pure differ, not ruled yet** (`docs/register/type-name-of-a-document-object.md`). Pure's
`typeName` is the name of the object's class. legend-engine reads the document's `@type` as text, so it answers null
where the document writes none, and the document's own text where that is a path (`nd::Card`, not `Card`). Lite answers
as legend-engine does until the owner rules.

**Tests.** `BindingMappingIntegrationTest`.
