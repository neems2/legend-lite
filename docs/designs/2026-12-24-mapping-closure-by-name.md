# A mapping's closure read by name: a lookup expands only the mappings that map what it asks for (2026-12-24)

**Signed off:** not yet (waiting for the user).

## The problem

The normalizer on demand (`2026-12-16-normalizer-on-demand.md`) expands a mapping at the first lookup that needs it,
and says "a query expands only the mappings it reads". A query through a mapping that includes others reads, today,
every mapping of the include closure: the resolver asks for a class's sets by walking the closure with
`ModelContext.findMapping`, and `findMapping` expands. Three walks do it on every query: `MappingIncludes.closed`
(behind `AggregationAwareRouting.viewsOf`), `ClassSources.findBinding` and `AssociationJoins.associationBindingInClosure`.

Measured on `main` at `da3dedab`, the trading model (2.4 MB; `stress::AllMapping` includes about 155 mappings), the 12
corpus queries of `scripts/corpus/queries.pure`, a 4-core cloud container:

| | `main` | the scratch build of this design |
|---|---|---|
| Chromium: the first plan on a model just held (the Studio flow, after every model edit) | 348 ms | 32 ms |
| Chromium: a later plan (median of each query, summed over the 12) | 203 ms | 189 ms |
| JVM: the first plan after the model's compile (a server request compiles the model, then plans) | 103 ms | 23 ms |
| Mappings the first query expands | the closure (about 155) | 7 (the mapping and one for each class it reads) |
| The 12 plans' JSON | | byte for byte the same |

About 60% of a first query's profile is the expansion of mappings the query never reads. On the warm path the same
walks cost about 5% of a plan: three class lookups make 465 recursive calls over the closure.

## The approach

**The closure is walked by name, from what each mapping's record already says, and a mapping is expanded only when
a lookup needs a binding of it.**

1. **The record says what its expansion binds.** `MappingExpansion` gains three facts, read without expanding:
   the mappings it includes, every class its expansion binds a set of (its own sets and those it takes from its
   includes: a store substitution, an association mapping that names an included set), and the associations it maps.
   The pre-pass has them already (the record's expansion view, computed once in phase E).
2. **One index of a closure, kept with the model** (`MappingIncludes`, where the closure is kept today): the closure's
   mappings by name in today's order, and for each class and each association the mappings of the closure that map
   it. Built at the first lookup through a mapping from the records of the waiting mappings and the binding tables
   of the expanded ones; it expands nothing.
3. **The lookups read the index.** A class's sets, a class's binding, which mapping of a runtime binds a class, and
   an association's binding expand only the
   mappings the index names for it. Where one mapping of the closure maps the class, its own answer is the closure's
   answer (today's rule gives the same: every other mapping answers none). Where several do, today's rule decides
   among them, walked over the names: only those mappings are expanded.
   A mapping whose expansion failed keeps its record, so the answers do not depend on which query ran first, nor on
   the order of the includes. An include the model does not hold (a tolerant build drops a mapping it cannot
   expand) is kept in the index: nothing says what it maps, so the rule walks the includes and refuses at it, as
   today.
4. **A guard where a mapping is expanded:** every class and association the expansion binds, and its includes, are
   those its record named, or the expansion fails by name as a bug of the normalizer. A binding the record does not
   name could never be found, so it is never silently missed.

No cache is added: the closure's index replaces the one kept today, and is smaller work to build.

## What moves

- **Plans and answers: none**, on a model whose mappings all expand.
- **A model with a mapping lite cannot expand yet.** Today a query through any mapping whose closure holds such a
  mapping is refused, whatever it reads. After, it is refused only when the query reads a class or an association that
  mapping maps, for the lookups of step 3. This is what the on-demand design and register row S1 already say
  ("refused when a query needs it"); the closure walk kept it from being true. A query that reaches one of the
  walks this step leaves alone (below) is still refused as today. A test whose answer moves for this reason comes to you with its row.
- **Which refusal is raised first** can change on such a model.

## What it will not do

- Expand one set at a time: still a mapping at a time.
- Change the rule that picks a class's set among several mappings (`ClassSources.findBinding`'s: own first, then the
  later include).
- Move every reader of a closure: the walks by set id and by realizing function, the reason a set is withheld, a
  union's key threads, store substitutions, and the planner's and the lineage's enumerations stay as they are in
  this step. Each is moved the same way when a profile or a refusal names it.
- Remember typed function bodies across queries (22% of a warm plan in Chromium): a memo, proposed after the
  structure is right.

## The proof

- The focused tests of the resolver, the normalizer, the compiler and the planner; then every lane on the draft PR.
- The 12 corpus plans byte for byte, `main` against the branch, on the JVM and in Chromium.
- The guard of step 4 over every mapping of the trading model and the projects model (267 mappings: it holds).
- `ExpansionOnDemandTest` gains the case this fixes: a query through a mapping that includes others expands the
  mappings that map what it reads, and no other.
- Timings as in the table, in Chromium in alternating pairs.

## Tier and landing

Core. One PR with its audit; it lands on the user's word.
