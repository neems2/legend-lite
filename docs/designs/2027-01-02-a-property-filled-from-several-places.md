# A property filled from several places (2027-01-02)

**Signed off:** not yet. It waits for the user.

Piece 4 of what is left of model to model (`docs/records/parity-program-2026-12-23/MODEL-TO-MODEL-PLAN.md`, "What is
left, in the order users need it"). No code is written before the sign-off.

## The problem

A project puts feeds together in three ways. None of them answers on `main` (asked 2027-01-02, from JSON and from
tables, with the models of the written tests named under "The finish line"):

| The way | In a mapping | `main` today |
|---|---|---|
| Several lines for one list | `kids[k1]: $src.emps, kids[k2]: $src` | every query that reads `kids` is refused by name |
| A line to a class that several sets map (a union) | `both: $src.emps`, where `t::B` is the union of `b1` and `b3` | fails: from JSON "0 mappings binding class", in a fetch over tables "cross-source children are not supported yet"; a filter over tables answers, through the old code |
| Two sources merged into one object | `*t::P: Operation { merge([p1, p2], {a, b \| $a.id == $b.id}) }` | every query of the class is refused |

## The rule

1. **A property's objects are its lists put together, in order.** A line to one set is one list: that set's objects,
   made of the line's values. Several lines are their lists, in the order the lines are written. A line to a union is
   one list for each member, in the union's order, each of the values that are of that member's source class. So a list
   of subtypes goes each to the set of its own class, and a value that two members can take is an object of each
   (legend-engine's answer).
2. **What is asked of the property is asked of each list,** and the answers meet in one of four ways, each of which
   `main` has already for two lists written together in one line:
   - a count adds up; "is there one" is an `or`; "is there none" and "do all" are an `and`;
   - a total, a largest, a joined text is over the values of all the lists, in order;
   - a fetch writes the lists one after another as one list, joined before they become JSON;
   - a derived property of the class reads the same objects.
3. **A merge is one set.** Its source is the first member's; each other member's source is the one object that the
   merge's condition ties to the first's, reached as an association's is. A property is the line of the member that
   maps it. Its answers are signed already (2026-12-25): one object for each record of the first source; two records
   that match raise an error; a source of which nothing is read is not read.

## What stays refused, by name

- Several lines for a plain value (legend-engine refuses the mapping too), and for a property of one object
  (`one[k1]: ..., one[k2]: ...`).
- The property as a query's column or as a step (`r|$r.kids.n`, `t::R.all().kids`). It stands on the rule of rows
  after a step (pull request #822) and is the next pull request after this build, not part of it.
- A property that two sets of a merge both map; a checked fetch of a merge.
- Anything else asked of several lists that rule 2 does not name (a sort, a cut, a `first`): refused by name, and
  listed in `FOLLOW-UPS.md`.

## How

- **The normalizer keeps every line,** in the order written. Today it keeps the last and the names to refuse with. It
  writes nothing new and copies nothing: each line is typed as one line is today.
- **The resolver has one new kind of value: several lists,** each a list of one set's objects as it holds them today.
  A step is applied to each list. Where the lists meet it uses what is there: the folds of two lists written together
  in a line (`Questions.ofEachList`), the values of several lists as one (`TypedConcatenate`), lists written in turn
  (`TypedSerializeGraph`).
- **A line to a union whose sets cannot be read as one** gives that same value, in place of a fall to the old code.
  That is the cause of the two failures in the table above.
- **A merge** is built by the resolver as the one set of rule 3, as the prototype did (`9f1747ad56`, on an old `main`).
- The lowering and the dialects change only if a fetched child cannot yet be two lists joined: then one typed node and
  one arm in each dialect, no SQL named in the lowering.

## The finish line

- The written tests pass, from JSON and from tables, on DuckDB, H2 and SQLite: `ModelToModelSeveralLinesTest` (14) and
  `ModelToModelMergeTest` (19), on the branch `claude/parity-corpus-growth`, each answer marked with where it comes
  from. `M2MPropertyMappedTwiceTest`'s refusals that the rule now answers change to the answers, named at the merge
  (as ruled 2026-12-25: "Change the tests").
- Legend-engine's own tests: its 4 of a merge and its 4 of several lines pass.
- The use-case suite gains a file for each way; no answer of `main`'s moves but a refusal to an answer.
- Before the first review: every function that can be asked of a list is listed and asked of several lists, and each
  either answers as rule 2 says or is refused by name.

## For the user

1. **A line to a set that the class's root leaves out** (`part[k1]: $src.emps, part[k4]: $src`, the root being the
   union of `k1` and `k2`). Pure puts its objects in; legend-engine drops the line with no error. Recommended: Pure's
   answer in lite's and Pure's editions, as the plan's table of answers has it; legend-engine's in its own edition, by
   the word of 2026-12-31 ("make all the engine quirks on engine door/edition").
2. **A derived property that counts the objects** (`n() { $this.kids->size() }`). Legend-engine counts none there and
   all of them in a filter: its two answers disagree. Recommended: every line counts, in every edition, with a
   register row. Pure's own answer is read from the pinned sources in the build; if it is not that, it comes back here.
3. **A union with one set in tables and the other in Pure, reached through a property** (the plan's fourth part).
   Recommended: not in this build. It gets its own trial after, and the old code that answers it (about 400 lines)
   stays until then.
