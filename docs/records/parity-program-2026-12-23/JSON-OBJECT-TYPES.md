# Which class an object of a JSON source is: what legend-engine answers

Evidence for the model-to-model design, read and measured on 2026-12-24 (legend-engine 4.145.0). Nothing is built.

**The tests it is for.** Twelve of legend-engine's own Pure tests (`withSubType::rootLevel::sourceRoot`, in
`core/store/m2m/tests/legend/graphWithSubTypes/testOnSourceRoot.pure`): a Pure set over `Location`, two subclasses
`Street` and `Road`, and a property that asks `$src->instanceOf(Street)`, casts, or matches on the class, in the mapping
or in a function it calls. Lite refuses all twelve.

## The rule, measured

One record a runtime, a connection of class `Location`, read as a graph. `Street` extends `Location`, `Avenue` extends
`Street`, `Bridge` extends `Location`; the mapping names neither `Avenue` nor `Bridge`.

| The record's `@type` | `instanceOf(Street)` | `cast(@Street).street` | `match` on `Street`, `Location` |
|---|---|---|---|
| none | false | fails | the `Location` arm |
| `demo::Location` | false | fails | the `Location` arm |
| `demo::Street`, or `Street` | true | the value | the `Street` arm |
| `demo::Avenue`, or `Avenue`, which nothing names | true | the value | the `Street` arm |
| `demo::Bridge`, which nothing names | false | fails | the `Location` arm |
| `demo::Nothing`, no class | false | fails | the `Location` arm |
| `demo::Other`, no subclass of `Location` | false | fails | the `Location` arm |
| `null` | fails: a NullPointerException, whatever is read | fails | fails |

`instanceOf(Location)` is true of every record but the last. A match no arm of which takes the object fails.

So an object is of the class its `@type` names, by path or by simple name, where that is the connection's class or a
subclass of it at any depth, named by the mapping or not; and of the connection's class otherwise. (Read in
`graphFetchJson.pure`, `createClassReadMethod`: two subclasses of one simple name are a critical defect. Not measured.)

**Pure's own reader** (`fromJSON`, `JsonDeserializer.resolveType`) agrees on the first four rows for a simple name. It
differs on the rest: a name that is no subclass of the class raises, and `null` is the connection's class. A path is
not found by it either, unless the caller hands it a table of names.

**For the owner to rule, when it is built:** a `@type` that names nothing usable. Legend-engine reads the object as the
connection's class and says nothing; Pure raises. And `null`: legend-engine fails on it by accident, Pure reads the
connection's class.

## What lite has, and what is missing

On `claude/parity-model-to-model` the resolver already answers `instanceOf`, `cast` and `match` over a row that carries
a subclass's columns and a column saying whether the row is one (`Substitution.typeDispatchArms`). An object of a JSON
source carries neither, hence the refusal: "the row carries no columns of".

What would give it both: for each class asked, its properties read from the record's own cell as the source's are
(`JsonSourceFrame`), and the test written for the database, `@type` among the names of the class and of its subclasses,
which the model knows. `CorrelatedSubselects.registerSubTypeSubs` is where a row's subclasses are found. No new node.

## What it would turn right

Eight of the twelve. The other four are checked fetches (`graphFetchChecked`), whose answer also holds the source
record; lite leaves that out today, as in 24 other tests ("a checked fetch leaves out the source record").

The same question on an object inside a record (`$src.data->instanceOf(...)`, `testMostSpecificWins`) needs the design's
third step first: such an object is no row yet.
