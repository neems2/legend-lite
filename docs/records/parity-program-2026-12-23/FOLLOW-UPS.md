# Model to model: what is left, so that none of it is lost (2026-12-26)

Written when step 2's first piece landed (#665), kept as each later piece lands. The user, 2026-12-26: "Let's do nested json but let's not lose all the
planner fixes as follow-up / Let's also not lose pure m2m and typed m2m/graph fetch as later follow-ups too".

An item leaves this page in the pull request that settles it. **The order, and what each step has to reach:
`MODEL-TO-MODEL-PLAN.md`**, the plan of record; the steps named here are its steps.

## The order

| | What | Its page |
|---|---|---|
| Step 2 | a source that is JSON, nested or not, and JSON in a table's column under a class mapped in Pure; a dated class made of one that keeps no dates | `MODEL-TO-MODEL-PLAN.md` |
| Steps 3 to 6 | checked fetches; merges, several lines, explosions; subtypes; small gaps | the same |
| Step 7 | **sections 1 and 2 of this page**, then `Firm.all().people->…` through a mapping | this page |
| Then | JSON in a table's column under a table's mapping; computed properties of an object that is not there | section 3; needs a design page |
| Then | what only Pure has of model to model; typed objects in place of JSON text | sections 4 and 5 |

## 1. The planner, after a step (step 7, first)

`F.all().people->…` asks of other objects than it starts from. After such a step the planner has faults, and they are
`main`'s: a query over plain tables shows each. In these rows firm 1 has Ann (1) and Bob (2), Ann the pets rex and tom
and the tags x and y, Bob the pet rex and the tag x.

| | The query | It answers | Right |
|---|---|---|---|
| a | `F.all().people->sortBy(p\|$p.id)->first()->project([y\|$y.id, y\|$y.pets.pn],['id','v'])` | `[1, rex]` | `[1, rex] [1, tom]` |
| b | `F.all().people->sortBy(p\|$p.id)->take(2).tags` | `x, y` | `x, y, x` |
| c | `F.all().people->sortBy(p\|$p.id)->drop(1)->project(…)`, the columns of a | from `[1, tom]` on | from `[2, rex]` on |
| d | `P.all()->sortBy(p\|-$p.id)->take(5).pets.pn`; with no cut too: `S.all()->sortBy(x\|-$x.k).nxt->project(~[k: x\|$x.k])` | the pets in any order | in the order of the people |
| e | `F.all().people->toOne()->project([y\|$y.id],['id'])` | every person | an error: there are several |
| f | `V.all(%2020-06-01)->map(v\|$v.of)->project(~[a: s\|$s.vs(%2021-06-01).now])`, `now` being `$this.same($this.businessDate).txt` | the version of 2020 | the version of 2021 |
| g | `$x.boss.nxt->filter(z\|$z.k > 1).nxt.name`, a column | an internal error, "converted-slot read in unrecognized shape" | an answer, or a refusal by name |
| h | `$x.boss.nxt->filter(z\|$z.nxt.name == 'b').name`, a column | refused; before #665 the filter was dropped | an answer |
| i | `S.all().nxts->filter(y\|$y.boss.k > 1).nxts->project(~[k: x\|$x.k])`, and `$x.nxts.nxts->filter(y\|$y.boss.k > 1).nxts->size()`, a column; `boss` is an association's end | asks the boss of the object the step was made from | the boss of the object it leads to |
| j | `$x.nxts->drop(1).boss.reports.name->joinStrings(',')`, a column | drops one of the reports | drops one of `nxts` |

- a to c: a cut after a step counts the rows of the joins above it. `StoreResolver.cutFirst` puts a cut beneath them, but
  not after a step.
- d: `FlattenOps.sortAboveCuts` does not state the sort again where the next thing is a step.
- f: `TemporalFrame.inForceAt` gives an object reached by a step the query's own dates.
- i: `StoreResolver.scopeMaterials` joins what an operation before the next step reads. The association's condition reads
  the first object's columns there: it is not put over the step's (`overRowOf`), as the two other places that join an
  association do. Of 3,000 random chains in a column over plain tables, 73 are wrong on `main`: 72 have this form, one is j.
- A filter that reads two objects, before a step to one of them (`S.all()->filter(x|$x.nxt.k == $x.boss.k).nxt`), answers
  since #665, where `main` fails inside. With a sort or a cut beside it, it has the faults of a to d, as a filter of one
  object has.
- g is not of a step alone: `main` refused it by name over a class mapped in Pure, and since #665 it fails there as it
  does over tables. The user was told and agreed that it waits.

**Then lift the refusal.** Because of these, a query over a class mapped in Pure still refuses to take the objects of
another set of the mapping as its rows (`SourceQueries.stepOf`), as `main` does. The user, 2026-12-26, to putting it back:
"First 2 changes for sure". What it holds back is known to be right already: the 21 queries of `climb/steps-as-rows.txt`, each
asked and refused in `WorkedAnswersTest` under the same name, three of
`ModelToModelNavigationTest.whatIsNotReadYetIsRefused`, and 782 of the 5,100 random questions.

## 2. The rest of what was found on the way

All of it is `main`'s too, over plain tables. `x` is a person: an optional `boss`, `firm`, `nick` and `age`, lists of `pets`,
`friends`, `staff` and `tags`; Ann has no nick, the pets rex and tom, and the tags x and y.

**Wrong, with no error.** Asked again on 2026-12-29, each as a column of `P.all()->project(…)`. The rest of this list was
fixed by #751 (`ListQuestionsTest`): a list behind an `if`, a `first()`, a cut, an optional value or object, or a value put
beside it; and a filter that was left out, behind another filter, where the query also reads the first step without one
(`$x.boss->filter(…).pets->filter(q|$x.boss.nick->isNotEmpty()).pn`).

| The query | It answers | Right |
|---|---|---|
| `$x.tags->toOne()`, for two tags | a row for each | an error |
| `'<' + $x.nick->toOne() + '>'`, for Ann; `$x.pets->toOneMany()`, for no pets | `<>`; no pets | an error (S384) |
| `$x.nick->map(n\|$x.words)`, `words` texts that a line reads through a join (`@Tags \| TAGS.T`) | Ann's words, who has no nick | none, as `$x.nick->map(n\|$x.tags)` answers |
| `$x.tags->plus()` on SQLite | 0 | the texts joined; DuckDB and H2: an error |
| `P.all().nick->sort()` on H2 and SQLite | an empty row for each person without | none |
| `['a','b']`, a written list alone as a column (`['a','b']->concatenate('c')` too) | one row, the list in its cell | a row for each; a row's own cells, `rows->map(r\|$r.values)`, come the same way, so the two are to be told apart first |
| `P.all().nick->map(n\|1)->isEmpty()`: the only rows hold no value | false | true |

And DuckDB 2.0.1's `common_subplan` optimizer gives a wrong answer for one of the random questions. It would be switched off
where `projection_pullup` is: `DuckDatabase`, `DuckDbHostOperations`, `python/legend_lite`.

**A test of a list, where there is nothing in the list.** It is nothing in place of false, so an object is left out that Pure
keeps. With `T` for `$x.pets->filter(t|$t.age > 3).pn == 'rex'`, of somebody none of whose pets the filter keeps:

- `!T`, `!=` in place of `==`, and `T == false`: right since #751, behind any number of filters
  (`SyntheticHeads.FilterCtx.beneathNot`, `Questions.listWhere`; register `not-equal-behind-two-filters`).
- `!(T || U)` and `!(T && U)`, where the list is one step to one object, filtered, and what is read of it is required:
  `!($x.boss->filter(b|$b.id > 100).n == 'a' || $x.id == 1)` leaves everybody out. The filter types the read as a list, so
  `Substitution.absentWith` does not mark its column as one that may be missing, and the `=` is not made false there. The
  filter of one object at most is to be typed as one at most. Over a step to many it is refused.
- `eq(T, false)`, `T->in([false])`, `T->toString() == 'false'`, `xor(T, true)`, and `T` compared with another
  test; a list that nothing filters has this fault too. Two such
  values that are both missing are not equal. In a sort by `T` the object comes last. As a column, or in a tree, `T` is null.
  Not built.

`T` itself, under `&&` and `||`, and as the condition of an `if` is right, but that two pets that match give the object
twice, as legend-engine's rows do; in Pure `['rex', 'rex'] == 'rex'` is false.

Until the fix, a graph fetch of objects told, or sorted, by a list that the query or a line filters is refused, `T` itself too
(`SyntheticHeads.filtersAList`), as it always was: `T.all()->filter(t|$t.mainPet.pn == 'rex')->graphFetch(…)`, `mainPet` a line
that filters. But where the tree holds a value that a line works out, the fetch is planned as a table's rows (`GraphValues`)
and answers: `T` right, the rest of the list above wrong, as on `main`. Whole objects with no tree are read alike, and are refused
since #665 where no line works a value out; before it `T` was right there and `!T` wrong.

Several lists put together, a merged class's sets or two that the query puts together, are answered as one of them is, so
wrong in a table where that is wrong; a fetch of them is refused whatever the lines (`ListsTogether.ofEachObject` asks each
list for a fetch of no property: that goes with the fix). Where two steps are filtered,
`$x.os->filter(…).qs->filter(…).nm != 'a'`, the answer is Pure's, as in a table (register `not-equal-behind-two-filters`).

**What a source's objects have, where the source is itself mapped in Pure.** Lost by #665, and wrong with no error; step 2's
JSON part takes it, which changes the same check (`ClassSources.given`). With `*t::O[o1]: Pure { i: … }`,
`t::O[o2]: Pure { i: …, item: … }` and their owner's line `o[o2]: $src.o`, a class made of `t::O` is asked what `o1`, the
default set, has, and not what `o2` has. Its `item` comes back empty in a fetch and is refused in a table; before #665 both
gave it. A source in tables is asked of the rows its line leads to (`SourceRows`): through the set the line names, an object
that its owner's row holds, a `map` over a path, and lists put together. Where the lists differ, one with the property and
one without, a table is refused.

**Planning a query of `let`s that each read the one before twice.** The time doubles with each `let`: in a column, 8 take
0.08 seconds to plan, 12 take 0.5, 16 more than 3 (2026-12-29, `main` too). A `let`'s value is one node read in many places, and
the walks of the planner that follow every child (`mapChildren`, `children`) meet it at each of its reads;
`TypedSpec.rewriteNodes` and `anyNode` meet it once.

**A cut that counts rows.** Over plain tables: `P.all()->sortBy(x|-$x.id)->take(3)->filter(x|($x.pets.pn == 'rex') ==
false)->take(5)`: only the last cut is put beneath the join of the list (`FlattenOps.cutBeneathAList`), and the first counts a
person once for each pet. A sort by such a value, `sortBy(x|$x.pets.pn == 'rex')`, gives a person once for each pet too.

**Refused, or an internal error.** Asked again the same day:

- A join named as a column of the main table: every query of a class that reads through it, "the column 'ST' already exists in
  the relation".
- An internal error: `$x.friends->filter(c|$c.boss.boss.firm.nm == 'one').staff->size()`; `$x.tags->tail()->count()`, and
  with `init()` (`size()` answers); `P.all()->distinct().tags`; `P.all()->exists(p|$p.id == 1)`, but on SQLite;
  `$x.pets->isDistinct()`.
- A function of each value of a list sorted, cut, without its repeats or of an optional object, asked for one value
  (`$x.pets.pn->sort()->map(v|$v + '!')->joinStrings(',')`, `…->distinct()->map(…)->or()`): refused, "class query under
  TypedMap"; `exists(…)` and `forAll(…)` of the same lists answer. The rows of values are to be mapped as a class's are.
- A list shown a row each where the optional object it is asked of is another's than the list's
  (`$x.boss->map(b|if($b.id > 1, |$b.pets.pn, |$x.pets.pn))`): an internal error ("IsolationWall"); asked for one value it answers.
- The one value of another object sorted and then cut, `$x.boss.nick->sort()->take(1)->size()`: an internal error
  ("ONE-STAMP/LIST-SHAPE"); `$x.nick->sort()->take(1)->size()`, the person's own, answers.
- Refused by name since #751, wrong with no error before it: a list cut short or without its repeats, and two lists put
  together, SHOWN a row each (`$x.pets.pn->distinct()`, `$x.tags->sort()->take(2)`, `$x.tags->concatenate('z')`,
  `$x.pets.pn->concatenate($x.pets->filter(…).pn)`). Asked for
  one value (`joinStrings`, `size`) each answers. A list of objects cut or without its repeats is refused the same way. The
  rows are to be planned as a list of each person's own and joined to the person: that is a design of its own. Of 2,960
  questions drawn at random on 2026-12-29, 559 are not answered, more than half of them for this.
- Refused by name since #751, where `main` left the condition out or asked it of the wrong object: a filter whose condition is
  of an object more than one step before it, other than the row's own
  (`P.all().staff->map(x|$x.boss->map(b|$b.tags->filter(t|$x.age > 45).t))`: "has no application site yet"); and on an
  association mapping a condition that takes a step of its own, `$x.staff.pets->filter(p|$x.boss.age < 35)` ("nested navigation
  'boss.age' inside an exists/isEmpty predicate", `main`'s too).
- Refused: `$x.pets->sortBy(…).pn`; `$x.pets->last().pn` and `$x.pets->at(0).pn`; `$x.pets.pn->filter(…)` as rows;
  `$x.nick->concatenate('z')->filter(…)`;
  `P.all()->distinct().pets->…`.

**In a graph fetch.** Found with step 2's second piece, and `main`'s too:

- Wrong, with no error. Of an object that its owner's row holds in part, `o(item: …) Otherwise([oset]: @SO)`, a fetch of
  the class of the tables writes null for `item`; a column is right. Over a class mapped in Pure from it the fetch is refused.
- Wrong, with no error. The object comes back once for each value: `$src.tags->toOne()` where there are several,
  `['k', 'l']->concatenate($src.tags)->joinStrings(',')`, and a list whose mapping works out a value of a join
  (`tagged: concat('t', @J | G.TAG)`; over the class of the tables too). A dated step behind another in one tree, over the
  class of the tables (`vs(%2020-06-01){txt, w(%2021-06-01){lab}}`), reads the second at another date. A list read through
  a join (`tags: @J | G.TAG`) writes a row whose column is empty as `null` (`["x",null]`); legend-engine leaves it out.
- An internal error: a fetch through a line that maps over a path, `$src.os->map(z|$z.s.o)`, where any property of the class `s` leads
  to is mapped with `Otherwise` ("association-leaf rewrite hit TypedNewInstance"). A column answers.
- `joinStrings`, `and()` and `or()` of an empty list are Pure's `""`, true and false in a fetch over a class mapped in Pure, and null
  in a column, over the class of the tables too.
- Refused: a value worked out of a list and of a value of the object's own; the object itself as a child, where its set's
  `~filter` may leave it out; two lists of objects put together and then fetched; a list sorted and then cut or mapped, the
  second in words that name no feature.
- Refused, over the class of the tables too: a fetch of what a step leads to whose tree goes on through a join
  (`S.all().ws->graphFetch(#{W{lab,zs{zz}}}#)`), so a line of two steps (`ws: $src.next.ws`) whose objects are fetched with such a list.
- Refused, and step 3's, with the checked fetches: a checked fetch of the object itself (`view: $src`), or of an embedded one, whose
  class has constraints, and of a list of one (`views: $src`) with constraints below it. legend-engine reports them, the path of a list's with
  its index, 0. The place is `GraphEmission.ofTheRow`; `CheckedDefectsToLists.prefixed` writes no index but a path's last.
- A computed property of a class over tables that gives a list (`$this.tags->map(…)`): refused; with `first()`, `sort()` or
  `distinct()` an internal error; `$this.pets.pn` a raw database error. Over a class mapped in Pure the same lines answer.

**Dates.** Asked again the same day:

- A step at a date of the row, behind another step, shown as rows (`$x.next.prices($x.day).amount`), and one step at a date
  worked out of the row (`$x.prices($x.day->adjust(…)).amount`): refused by name; `main` reads every version, or fails
  inside. The step should join where the object and the row are both at hand. For the second,
  `TemporalFrame.outerColumnDate` with a left row and a chain of one is the start.
- A dated step from every version of an object, as a column (`$x.wsAllVersions.zs.zz`): refused, over the class of the tables too; a graph
  fetch answers it, at the owner's date.
- A dated property read where no date is in force, because its owner's class keeps none (`$x.undated.ws`): refused over tables, as
  legend-engine asks for a date; every version through a mapping, as on `main`.
- A class with one kind of date (business) made of one with the other (processing): refused where the date asked for would have to be the
  source's; a date the query states itself (`$x.ws(%2020-06-01)`) reads the source's versions by it, as on `main`.
- `S.all()->map(x|$x.prices($x.day))`; a further step at the object's own date, under a root with no dates
  (`$s.vs(%2021-06-01).now` of f above; legend-engine answers it); a dated list behind the row's own filtered object:
  refused.

**Classes merged from two sets, and links.** Found with step 2's third piece, 2026-12-26, and `main`'s too:

- Wrong, with no error. A union one of whose sets maps a subclass leaves that set's objects out of `T.all()` (the subtypes
  step). A cross-store association between two classes in tables, its line written for one set of a union, gives the
  other set's objects the link too.
- Wrong, with no error. A list whose line names a union of sets, `uo[uu]: @SO`, put together with another one: where the two sets
  of `uu` and `o` give three objects, `$x.uo->concatenate($x.o).lost` gives one row (its `size()` says three). Over the class of the
  tables, and over one mapped in Pure from it.
- A raw error: a list of values read through a link, after a sort or a cut of a union all of whose sets are mapped in Pure
  ("IsolationWall"); a list of a query's own values asked `count()` after `distinct()` or `concatenate(…)`, and
  `T.all().opt->count()` where the only set has no line for `opt` ("UnfoldableRef").
- Refused by name: a list read as a value, or a step, after a cut of several lists, two that the query puts together or a
  union's (a question of the list is answered): `main` refuses the first, and leaves out what the objects of the sets mapped in
  Pure hold in a union with a set in tables. To answer it the lists are to be joined after the cut, or the objects numbered
  before; a link from one set to its class's default set and to a further one, or to several, that no union puts together, where
  `main` gives the default set's objects alone; a line that names a second union of a class, and a union of unions,
  where a set of it is mapped in Pure; a list a join gathers, of a union in tables, by a property-space link that only
  some of its sets have; `reverse()`, `toOneMany()`, `distinct()`, `tail()` and `exists(…)` of two lists the query puts
  together; a checked fetch of every version of a dated class whose rules read a dated property, which `main` answers
  wrong (every version's objects counted).
- Refused in unclear words: `$o.ts->forAll(…)`, `ts` leading to a merged class; an inheritance union over sets mapped in
  Pure ("has 0 mappings binding class").
- legend-engine matches two empty keys in a cross-store it reads in memory (null is null), lite none. It reads nothing by
  the direction an association's lines leave out; lite reads that direction from the other's line, as `main` does.

**Noted while working and not asked again since: ask each before touching it.**

- The date of an object of an all-versions step is taken as the query's. An embedded object read at another date in a filter,
  its own list read after it: an internal error. A class's `~filter` through a dated table, under an embedded step at another
  date.
- An association whose own side is read through a join: an internal error. A mapping's `~filter` through the same join as a
  property: a type error. An embedded object's own step (`P.all().firm.addr.sites.id`): refused. Two columns through one
  mapped step, one of them a count: an internal error.
- JSON: `count()` of a list; a class's `groupBy` over a record's own list; a `map` over a written list whose function gives a
  list; an object or a list inside a record, fetched. `average()` of an empty list in a transform.
- A Pure class mapping that `extends`; a line to a class whose only set has an id; a one-table hierarchy that maps and
  compares its key in both sets: refused.
- Cypher: an `OPTIONAL MATCH` gives a null row for a dangling link beside a real match; a `MATCH` counts a junction row that
  leads to nobody. `$y->first()` over a window ordered descending: 3 on DuckDB, 1 on SQLite. H2: a concatenate of a joined
  value repeats rows (its floor, #1344).
- A query's variable named `_o` could be taken for the planner's own (`Questions.each`).
- Refused: a function mapped over a kept object that itself maps over a filtered step; whether one object behind a kept one
  is there (`$x.next->isEmpty()` of it); the row's own object given through `toOne`, `first`, `distinct`, `[$x]` or an `if`
  before a list is read of it; an embedded object given to a union.
- An internal or a raw error: `$x.people->concatenate($x.others)->first().name` where a column's name has a dot in it; a
  cast, at a query's root, of an object that is not there; `median` on SQLite; on H2, grouping by whether a list is empty and
  then filtering on that; a mapping's line over a derived property, or a `map` of an optional object; a question about
  `$v.milestoning`; a value the database cannot compute for a row that a filter leaves out.
- Over a record of a JSON source: a column that filters the record's own list, and a filtered list of a class mapped in Pure
  over JSON, are internal errors; `$src.best.size->distinct()` of an object that is not there gives a list of one null.
- `sort()->limit(n)->sum()` and `drop(n)` of no values give 0 where a plain sum gives null. An association asked about
  through another reads the table between them twice.
- SQL that is right but more than it needs to be: `7 IS NOT NULL` for a constant; `coalesce(x IN (…), FALSE)`; DuckDB lists
  for a `+` of texts that may be absent; `ORDER BY 1` for `sortBy(x|1)`.
- At a root, what a step after a sort or a cut leads to comes in no stated order.

**The tests.** The 5,713 copied stress services (a Pure mapping put in front of each) and the 5,100 random questions are not
in the repository. They found most of this page, and are worth keeping as tests. 456 questions of lists drawn at random, each
with Pure's answer, are (`core/src/test/resources/list-questions/`, `ListQuestionsTest`).

## 3. Computed properties of an object that is not there

`$p.boss.fullName`, where there is no boss. Pure's own rule: the dot over anything but exactly one object is a `map`, so
nobody gives nothing. The user, 2026-12-25: "Yes pure's answers"; delivered for `->map(…)`, not yet for the dot.

- The type-checker's change is small (`Typer.derived`). What it needs is **one** normal form for "a map over one optional
  object", made before any question is taken: a path where the body only walks on, a guarded value where it computes. A
  first attempt gave four later places a special case each, and was taken out.
- It makes four more of legend-engine's tests fail (all read a computed property of somebody who is not there), and the SQL
  of ten groups longer. Both need the user's yes, with the design.

## 4. Pure's richer model to model

The user, 2026-12-24: "we should look at what pure does for model to model bc I think it let's users do richer things
than engine and we actually want to bring those features into lite".

What Pure's mapping language has and legend-engine keeps only in part. A trial of it on `claude/parity-corpus-growth`
(`0fd6dc352a`, `climb/pure-extras-findings.md` there): each fits the same rewrite, and none needs a second mechanism.

| | Of legend-engine's own tests, right in the trial | Not solved |
|---|---|---|
| A merge of sources | 4 of 4 | (what several matches give is ruled: 2026-12-25) |
| One source object making many (`p*`) | 14 of 29 | two lists at once; a list written out; over tables |
| Several lines for one property | 5 of 7 | as a column; for a property of one object |
| Subtypes (`instanceOf`, a cast, `match`) | 12 | `typeName()`; a `match` that gives a list |
| JSON held in a table's column | 41 of 156 (32 before) | a table with no single key; a column reached through a join; `extractFromSemiStructured` |

Steps 2, 4 and 5 take what legend-engine has of these. What only Pure has comes after them: the same over tables, an object
property with no line, which Pure's own `T.all()` takes from its source as it does a plain value (legend-engine writes
`null`, or refuses), and whatever else legend-pure's own reference and executor (`core/store/m2m/inMemory.pure`) allow, still
to be read through for it.

## 5. Typed objects in place of JSON text

The user, 2026-12-24: "we want to see if makes sense to return typed objects from the database like structs instead of
json strings from m2m and graph fetch - I'm not 100% sure it's possible or even the right thing to do".

**Possible, and right for correct answers and for readers that want values; not faster for JSON.** Measured on DuckDB
2.0.1, lite's own SQL, warm, in milliseconds:

| | JSON from the database (today) | objects, JSON written in Java | objects, values read |
|---|---|---|---|
| 1,000,000 flat objects | 293 to 298 | 260 to 265 | 101 to 106 |
| 200,000 people, a home and 5 addresses each | 350 to 356 | 395 to 402 | 280 to 326 |

- The plan says what the object looks like; the SQL builds it with the node `Class.all()` already uses
  (`SqlExpr.StructLit`); each format has one writer. Every JSON answer stays the same bytes: that is the test.
- It takes the spelling of JSON out of the SQL (`Fold.jsonDateWrap`, `SnapshotEnvelope.mergePatchObject`, the cast to text),
  and ends the reading again of a fetch's text at legend-engine's door (S465). A fetch asked for Arrow gets typed columns.
- To measure first: H2 and Postgres, which hold an object as their own JSON.
- Three pull requests: DuckDB and lite's JSON; the other databases; the options, the deletions and Arrow. A design page for
  the user's signature comes before the first.

## 6. Parked, on branches of their own

- #603, chains of joins between sets: green and reviewed, a draft. Six answers move, each `main`'s and legend-engine's.
- `claude/parity-union-direct-join` (`679460f73f`) and `claude/parity-gathered-lists`: no pull request.
- #604, the first whole draft of model to model: its parts are taken by the steps. Not to be merged.
- #495, #545, #586; and #486, #521, #565, #567, whose place JSON in a table's column takes: under a class mapped in Pure in
  step 2, under a table's mapping in a project of its own after the plan.
