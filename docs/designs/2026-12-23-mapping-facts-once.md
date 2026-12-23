# A query expands only the mappings it reads, and a mapping's code is type-checked once (2026-12-23)

Not yet signed off.

## The problem

Two parts of planning a query depend on the model alone, and lite does them again for each query.

- **Finding the mapping of a class.** Lite walks the queried mapping's includes and expands each mapping it passes, that
  is, writes out its functions. In the stress model (219 mappings) the first query after a compile expands 146 of them
  and reads 3.4 on average.
- **Type-checking the mapping's functions.** The functions a query reads are type-checked again for every query.

A spike does each once (branch `claude/spike-facts-kept-with-the-model`). All 5,991 stress queries give the plan or the
refusal they give on `main`.

| The stress model | `main` | Only the mappings read | and type-checked once |
|---|---|---|---|
| First query after a compile, Chromium | 221 ms | | 22 ms |
| First query after a compile, JVM | 85 to 91 ms | 20 ms | 20 ms |
| A query on a model in use, Chromium | 4.7 ms | | 2.7 ms |
| A query on a model in use, JVM | 2.1 ms | 1.8 ms | 1.3 ms |
| Memory such a query allocates, JVM | 1,135 KB | 874 KB | 640 KB |

## The rulings it rests on

- **The north star** (`docs/TENETS.md`): knowledge is worked out early and whole, work only when it is asked for.
- **A mapping is expanded when a query first needs it** (`2026-12-16-normalizer-on-demand.md`). Today a query also
  expands the mappings it passes on the way to the one it needs. This ends that.
- **Caches** (the user, 2026-12-22): "Caches are okay if the underlying data structures are correct and use-case then
  needs another fast way to access, they are not okay as band-aid". What is kept here is a fact of the model. The model
  never changes, so the fact is never out of date, needs no limit, and goes when the model goes.

## The approach

1. **An index of a mapping and its includes.** For a class, a set's id or an association, it names the mappings that
   write it, in the order of the includes. A query then expands those and no other.
   - It is read from the mappings' records, which the compile already makes, so building it expands nothing. A record is
     asked three new things: the sets it will write, the associations, and its includes. The text is not enough: an
     include that swaps a store writes copies of the included sets.
   - #461, still open, keeps such an index with the model (`MappingIncludes`), but reads the expanded mappings. This
     changes what it reads, and adds the ids and the associations.
   - The resolver has eleven walks of the includes of its own. They ask the index. Each keeps its rule for choosing: the
     last include that has the class wins, but the first that has the id. One, which decodes an object reference, needs
     the key of every set and still expands them all.
2. **A function's type-checked body is kept with the model.** Only the functions the model holds, never a query's own.
   Each pair of editions has its own table, so a body checked for one edition never answers another. A body that is
   refused is not kept, and the next query is refused in the same words.

Neither needs a new mechanism: both are kept by `ModelContext.derived`, where a model keeps what follows from it. One
thread at a time uses a model, as today.

## What it costs

A held model grows with the part of it that has been queried. The model alone is 75 MB on the JVM.

| Queries so far | `main` | This |
|---|---|---|
| 1 | 12 MB more | 3 MB more |
| 100 | 13 MB | 10 MB |
| 1,000 | 15 MB | 23 MB |
| all 5,991 | 16 MB | 43 MB |

The compile check takes as long as on `main` (0.99 of its time on the JVM).

## What it will not do

- **Keep anything of a query:** no plan, no SQL, no type-checked query.
- **Hold models on the server.** It compiles the model again for each request, so a request gains only what its first
  query does, 65 to 70 ms on the JVM. Holding models there is a design of its own.
- **Expand part of a mapping.** The 2026-12-16 page expands "a mapping at a time, until a profile says a query's
  expansion matters", and that stays.
- **Change the compile check.** It type-checks each body once, as now.

## The proof

- Every stress query gives the same plan byte for byte, or the same refusal word for word.
- A test counts the mappings a query expands, over a mapping of many includes, one of which swaps a store.
- A test plans one query in two editions over one model, and each gets its own answer.
- A guard refuses a new walk of a mapping's includes in the resolver.
- Time and memory against `main` on the JVM and in Chromium, in both pull requests.

## Tier and landing

Tier 2, two pull requests after #461: the index, then the type-checked bodies.
