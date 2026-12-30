# Step 3: a checked fetch says where each object came from (built 2026-12-30)

`questions.py` writes the 26 questions, `answers.txt` holds what legend-engine 4.145.0 gave; core's worked answers
`mapped-checked` hold the same 26 with lite's answers, and 9 more that legend-engine was not asked (a rule's guard, a JSON
column's rules). **Agreed:** the user, 2026-12-27, to the 15 recorded answers over
tables that gain their `source`: "Agreed on step 3".

**Measured:** 77 of legend-engine's 231 (44 before, none lost); the line was 80. What is left: the last section.

## What legend-engine writes
`{"defects":[...],"source":{<the checked object it was made from>},"value":{...}}`, layer under layer, the innermost
`"source":{"number":<record's place, from 1>,"record":"<the record's own text>"}`.
- a source's `value` holds what the lines read of it, what the rules read of it, and what its own class's constraints read
- a source's `defects` are its own class's constraints (a mapped layer's too), with paths into its lists
- over tables: ASKED already (probe-bothchecked, legend-engine 4.145.0): `"source":{"defects":[],"value":{"k":1}}`, the source's
  checked object with no inner `source`, a table's row having no record. So ONE rule: every layer is written, the record only from JSON.
  A union of Pure sets: one tree for all its sets, a property only the other set reads is null there


## Is there another judge?
Pure itself: `graphFetchChecked` is legend-engine's own function (a NotImplementedFunction in core/pure/graphFetch/graphFetch.pure:32,38, run only by its plan), so legend-engine is the
only answer there is; `Checked<T>` (core/pure/dataQuality/dataQuality.pure:39) says what `source` is.

## What a source's `value` holds: read in legend-engine's code
graphExtension.pure:396-500 (`calculateSourceTree`), :772-797 (`enrichSourceTreeNode`), modelToModel.pure:295-312:
1. the target's tree first gets what the target's own rules read (only rules whose required properties are mapped);
2. for each property of that tree: every path its line reads of `$src`; a nested object's set puts its own paths at the end of the path that leads to it;
3. what the set's `~filter` reads, where the node is of the set's source class;
4. what the source class's own rules read (every level below too); the query's own filter adds nothing (its paths are the target's);
5. an explosion: the paths of every line of the set;
6. `sortTree()`: by the properties' names. A union: the first set's tree, the others' as subtype trees (asked: one tree, null for what a set does not read).
A property given the source's object as it is (no set): the target's tree below it.

## Asked: 26 basic checked fetches, 13 from JSON (J) and the same 13 over tables through a chain (T): `answers.txt`
- J and T answer alike in every one of the 13 but for the innermost `"source":{"number":n,"record":"..."}`, which only J has. So ONE rule for every kind of source.
- `narrow` {id}; `rule` (a target's rule reads v) {first,id}; `srcrule` {id,age} with the source's defect; `setfilter` {id,last}; `child` {id,orders:[{item}]};
  `childrule` defects `few@os[0]`, and in the source `less@orders[0]`; `path` {firm:{name},id}, `firm: null` where there is none; `nolinedown` as if the line were written;
  `computed` {first,id,last}: what the computed property reads, not itself; `itself` {first,id}; `layers`: the middle object with its own defects, then its own source.
- the names are in alphabetical order; what a rule adds comes after (`{"id":1,"age":30}`).
- legend-engine's own faults, not followed: `computedT` v is null over tables (a computed property read through a chain); `queryfilterT` {id} where `queryfilterJ` has {first,id}: from
  JSON the query's own filter adds what it reads, over a chain it does not. Lite has both as legend-engine has them: it makes every object of a record before it filters them,
  and filters a table's rows where they are.

## How it is built
- A node of a fetch's tree says where it is written: `TypedGraphTree.Place`, in the value, its defects only, or as the object's
  SOURCE (`TypedSerializeGraph.Child` carries it to the lowering). No new part of a fetch, and no special property names.
- `SourceTrees.serialize`: a checked fetch of objects that a set mapped in Pure makes gets one node more (`withSource`), an own
  object (`x|x`) over the set's source: what the tree's nodes and rules read of it (`read`), what the set's `~filter` reads,
  from records what the query's own filter reads (`filtered`), by their names (`asked`), then what the source class's own rules
  read. `again` carries the node through the next mapping layer: there its rules are its class's (`CheckedObject.root()`), and
  the next source goes inside.
- A property of the source that a table's JSON column holds is written as the graph of the document's object (`ofAColumn`).
- `GraphEmission.itsSource`: the innermost source, read from its store, is checked as any object of its class; a JSON
  connection's record adds `number` and `record` (`JsonSourceFrame.ofItself`) as its own source.
- `Lowerer.sourceOf`: a SOURCE child is written with its own hoisted defects; `CheckedEnvelope.wrap` writes
  `{"defects","source","value"}`.
- A source's rules are now checked in every checked fetch, so a rule must not fail it: a rule reads an optional value
  that it holds to one as its row holds it (`CheckedObject.asItsRowHolds`, for a class's own rules and for those of
  what it is made of), a record's as a table's column. Guarded (`isNotEmpty() && toOne() > 18`) it is false where there
  is no value; with no guard it has no verdict, which is the defect "Unable to evaluate constraint".
- A document in a JSON column whose class, or one written below it, has a constraint is refused by name
  (`SourceTrees.notChecked`): its objects are not checked there, and no empty `defects` is written for them.

## Where lite's text differs from the recorded answers
None in what is said. In how it is written: lite writes an object's plain values before its objects (`{"id":1,"firm":{…}}`
where legend-engine has `firm` first), as it does in any fetch, and legend-engine's tests compare JSON without regard to
the order of keys; the recorded `ruleDefinerPath` carries the recording's own package; the items of a table's list come in the
database's order. `computedT` is legend-engine's own fault (above), and lite's value there is what `main` gave before.

## Recorded answers that moved
19, each gaining its `source` and changing in nothing else: mapped-features (T and J: checked_fetch, checkedchild_fetch),
mapped-fetched (K l1-l5; O checked_with_no_rules, a_rule_below_an_object_of_the_row, a_rule_below_what_only_a_rule_reads;
P a_rule_at_its_object_s_date), mapped-links (EV checked_at_a_date), mapped-unions (U checked, U checked_own, R nav_checked),
json-column (checkedC g0, checkedchildC g0).

## What is left
- An object of the source with nothing read of it (a rule reads `$this.employees->size()`, the tree asks nothing below):
  legend-engine writes it empty (`"employees":[]`), lite leaves it out. 2 tests.
- A source's rule that reads through a list of the record (`$this.employees.address.street`): refused. 1 test.
- A rule that reads a required property the mapping leaves out: legend-engine reports the defect "Unable to evaluate
  constraint [0]: No mapping for property 'expected'", lite refuses the fetch. 4 tests.
- A rule of a class held in a table's JSON column: refused (above). A property a line reads at a date: left out of the
  source. Any error in a rule but a value that is not there still fails the fetch. `FOLLOW-UPS.md`, "A checked fetch".
- The checked fetches of the object itself (`view: $src`) with rules below: `FOLLOW-UPS.md`, "In a graph fetch".
- Not solved, stay out: a record that cannot be read (2), rules switched off by an option (2), a rule on a child through an
  association (2).

The tests, one by one: `../legend-engine-tests.tsv`.
