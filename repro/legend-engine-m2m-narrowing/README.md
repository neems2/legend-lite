# legend-engine compiles M2M narrowings it cannot run correctly

Versions: legend-engine 4.145.0, legend-pure 5.99.0. Each file is self-contained (classes, mapping, JSON
connection, runtime, and a service with one test); load it and run the service's test.

| Repro | legend-engine compile | legend-engine run | legend-pure compile |
|---|---|---|---|
| `m2m-primitive-narrowing.pure`: `n: $src.x`, a `Number` into an `Integer` property | accepted | test ERROR for any data (x = 3 here): the generated plan does not compile, `incompatible types: java.lang.Number cannot be converted to long  result.setN(src.getX());` | refused: `Type Error: 'Number' not a subtype of 'Integer'` |
| `m2m-class-narrowing.pure`: `e: $src.p`, a `SrcP` handed to the mapping of its subclass `SrcE` | accepted | no error; the result is `{"e": null}` for a property declared `[1]` | refused: `Type Error: 't::SrcE' is not 't::SrcP'` |

Cause: `ClassMappingThirdPassBuilder.checkPureMappingCompatibility` accepts an expression whose type is the
expected type, a subtype, or a supertype (`!subTypeOf(actual, expected) && !subTypeOf(expected, actual)` is
the only refusal). A supertype is a narrowing: the first case can never run, the second silently returns a
null for a required property.

Suggested fix: accept the expected type or a subtype only, as legend-pure does, and refuse a narrowing at
compile with a message that names the explicit form (`->cast(@Integer)`, `->cast(@t::SrcE)`), so the run-time
check is written and visible.
