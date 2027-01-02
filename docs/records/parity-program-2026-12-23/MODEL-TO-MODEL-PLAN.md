# Model to model and graph fetch: where it stands, and what is left (2026-12-29)

The plan of record. Written 2026-12-27 as a hand-over (the user: "I want to wrap up step 2 b and c then we pause and move
rest of the steps to a new session with nice write up of what is remaining"), and put in a new order on 2026-12-29, when
the user gave the program its goals:

> 1/ m2m and graph fetch at least as good as upstream legend-engine
>
> 2/ m2m and graph fetch layering on some of the features that only pure could do that engine could not (like ^Class)
>
> 3/ see if makes sense to change our m2m and graph fetch to return typed values from the database like structs/jsonb
> instead of json strings
>
> In that order
>
> I want you though to make sure we get the big chunky important pieces of work done first that users actually
> want/use/care about - not rabbit hole on weird edge cases - then when we have the big pieces that users actually care
> about we can go for crazy edge cases - but I want to get the big pieces on to main first

**Model to model** is a class filled from another class by a mapping written in Pure:

    *t::Person: Pure { ~src s::Row   name: $src.first + ' ' + $src.last,   firm: $src.firm }

The signed design, `docs/designs/2026-12-24-model-to-model-whole.md`, in one line: a query over such a class is rewritten
into the same query over its source, and the ordinary planner answers it.

## In short

- **On `main`:** step 1 (merged classes and links), step 2a (a property with no line), step 2b (nested JSON, pull request #727,
  landed 2026-12-30) and step 2c with the first piece of step 2d (JSON columns, the user's "big big feature ask", pull request
  #760, landed 2026-12-30): a column's document read under a class mapped in Pure, 80 of its 94 questions right as planned, and
  read by a query's own code over the table's class. From tables, from a JSON document and from a JSON column the basics work.
  Step 2d's second piece (pull request #765, landed 2026-12-30): a JSON column of rows that a relation function makes
  (`~func`), and of a table with no key, read as a table's is. Legend-engine's JSON column tests: 67 of 156. Of the 89 left,
  40 read an object's class from the document (step 5) and 17 want `explodeSemiStructured`; 18 are the rest of step 2d.
- **Step 3 is on `main` too (pull request #766, landed 2026-12-30):** a checked fetch says where each object came
  from, from tables, from JSON and from a JSON column. Legend-engine's model to model tests: 44 to 75 of 231, none lost. The
  source's own rules are not read or worked out yet (the user, 2026-12-30: "Yes"): two faults of `main`'s stand under them,
  each a piece of its own.
- **`&&` and `||` read as a value are on `main` (pull request #769, landed 2026-12-30):** a bug in today's product, and
  the first of those two faults. Each side is worked out only where Pure reads it
  (`docs/designs/2026-12-30-and-or-in-order.md`).
- **`^Class` is on `main` (step 8's first part, pull request #777, landed 2027-01-01):** an object made in a line of a
  mapping written in Pure is fetched as Pure makes it (`docs/designs/2026-12-30-an-object-made-in-a-line.md`, signed
  2026-12-30). What keeps projects from moving off Pure is listed, asked of both engines, in
  `model-to-model/step-8/ANSWERS.md`. Its second part is on `main` too (pull request #802, landed 2027-01-01): an
  object made for each item of a list that reads the list's owner.
- **Subtypes' first two pieces are on `main` (step 5; pull request #780, landed 2027-01-01):** a JSON record says its
  class by its `"@type"`, read as legend-engine's reader reads it, for `instanceOf`, a cast and `match` in a mapping's
  line; and a checked fetch of such a record shows, as its source, what the record holds as the class it was read as.
- **The rest of JSON columns is on `main` (step 2d's third and fourth pieces; pull request #789, landed 2027-01-01):**
  the class of an object a column holds and what a subclass adds, one item of a held list by its place, `typeName()`,
  and a join through a list (`explodeSemiStructured`; `docs/designs/2026-12-31-a-join-through-a-list.md`, signed
  2027-01-01). Legend-engine's JSON column tests: 67 to 107 of 156. Its model to model tests: 91 of 231.
- **Step 6 is begun:** functions in a mapping's line are on `main` (pull request #801, landed 2027-01-01), and so are
  a fetch's serializer options (keys of no value, empty lists, a DateTime's format; pull request #811, landed
  2027-01-01): 4 of legend-engine's 7 tests of them pass, and the other 3 stop at a DateTime that the reader of a JSON
  source does not take (`FOLLOW-UPS.md`). Legend-engine's model to model tests: 95 of 231.
- **The use-case suite is on `main`** (pull request #796, landed 2026-12-31): item 4 of "Start here".
- **The order's first piece is begun: a total and a joined text of a list of nothing are on `main`** (pull request
  #815, landed 2027-01-02; `docs/designs/2026-12-31-a-list-of-nothing.md`, signed that day): `0` and `''` over tables
  as over JSON, in lite's and Pure's editions, and legend-engine's edition keeps its SQL's answer by functions of
  the edition. Its second part, the rows after a step, is next to it.
- **Then what is left, in the order users need it** ("The order", its second table; the user, 2027-01-01: "We need to
  write this down so we don't stray, then do it"): a total and a joined text of a list of nothing; a list's items as a
  query's rows; the latest of a sorted list; one property filled from several places; the rules of a checked fetch;
  dated classes over JSON; the rest of subtypes. After them `toOne()`, the small gaps and the edge cases, and typed
  values last.

## Start here

1. Read this page, then `MODEL-TO-MODEL-WORKING.md` (the tools, the measures, the code, what went wrong before). Rare things that are still
   wrong or refused are in `FOLLOW-UPS.md`.
2. **What is next (2027-01-01): the second table of "The order", "What is left, in the order users need it", from
   its top, one piece at a time.** The user, 2027-01-01: "We need to write this down so we don't stray, then do it".
   - **Nothing outside that table is begun before it is done.** What a piece turns up that is not its own goes to
     `FOLLOW-UPS.md` and to the suite, and the piece goes on. A change of the table's order is told to the user
     first, with its reason.
   - **The first piece is a total and a joined text of a list of nothing:** its first part is built and measured
     (pull request #815, landed 2027-01-02). Its second part, the rows after a step, is a pull request of its
     own.
   - **The two pieces built and parked are not merged as they are.** #790 (a rule over a property the mapping leaves
     out) and #791 (one object for each item of a list) are stacked on the branch that landed as #789 and were
     measured on an old `main`, and an independent read of their pages (2027-01-01) asked for changes to both, which
     the table names. Each is built again on `main` when its row comes. #802 took the place of #791's made objects'
     half.
   - **A piece that needs a design page has it signed by the user before its build is grown** (`AGENTS.md`, "Design
     first"). A trial that measures the page is not the build.
   - **After the table: `toOne()` of an object a record holds, looked at closely** (the user, 2027-01-01: "let's
     do the other big chunky pieces of work before we revist toOne"). It
     has no raise of its own in lite, which is why the JSON column pieces needed a guard and failed three looks:
     `FOLLOW-UPS.md`, "`toOne()` of an object a record holds has no raise of its own", says what is known (Pure
     raises in Java; legend-engine's SQL writes nothing for it; lite raises only where the object is read), what is
     recorded as wrong, and what to look at. It is a new mechanism: homework and a design page first, the user's
     sign-off, then the build, which deletes the guard (`CorrelatedSubselects`: `asksItsRowsFirst`, `declaredOne`).
   - A pull request of this program that is green, reviewed and holds no decision of the user's is merged without
     asking (the user, 2027-01-01).
3. **Each piece is built the same way:** from the latest `main`, a small pull request (the user,
   2026-12-30: the big pieces first, no edge cases before them). Before any code, ask `main` around the piece; where a
   step's numbers come from an old trial (steps 4 and 5: 560 commits behind `main`), make a fresh trial first. Before its
   review, ask `main`'s build and the branch's the same questions: none may be answered worse. After two failed reviews,
   stop and go to the user. The rest of step 2d (`model-to-model/step-2d/PLAN.md`: one item by its place, a filter over a list, a value behind two
   joins; 18 tests) and the two wrong answers on DuckDB that came with #727 (`FOLLOW-UPS.md`, "Wrong on DuckDB": equal keys of a
   sorted list, `distinct()` after a `filter` or a `map`) come after them.
4. **The use-case suite judges every piece** (`model-to-model/grid/README.md`, "The suite CI runs"; `UseCasesTest`): the
   queries a user would write and every query a review has asked, with what lite answers to each, right, wrong or
   refused, run on every pull request. A piece's pull request records its files again and its diff of them is what the
   piece changes: a refusal turned into an answer, and no answer moved that the piece did not mean to move. Every query
   a review asks goes into the suite before the fix does.

## A list of one, and a document that does not fit

A person's `firm`, a single object, that a JSON document writes as a list of one (`"firm": [{"name": "Bolt"}]`): legend-engine's
reader takes it as the object; a database's own read finds nothing, and so did `main` before #727 (`data -> 'firm' ->> 'name'`: null,
measured). #727 accepts it in every read, which asks "an object, or a list of one?" at each object on the way. Three of its four
reviews found a fault in how those questions were written, each fixed by its cause: the questions are a chain, none written inside
another, and the one of a list of one is asked what an object alone is. What it costs for good: a value behind ten objects is 8,100
characters of SQL against 440. Cutting it was put to the user on 2026-12-29 and not ruled; it landed kept.

**The user's questions, and what was found (2026-12-29).** "The problem is that we would probably want to reject it not silently
ignore? Which is basically almost the same sql? Or do an element retrieval from the database and let database throw if gets
list instead of single? Does this also kind of relate to our goal three". Read from the pinned sources and measured:
- Legend-engine's reader of a document reads every property as a list (a list, or one value as a list of one:
  `JsonDataReader.acceptMany`) and then counts (`jsonReader.pure:267`: "Invalid multiplicity for firm: expected [0..1] found
  [2]"). So a list of one is the object, a list of two is an error, and one value where a list is declared is a list of one.
- Its function for a JSON column on H2 asks Jackson for an object (`LegendH2Extensions.java:71`, `readValue(…, HashMap.class)`).
- DuckDB 1.3.0: a plain read of `"firm": [{…}]` is null, with no error; `json_transform_strict` and a cast to a STRUCT raise
  "Expected OBJECT, but got ARRAY: [{"name":"Bolt"}]", and "Expected ARRAY, but got OBJECT" the other way round.
- Lite, of a table's column on the session branch: a list of one and a list of two where one object is declared read as no
  object, with no error; one value where a list is declared reads as a list of one.
- Asked at each read, accepting and rejecting are the same SQL: the cost is the asking.

**Recommended to the user in answer, not ruled:** reject a document that does not fit, by name and once a document, by the
database's strict conversion to a typed value, as the first piece of typed values on DuckDB; keep one value read as a list of one.

## The order

The user's goals and words of 2026-12-29, in the order told to the user on 2026-12-30 (asked: "How should we execute to get
to our goals in whatever order you think is the best"). It is held: a change is told to the user once, with its reason. The
steps keep their numbers, which other pages cite; this is the order they are done in.

| | Step | Why here |
|---|---|---|
| 1 | **2b.** Nested JSON | landed 2026-12-30 (#727) |
| 2 | **2c, 2d.** JSON columns: under a mapping in Pure, and in a table's own mapping | landed 2026-12-30 (#760, #765) and 2027-01-01 (#789: 107 of legend-engine's 156 JSON column tests). "people really want to be able to read json columns , this was just not very well supported in legend until recently but it is a big big feature ask" |
| 3 | **3.** A checked fetch says where each object came from | landed 2026-12-30 (#766); the source's own rules wait for rows 4 and 7 |
| 4 | `&&` and `||` read as a value work out only what Pure reads | landed 2026-12-30 (#769). A bug in today's product, in any query: the usual guarded rule raised |
| 5 | **8.** What only Pure's mappings do, `^Class` first | `^Class` landed 2027-01-01 (#777): its first part; its second landed that day too (#802); what is left of it is in `FOLLOW-UPS.md`. "the big chunky important use cases are still in Pure and cannot move to engine bc it doesn't support ^Class and possibly other things but I know new ^Class was a big part of not being able to migrate" |
| 6 | **5.** Subtypes | Two pieces landed 2027-01-01 (#780): a JSON record says its class, and its checked fetch (11 of legend-engine's model to model tests); an object a JSON column holds says its class too (#789). Left: 15 of those tests, and about 40 of its JSON column tests |
| 7 | A rule that raises is written as a defect, not a failed fetch; then the source's own rules are worked out | legend-engine's way; six of its tests wait |
| 8 | **4.** The other ways to fill an object: a merge, several lines, one object for each item of a list | a fresh trial first. Its made objects' half is built (2027-01-01, #802): the objects made of a list read the list's owner, by the lowering's own stack of rows, which takes the place of that half of the parked #791 |
| 9 | **6.** The small gaps (begun 2027-01-01: #801, and the serializer's options), then **7.** the edge cases | "then when we have the big pieces that users actually care about we can go for crazy edge cases" |
| later | A mapping written in the query | "Map written in query is very cool but it can come later once we have engine and pure functionality actually working for big pieces" |
| last | Typed values in place of JSON text, DuckDB first | "Yes goal 3 can be last starting with duck" |
| not planned | `internalize` and `externalize`; old-style mapping tests | "I'm honestly not sure about internal/external and old style mappings" |

### What is left, in the order users need it (2027-01-01)

The user, 2027-01-01, asked "So what are the things that matter to users more? Can we/should we start with those?", was
given this list, and said: "We need to write this down so we don't stray, then do it". It is the order of what is left
of rows 6 to 9 above, and it is held as they are: nothing outside it is begun before it is done, and a change of it is
told to the user first. The order is a judgment of how mappings are written, checked by an independent read of the
three parked design pages (2027-01-01). It is not counted on a project's own mappings: when the user names one, what
its mappings use is counted and the order is checked against it.

| | What a user gets | Why here | Where it stands | What is done, in order |
|---|---|---|---|---|
| 1 | **A total and a joined text of a list of nothing.** A firm with no employees has `$f.employees.salary->sum()` of `0` and a joined text of `''`, over tables as over JSON, and `sum() + 1` is `1`: Pure's answers, in lite's and Pure's editions. Legend-engine's edition keeps what it answers | every query that totals or joins a list to many. Today one query answers by where its data lives, and the same line of a mapping answers `''` fetched and no value as a column (`use-cases/sorted-first-in-a-line`: `TakeOneT`) | the page `docs/designs/2026-12-31-a-list-of-nothing.md`, amended as this row asked and again as it was built (2027-01-01). **Its first part is on `main`** (pull request #815, landed 2027-01-02; the page's sign-off, that day): the totals and the joined texts; 124 of `main`'s recorded answers move to Pure's, 38 of them answers the suite records as wrong, and legend-engine's edition keeps its SQL's answers by ten functions of the edition | (1) The first part: landed, pull request #815. (2) The rows after a step (`Firm.all().employees->project(...)` keeps no row for an owner with none, in lite's and Pure's editions), a pull request of its own: the edition's choice is held by the node, and 46 answers move. Left as it is, by the page as built: a group's total whose every value is absent (register `group-total-of-nothing`), until the SQL door writes its own function |
| 2 | **A list's items as the rows of a query.** One object for each item of a list, asked at a query's root: a starred line (`name*: $src.emps.name`) and `Firm.all().people->…` through a mapping, with a filter, a sort, `take` and a count over them | flattening a parent and its children into rows is the commonest reason to write a mapping | The page `docs/designs/2027-01-01-a-lists-items-as-the-rows-of-a-query.md`, signed 2027-01-02 with its two choices as recommended. **Its first pull request is the starred set read as a property** (branch `claude/list-items-as-rows`): the set's function and a line that hands it a source object, in the normalizer, which the parked #791 had built on an old `main`; its made objects' half is #802's. The set asked at the root is not built (3 of legend-engine's model to model tests and the 18 "row explosion" tests of its mapping features wait for it), and `Firm.all().people->…` is refused (step 7's last) | One design page in the place of #791's: the set's function is the one meaning, and a query's root and a property are two readers of it. It takes in what #791's page refuses and a user writes: a list of plain values; a list written in the line (`side*: [$src.a, $src.b]`, one trade as two legs), paired by place; a set with a `~filter`. Done: a fresh trial on `main`, the user's sign-off. The build, in order: (1) the starred set read as a property; (2) a fetch of the objects made of a list of plain values and of a list written in the line, which `main` refuses in Pure's spelling too, so they are the resolver's; (3) the set at a query's root, after row 1's second part |
| 3 | **The latest of a sorted list.** `$src.orders->sortBy(o\|$o.date)->last().amount`, and what is read of the first of a sorted list beyond its own required values | "the latest order", "the main address": lines most mappings have | measured 2027-01-01 (`use-cases/sorted-first-in-a-line`, 40 questions from JSON and tables): the first of a sorted list answers for a value the item must have, and so do `take(1)` and a joined text of the sorted list; `last()` is refused, and so is a value the first may lack, an object it holds and a list it holds. As a query's column (`use-cases/sheet-lists`, 55 questions): 31 answer, 15 are refused, 6 are wrong, 3 fail | a small piece: `last()` first; then the reads of the first of a list, with row 2 where they share its cause |
| 4 | **One property filled from several places** (step 4). Two sources merged into one object (`merge`); one list filled by several lines (`kids[a]: $src.x, kids[b]: $src.y`); a list of subtypes, each mapped by its own set | how projects put feeds together and map a list of several classes. It deletes the old code that still answers a merged class (about 400 lines: "The old code goes with the steps") | prototypes on an old `main` pass legend-engine's 4 tests of a merge and its 4 of several lines; tests are written on `claude/parity-corpus-growth`; no design page | a fresh trial on `main`; step 4's design page (one page: a property whose objects come from several lists); the user's sign-off; the build |
| 5 | **A checked fetch reports the source's own broken rules, and a rule it cannot work out as a defect** (row 7 above) | it is what `graphFetchChecked` is for. Today the source's defects are always empty | #790 built a rule over a property the mapping leaves out (4 of legend-engine's tests; register row `checked-rule-over-an-unfetched-property`, not ruled). The source's rules are not read: two faults of `main`'s stand under them (step 3) | #790's piece is built again on `main`, changed as the independent read asked: the functions it covers are said by what they do (each works out every argument first, and nothing before it can fail), not by a list; the mark of a value that is not there is a typed node, not a prefix of a name. Then a trial: inside a rule, `toOne()` of a value that is not there stays empty, which a checked fetch writes as "Unable to evaluate constraint" already. The source's rules are switched on only when no fetch that answers today fails by it |
| 6 | **Dated classes over JSON.** Every version of an object; a dated class filled from one that keeps no dates | dated models are usual in finance | not started: 8 of legend-engine's tests. The answer was ruled 2026-12-29 | built as ruled (step 6's first row) |
| 7 | **The rest of subtypes** (step 5). `typePath`, a `match` that gives a list, and what step 5 lists as left | the most tests left of any row: 15 model to model tests and about 40 JSON column tests | two pieces are on `main` (#780), and a JSON column's object says its class (#789) | a fresh count of the tests by cause, then piece by piece |

After the table: `toOne()` of an object a record holds ("Start here"); the rest of step 6's small gaps and step 7's
edge cases; a mapping written in the query, later; typed values, last. The independent read would put row 7 before
row 5, for its count of tests; the order here is the one the user was given.

## What works, and what does not

| | From tables | From JSON | From a JSON column |
|---|---|---|---|
| Plain values: renamed, joined, computed, missing ones, dates, enumerations, the mapping's `~filter`, computed properties | yes | yes | yes |
| Objects: one, one behind another, the row's own, one of the same class; an association; a line that names one of two sets | yes | yes | yes (with step 2c) |
| Lists: of objects, of values; count, sum, join, "one of them …", some of them | yes | yes | yes (with step 2c) |
| Queries: filter, sort, take, group, distinct, count; as columns or as nested JSON | yes | yes | yes (with step 2c) |
| Merged classes (a union), a mapping over a mapping, a property with no line | yes | yes | yes (with step 2c) |
| Links between two mapped classes (XStore) | yes | yes | not asked |
| The first object of a list, as a column (`$src.orders->sortBy(…)->first()`) | no: step 7 | no: step 7 | no: step 7 |
| Dated classes | yes | in part: step 6 | not asked |
| A checked fetch: broken rules | yes | yes | yes (a child's rules with step 2c) |
| A checked fetch: the source record | yes (with step 3) | yes (with step 3) | yes (with step 3) |
| An object made in a line, `^Firm(…)`, when it is fetched | yes (with step 8's first part), but one made only for some rows | yes (with step 8's first part) | yes (with step 8's first part) |
| One list filled by several lines; one object for each item of a list (`name*:`); two sources merged into one object | no: step 4 | no: step 4 | no: step 4 |
| Subtypes: `instanceOf`, `match`, a cast | yes, over an inheritance of tables | yes (with step 5's first two pieces), but `typeName()` and a `match` over a list | no: step 5 |
| `Firm.all().people->…`, where `people` are mapped objects, as the query's rows | no: step 7 | no: step 7 | no: step 7 |

DuckDB is the database all of this is measured on. H2 answers objects inside JSON, not lists inside JSON; SQLite answers
nearly all.

## The numbers

| After | Features from tables (of 94) | From JSON (of 94) | From a JSON column (of 94) | Nested JSON stress tests (of 242) | Legend-engine's own tests (of 231) |
|---|---|---|---|---|---|
| Before step 1 | 79 | 42 | | 42 | 31 |
| Step 2a: `main` on 2026-12-27 | 86 | 45 | | 42 | 31 |
| **Step 2b: #727, measured again on its merge with `main` of 2026-12-29** | **86** | **86** | **44** | **232** | **44** |
| **Step 2c: built on `claude/sleepy-cray-7wgmr2`, measured 2026-12-29** | **86** | **86** | **80** | 232 | 44 |
| **Step 3: built on `claude/sleepy-cray-7wgmr2`, measured 2026-12-30** | 86 | 86 | 80 | 232 | **75** |
| **Step 8, `^Class`: built on `claude/sleepy-cray-7wgmr2`, measured 2026-12-30** | **88** (87 on `main` that day) | **88** (87) | 81: the one recorded answer that turned | not measured again | **76** |
| **Step 5's first piece, a JSON record's class: built on `claude/optimistic-clarke-4jpkaz`, measured 2026-12-30** | not measured again | not measured again | not measured again | not measured again | **85** |
| **Step 5's second piece, its checked fetch: built on the same branch, measured 2026-12-30** | not measured again | not measured again | not measured again | not measured again | **87** |
| **`main` on 2027-01-01, with #777, #780, #801 and #789** | not measured again | not measured again | not measured again | not measured again | **91** |
| **With #802 and a fetch's serializer options (#811), measured 2027-01-01** | not measured again | not measured again | not measured again | not measured again | **95** |

What each later step adds, in the order they are done:

| Step | Legend-engine's own model to model tests (of 231) | And |
|---|---|---|
| 2d | | its JSON column tests: 33 of 156 before it, 58 with its first piece built and the tests' data read (2026-12-29, on `main`), **67 with its second** (rows of a relation function, 2026-12-30), **107 with its third and fourth** (an object's class, an item by its place, `typeName()`, a join through a list: #789, 2027-01-01), 85 if all of the step's own answer (`model-to-model/step-2d/PLAN.md`) |
| 8 | **1, measured 2026-12-30** (2 were planned): its own test of an `if` that makes an object on both sides | the features' questions about an object made in a line: 2, both right now |
| 3 | **31, measured 2026-12-30** (36 were planned); 5 more when the source's own rules are worked out | |
| 5 | **9 with its first piece and 2 with its second, measured 2026-12-30** (about 12 were planned for the whole step); 4 more answer as legend-engine's runner does and cannot be judged, their expected answer being no JSON | 40 of its JSON column tests wait for it (counted 2026-12-30: `match` 14, `typeName` 12, a subclass's property 14); none moved with the first piece (67 of 156) |
| 4 | about 9 | with step 8, 3 features from tables and 5 from JSON |
| 6 | about 17 | 2 nested JSON stress tests |

- **Features:** 54 features, basic to advanced, each asked from tables and from a JSON document, as columns and as nested JSON
  (188 questions). `model-to-model/features.py` writes the questions and the right answers, worked out from the rows
  apart from lite; core's worked answers `mapped-features` hold them, what lite refuses held there as refused.
- **From a JSON column:** the same questions over a table whose column holds the document (`model-to-model/step-2c/`). Of the 94, 8 are refused from tables
  and JSON too, and 6 do not fit a column: so the aim is 80.
- **Nested JSON stress tests:** the `NJ_` rows of `scripts/corpus/parity/stress-rows.tsv`. Of the ten that are left, eight sort a list
  first (step 7) and two give a runtime two JSON connections (step 6).
- **Legend-engine's own tests:** family `model-to-model` of `bazel build //spec:model_to_model_verdicts`. Each one that fails, with its
  step and its cause: `model-to-model/legend-engine-tests.tsv`. 56 of the 231 are out of this plan, so the aim is 175.
- **Beside model to model,** of legend-engine's own tests on DuckDB (`scripts/corpus/parity/pure-rows.tsv`, after the merge of 2026-12-29):
  274 of its 540 mapping-feature tests are right (268 on `main`), and 33 of its 156 JSON column tests. Of its 103 graph fetch tests, 101
  are of its own functions over a fetch tree, out of the program's scope; one is right, and one waits for step 4.
- The numbers for the steps after 2c come from prototypes or from a count of causes. Each is fixed here before its step starts.

## What is left

### Step 2b. Nested JSON: land #727

**Gives:** an object or a list inside a JSON document or file is rows of its own, so every query that works from tables works from JSON.

**To tell the user when it merges:**

- The numbers above. On the whole stress corpus 6,947 of 7,049 are right, 6,757 before; none is worse.
- Seven more of legend-engine's mapping and fetch tests outside model to model pass.
- Tests that change from a refusal to an answer: `JsonM2MIntegrationTest` (a list of objects in JSON is counted), `LegendLiteGapTest` (an object handed on is fetched),
  `RefusalFeatureTest` (whether the row's own object is there), and refusals held in `mapped-features` and `mapped-unlined`.
- One register row went with its difference: `m2m-passthrough-refused-at-build`.
- One family of queries grew (`XStore::milestoning`), so that a fetched list keeps its order: approved for DuckDB (2026-12-25) and H2 (2026-12-27, "Yes on h2 size limit").
- Refused now, and mostly wrong on `main`: a list read after a cut of a merged class over JSON. Refused again: a written line that reads a property its
  source's set leaves out, where that is required.
- H2 has no lists inside JSON. SQLite refuses one value under eight or more single objects inside a list's elements.

### Step 2c. A JSON column of a table

**Gives:** `$src.doc.orders`, where `doc` is a table's column that holds a document (`doc: Binding s::Json : [t::DB]D.DOC`), as from a document.

**Done when:** 80 of the 94 column questions and all 21 of `col.q` are right, nothing `main` answers right is lost, and no SQL size rises. The design, the questions and
their judges: `model-to-model/step-2c/PLAN.md`.

**Built on 2026-12-29** on `claude/sleepy-cray-7wgmr2` (about 220 lines in six files of the resolver), with those numbers; what was built, the two
things beyond the design and the tests are at the end of its page. It is not reviewed, and it lands after #727, which it is built on. **For
the user:** a mapping's line that asks whether the column's document, or an object in it, is there (`$src.body->isEmpty()`) was refused and
now answers; the test that held the refusal holds the answers.

### Step 2d. A JSON column in a table's own mapping

**Gives:** a class one of whose properties is a document that a table's column holds (`firm: Binding s::Json : [t::DB]P.FIRM_DOC`),
queried as it is, with no mapping in Pure over it: as columns, in a filter, in a fetch. Moved up from "After the plan" on 2026-12-29.

**The measure:** legend-engine's own JSON column tests (its `semiStructured` families). 33 of its 156 are right today, as on `main`; the trial reached 41. What the others lack, counted
from the recorded rows on 2026-12-29: a read of several steps into a document (35), one row for each item of a list
(`explodeSemiStructured`, 17), an object's class read from the document (`@type`, `typeName`: about 39, which are step 5's), and the
table with no single key, the column reached through a join and `extractFromSemiStructured` that the trial left unsolved
(`FOLLOW-UPS.md`, section 4).

**Before its code:** the finish line, written here from a fresh run; and one paragraph added to step 2c's design, on whether its
way of reading a column (the column's value is a record, the row's key its place) serves a table's own mapping as it is. The trial
says yes: 32 to 41 of the 156 with no second mechanism.

**Both are written, 2026-12-29** (`model-to-model/step-2d/PLAN.md`, with the trial's patches beside it). On step 2c's code a fresh run gives 33
of 156. Asking step 2c's reader of the query's own reads too, four edits in `SourceQueries`, gives **47, with none lost** and no other
family moved: so yes, with no second mechanism. Seventeen more stop at **the test data** (a quoted cell whose quotes are written `\"`, which
legend-engine's loader reads, `CSVFormat.RFC4180.withEscape('\\')`, and lite's reader refused by a ruling: the user's to rule): with it read, **61**. Of the 95 others, 30 are this step's own (a filter, a count or one item of a
document's list; a fetch and "is it there" straight over the table's class are not among legend-engine's tests and are this step's too),
17 want `explodeSemiStructured`, 36 are step 5's, 2 wait for a ruling (below) and 10 are one of a kind. Its design, of the five things
the trial leaves open, is next.

**Its first piece is built, 2026-12-29** (the same page, "What is built"): what the table's own mapping leaves out of the document (a
list, what lies behind a list, an enumeration, whether an object is there) takes step 2c's reader; what it reads stays as the program
wrote it, to the byte. Legend-engine's JSON column tests go 33 to **44, none lost**; six of its emitted tests go from refused to the same
answer; the stress services `SD_Flatten` and `SD_FlattenLegs` pass. Left, in order: one item of a list by its place, a fetch straight over
the table's class, a value behind two joins. Three tests of `BindingMappingIntegrationTest` and one worked answer move from a refusal
to an answer; one of legend-engine's emitted tests shows the difference below.

**Its second piece is built, 2026-12-30** (the same page, "The second piece"): a JSON column of rows that a relation function makes
is read as a table's is. Legend-engine writes half of its JSON column tests twice, once over a table and once over a relation
function that selects the same columns; the second family answered 12 of its 46 and answers 20, test for test what the first does.
Rows with no key of their own (legend-engine's functions select none) find their document by the document itself. **58 to 67 of
156, none lost.** Left of the step, 18 tests: one item of a list by its place (9), a filter, a fold or a map over a list (6), a
value behind two joins (3).

**Found on the way, 2026-12-29, and fixed on the branch of step 2c:** a line that reads a value of the first of a list of its source's
objects (`$src.orders->filter(o|…)->first().item`, the idiom of one of legend-engine's own tests) answered with every item that matched,
and a fetch gave the source's object twice: over tables on `main`, over a JSON document since #727. It answers the first now, and what
the reader cannot read of the first is refused (`worked-answers/first-of-a-list.txt`). Three reviews of #727 did not ask it; legend-engine's
JSON column tests did, once their data loaded.

**Ruled by the user, 2026-12-29** (the table under "What the user decides"): the tests' data is read (58 of the 156, none
lost); a filtered list with no match keeps its row (register `json-column-list-row-with-no-match`); the answers of steps 2c and 2d
and of the fix that moved from a refusal to an answer are accepted. The 15 `SJ_` stress services do not stop there, as this page said: their data (`semi::SurfaceData`, written by
`scripts/corpus/build.py`) puts a document in a quoted cell with its quotes bare (`"{"ref":"TKT-1001",…}"`), which
legend-engine's reader of a line reads by taking each quote as a switch (register S191, the amendment of 2026-11-11) and
lite's reader refuses by name. `FOLLOW-UPS.md`.

### Step 3. A checked fetch says where each object came from

**Built, 2026-12-30:** `graphFetchChecked` returns, beside each object and its broken rules, the object it was made from; from JSON also the
record itself.

    before: {"defects":[],"value":{"k":1}}
    now:    {"defects":[],"source":{"defects":[],"source":{"number":1,"record":"{\"id\":1,…}"},"value":{"id":1}},"value":{"k":1}}

**Measured:** 75 of legend-engine's 231 (44 before, none lost). The line was 80. Of the 39 tests that lacked only this record 31
pass; six wait for the source's own rules, and the other two fail for a cause of their own, named below and in
`model-to-model/legend-engine-tests.tsv`.

**The source's own rules are not read or worked out yet** (the user, 2026-12-30: "Yes" to landing the step "accepting that
a source object's own broken rules stay unreported, as today, until the rule fixes land"; register:
`checked-source-rules-not-worked-out`). Its `defects` are empty where legend-engine lists its class's broken rules, and it
holds nothing that only those rules read, where legend-engine writes that too. So a checked fetch reads of the source what
the fetch without the check reads, and answers wherever that one does. Worked out, the rules made fetches that answer on
`main` raise, by two faults of `main`'s own, each a piece of "The order": `&&` and `||` read as a value work out both sides,
and a rule that raises fails the whole fetch. Read and not worked out, they made a fetch fail where a rule reads what the
source's mapping leaves out, or cannot be read. Left unread by a switch on a source built as a checked object, they were
still read in three places the switch did not reach (`model-to-model/step-3/PLAN.md`, "The source's rules"). So a source
is no checked object: it is written as a fetch that is not checked writes an object, with empty `defects` around it, and
a rule of its class changes nothing in the SQL (`SourceIsNotCheckedTest`).

- **The rule,** read in legend-engine's code and asked of it (26 basic checked fetches, `model-to-model/step-3/`; Pure has no
  body for `graphFetchChecked`, so legend-engine's is the only answer there is): a source holds what the tree's lines and
  rules read of it and what its set's `~filter` reads, by their names, then what its own class's rules read; its defects are
  its own class's rules'; a class made of one that another mapping makes has that layer's object as its source, and so on
  down; the record (`number`, `record`) is written only from JSON. A query's own filter adds what it reads to a record's
  source and not to a table row's, as legend-engine has both.
- **How it is written:** a node of a fetch's tree says where it is written (`TypedGraphTree.Place`: in the value, its defects
  only, or as the object's source). A source is one more node, an own object over the same source, and each mapping layer
  carries it down as it does any other; a property that a table's JSON column holds is written as the graph of the document's
  object.
- **Tables too, and a JSON column.** 19 recorded answers of lite's own tests gain their `source` and change in nothing else:
  15 over tables (the user, 2026-12-27: "Agreed on step 3"), two from JSON, and the two of a JSON column recorded since. Core's
  worked answers `mapped-checked` hold the 26 questions.
- **Left of the step** (`FOLLOW-UPS.md`, "A checked fetch"): the source's own rules (6 tests, one of them a rule that reads
  through a list of the record, one a rule that makes an object, which is step 8's too); an object of the source with nothing
  read of it, which legend-engine writes empty (2); a rule that reads a required property the mapping leaves out, reported
  as a defect and not refused (4); the checked fetches of the object itself. The two tests whose source's rule calls
  `isDistinct` and `isEqual` by a tree pass while that rule is not read; when the source's rules are switched on they
  need those two functions, step 6's, or the rule's error reported as a defect.
- **Not solved, and left out:** a record that cannot be read (2 tests), a rule on a child through an association (2), rules switched off by an
  option (2).

### Step 4. The other ways to fill an object

| Part | Legend-engine's tests | Can it be built? |
|---|---|---|
| Two sources merged into one object (`merge`) | 4 | **Yes.** Prototype `9f1747ad56`: 4 of 4 |
| One list filled by several lines (`kids[a]: $src.x, kids[b]: $src.y`), or by a line to a merged class whose sets cannot be read as one | 4 | **Yes** from JSON and tables: prototypes `9f1747ad56`, `c11084532e`. See the note |
| One object for each item of a list (`name*: $src.emps.name`), from JSON | 11 | **Yes.** Prototype `8a0fbea238`. Eight more of its tests differ by the ruling on `first` and `take` |
| A merged class with one set in tables and the other in Pure, when a property leads to it | | **Design first.** The old code still answers it, and goes only with it |
| An object made in a line, `^Firm(name = 'x')`, when it is fetched | 2 | **Step 8,** which comes before the rest of this step |

- **A note for the design page (my view, not tried):** the second and the fourth part are one thing, a property whose objects come from
  several lists. At a query's root lite has that already (`ListsTogether`: each set answers, the rows are put together). One page should
  settle it for a property: a column has one row a value over all the lists and one empty row where all are empty; a count adds up; "one
  of them" is an `or`; the order is line by line; the lists are joined before they become JSON, or the SQL is written several times over.
- **What is right,** as already ruled or asked: two objects of one source that match give an error; a source the query does not read is not
  checked for a match (ruled 2026-12-25). `first`, `take` and a filter apply to exploded objects (ruled). Two lists exploded in one line go side by side. Several lines are
  put together in the order they are written, a line to a set that the class's root leaves out as well: Pure's; legend-engine drops it with no error.
- **Tests that are written already:** `ModelToModelMergeTest` (19), `ModelToModelSeveralLinesTest` (14), `ModelToModelExplosionTest` (9) on the
  branch `claude/parity-corpus-growth`, each with where its answer comes from.
- **Left out unless the design finds them cheap:** two lists side by side, a list written out in the line, `name*:` over tables.

### Step 5. Subtypes

**Gives:** `$src.vehicle->instanceOf(Car)`, `match` and casts in a mapping over JSON: an object is of the class its `@type` names.

**The first piece is built** (2026-12-30, the pull request of `claude/optimistic-clarke-4jpkaz`, stacked on #777): the
set's own source, and an object or a list of a subclass handed to the subclass's set.

- **How.** `main` already answers `instanceOf`, a cast and `match` of a row over an inheritance of tables: each subclass
  has a table of its own, and a row is of the subclass where that table holds it. A JSON record now supplies the same:
  the subclass's values are read of the record, and "it is of the subclass" is a read of `"@type"`
  (`JsonSourceFrame.as`, registered where the tables' are: `CorrelatedSubselects.registerSubTypeSubs`). Nothing else
  is new, and the database does all of it.
- **The rule is legend-engine's reader's,** asked of legend-engine itself (`model-to-model/step-5/`: the questions and
  its answers): a record is of the class its `"@type"` says, by path or by name alone, and of every class above it; one
  that says none, its own class or a class not under its own is of the class its connection or its property gives; a
  name alone that two classes under the record's class share is refused in its words.
- **Two differences,** each a register row: a `"@type"` of `null` is read as none, where legend-engine fails inside
  (`json-record-type-null`, signed with the design); and the shared name is refused only where the query asks the
  object's class, where legend-engine refuses it on any read (`json-record-class-read-where-asked`: **waits for the
  user's word**). The design listed a `"@type"` that names nothing usable as a difference to decide; legend-engine's
  own answer is taken for it in every edition, so there is none, and no read of the edition.
- **Measured.** Legend-engine's model to model tests: 76 to 85 of 231, none lost. 33 questions recorded
  (`worked-answers/mapped-subtypes`), 28 answered on DuckDB, each asked of legend-engine where it runs it.

**The second piece is built** (2026-12-30, on the same pull request): a checked fetch of a record that is asked its
class, which the first piece refused by name.

- **What a source shows,** asked of legend-engine itself (`model-to-model/step-5/answers-checked.txt`): what the
  record's own class holds, of every record, though the mapping read it through a cast; what a class under it adds, of
  a record of the class the mapping read it as. `$src->cast(@Lane).street` shows the street of a Lane, and not of a
  plain Street.
- **A record read as a class and as one under it** (a `Lane` is a `Street`; `match([l: Lane[1]|$l.lane, s:
  Street[1]|$s.street, …])`): lite's source shows every value read of the record, `lane` and `street`. Legend-engine's
  shows what was read as one of the two classes, the first by the classes' names that the record is of: it sorts the
  source's subclass nodes by name and writes the first that fits (`graphExtension.pure`, `sortTree`; `serialize.pure`,
  `treeSerialiseMethods`). So it leaves out a value the mapping used, and renaming a class changes it. Found by the
  second review; the rule above had been taken from sampled answers, none of them with two such classes. Register row
  `checked-source-of-nested-classes`: **waits for the user's word**, the recommendation is to keep lite's answer.
- **How.** What a mapping's lines read of the source is now recorded with the class each property was read as
  (`ConstraintReads`), and of a JSON record what a `match`'s arms read is read too. A record's source tree gets a
  node for each class under the record's own that added something (`SourceTrees.asked`): a node of the source, and no
  view of the class that a query's tree asks. The fetch writes one CASE over "the record is of this class", lowest
  class first, the node's values and its test the first piece's (`GraphEmission.readAs`, `JsonSourceFrame.as`). The
  choice of record or table is made once for each object, where the source's tree is built
  (`SourceTrees.withSource`): a table's row is read as `main` reads it, without a `match`'s arms, and its tree has no
  node of a class; a document in a column of the row is a record.
- **Measured.** Legend-engine's model to model tests: 85 to 87 of 231, none lost. Of the ten tests it aimed at: 2 pass;
  4 (`sourceRoot::*_Checked`) answer as legend-engine's own runner does, and their expected answer is not JSON, a comma
  or a quote missing in legend-engine's test, so nothing judges them; 2 are the name alone below; 1 reads an object a
  subclass holds; 1 is a `match` that gives a list. 54 questions recorded, 51 answered on DuckDB.
- **It replaces the first piece's refusal,** which the first piece's review found too narrow: it looked for the
  question in the fetched lines alone, so a query's filter, a rule of the class, or the set of a nested object that
  asked the class got a source without the subclass's values. Nothing is refused for it now: whatever reads a
  subclass's value puts it in the source (`FilterChecked`, `RuleChecked`, `NestedChecked`, `InAColumnChecked`).
- **A set of a subclass reads what the subclass adds by a plain line too** (`a: $src.aName`, in a set handed the
  objects of a list kept by their class). Such a line was read off the rows of the class above, which do not name it,
  and failed as "not mapped"; inside an expression it answered. It is read as the expression is
  (`SourceQueries.rowsName`).
- **Over tables nothing of a subclass is shown:** a checked fetch there answers wherever `main` does, its source
  showing what the declared class holds, whatever the tables (a union's row, an inheritance's, one table).
  Legend-engine was not asked what a source shows there, so nothing is built before it is: two reviews found a table
  shape each that a source read as a subclass got wrong or refused (a property a join gives, a class and one under it
  mapping a property to two columns), and a fifth found what was built around the nodes that were dropped late (an
  empty object, a value only a `match` arm reads, a refusal for an unmapped object that only such an arm reads).

**What is left of the step,** by legend-engine's tests (15, and 4 that nothing judges):

| | Tests | |
|---|---|---|
| A list led to the sets of several subtypes; the most specific winning | 3 | step 4's several sets for one property, with a subtype's tree |
| `typeName()` | 3 | a read of `"@type"`; the platform does not carry the function yet |
| A name alone that two classes of legend-engine's whole test model share | 3 | its harness hands legend-engine only what the mapping needs, so there the name is one class's; lite's corpus loads the whole model, where it is two (`FOLLOW-UPS.md`) |
| A property of a subtype: an object the subclass holds | 2 | |
| A union read from a subtype of its source | 2 | |
| A `match` that gives a list | 2 | |
| Their expected answer is not JSON | 4, out | lite answers them as legend-engine's runner does (`step-5/answers-checked.txt`: `one`, `two`, `flags`, `match`) |

Also left: the class asked of an object held in a property or handed to a function, a `match` over a list, and the
same over a JSON column (about 40 of legend-engine's JSON column tests).

### Step 6. The small gaps

30 of legend-engine's tests, and two stress tests. A first batch is built (2027-01-01), functions in a mapping's line:
two of the tests pass (an enumeration's values), and `$src.name->defaultIfEmpty('Unknown')->toOne()` answers (a
database's own error on `main`). `defaultIfEmpty` of a list was built and taken out after two reviews: it waits for the
lists' piece (`FOLLOW-UPS.md`, section 2). Its questions are recorded in `use-cases/functions-in-a-line`, the wrong ones
marked.

| Tests | What lacks | State |
|---|---|---|
| 8 | dated classes over JSON: every version of an object, a dated class from one that keeps no dates | not started |
| 7 | the option `removePropertiesWithNullValues` of a fetch | **built (2027-01-01, #811): 4 pass.** The options are read (keys of no value, empty lists, a DateTime's format). The other 3 stop at a DateTime that the reader of a JSON source does not take (`FOLLOW-UPS.md`, "What is left of a fetch's serializer options") |
| 5 | an enumeration's value read by name in a line | 2 pass (`E->enumValues()`). 3 are left: `extractEnumValue(E, $src.s)`, the name a row's value (`FOLLOW-UPS.md`, section 2) |
| 2 | `isNoShorterThan` | not started: a function the platform does not declare |
| 2 | primitive types with a rule of their own | not started |
| 2 | a DateTime in a fetch, written with nine digits after the second where legend-engine has three | not started |
| 1 | a date from microseconds | not started |
| 1 | a payload that is one object, not a list | not started |
| 1 | `at()` and `first()` of a list of objects in a line | passes with the JSON column pieces (#789), which read the object at a place |
| 1 | `defaultIfEmpty` | not yet. The test reads it of what a filter keeps (`$src.employees->filter(...).lastName->defaultIfEmpty('Unknown')->at(0)`), which the planner asks of each joined row (`FOLLOW-UPS.md`, section 2) |
| 2 stress | two JSON connections in one runtime, which the test runner refuses | not started |

### Step 7. The edge cases, and mapped objects as rows

`FOLLOW-UPS.md`, sections 1 and 2, in this order: the ten faults after a step; `!=` over a list its filter empties (built, in
`3da18ef86d`) and the other ways to ask of such a list; a sorted `first` as a column; the rest. Last,
`Firm.all().people->…` through a mapping is let through: it is right already, and refused because of those ten faults. The user, 2026-12-27:
"keep moving edge cases to edge case list so that we have the big buckets done instead of getting stuck on edge cases".

### Step 8. What only Pure's mappings do, `^Class` first

The user's second goal, and third in the order: what a project's mappings do in Pure that legend-engine cannot run is what keeps the
project on Pure.

**Gives, first:** a line that makes an object, `firm: ^Firm(name = $src.firmName)`, answered when the object is fetched as it is when
it is read as columns.

- **Built, 2026-12-30** (`claude/sleepy-cray-7wgmr2`; the design, signed by the user that day:
  `docs/designs/2026-12-30-an-object-made-in-a-line.md`). A made object is handed to the set that maps from its class,
  and that set reads what the object was given; nothing is built, the database works out its values. One function reads
  a line as "for each of some objects, an object made of it" (`SourceQueries.madeIn`), and one branch of the fetch's
  tree builder writes it (`SourceTrees.made`).
- **Measured:** 188 recorded questions (`worked-answers/mapped-made`: 48 ways, from JSON and from tables, fetched and
  as columns): `main` refused or failed 146, and 37 are refused now, each by name but the 4 whose mapping does not
  compile, as in Pure. 14 answers that `main` got wrong with no object made (a value for an object that is not there)
  are Pure's now; 2 it gave once a row, wrongly, are refused. Four recorded refusals elsewhere turned into right
  answers. Legend-engine's own tests: 75 to 76, none lost.
- **Left of it, each tried before it is built:** fetched, an object made only for some rows of a table (from JSON it
  answers); a list of made objects written out; one for each of a list of values that are no objects. (One for each
  of a list whose values also read the list's owner is built, 2027-01-01: the design's last section.) A checked fetch
  of a made object waits for the rules (row 7 of the order).
- **The right answer was known,** and legend-engine does not have it. 19 ways to make an object in a line were asked of
  legend-pure, legend-engine and lite (`model-to-model/step-8/ANSWERS.md`, 2026-12-29, with 23 other shapes): Pure answers 17 and
  refuses 2 when the mapping is compiled; legend-engine has 10 right, gives a wrong value with no error for 4 (a value inside the
  object worked out with an operator keeps its first operand: `Ann` for `Ann Lee`), fails inside on 4 (a made object holding a
  source's object, a copy, a set whose line reads a made object, a class no set maps) and answers 1 that Pure refuses.
- **It should fit what is there:** a set written in Pure is held as a `^Target(…)` already (`ClassSources.PureSet.ctor`), so an object
  made in a line is the kind of thing a set's own object is. The design page says whether that holds for an object of a class with no
  set, an object inside an object, and a list of them (`$src.items->map(i | ^Item(…))`).
- **Beside `^Class`** legend-engine answers nearly all that Pure does: of 17 small programs in a line it fails on two (a function
  given a function, `match`). Lite refuses six that both answer: a function that calls itself, `fold`, `match`, the first of a
  sorted list, `at()`, and an enumeration's value by its name. They come after `^Class`, by how often mappings use them. The
  questions are `model-to-model/step-8/shapes.q`, for `ask.sh`.
- **What "Pure" answers here:** legend-pure runs a mapping by legend-engine's older executor, written in Pure
  (`core/store/m2m/inMemory.pure`). It never runs a merge or `name*:`, so for those there is no answer of Pure's.

### After the plan, each a project of its own

1. **A mapping written in the query:** `Row.all()->map(r | ^Person(name = $r.first + ' ' + $r.last))`, fetched or read on, with no mapping
   element. It follows from step 8. Later, by the user's word of 2026-12-29.
2. **Computed properties of an object that is not there:** `$p.boss.fullName` of somebody with no boss is nothing. Ruled ("Yes pure's answers",
   2026-12-25); needs a design page. `FOLLOW-UPS.md`, section 3.
3. **Typed objects in place of JSON text,** from model to model and graph fetch: possible, measured, a design page first. Section 5.
   Last, and on DuckDB first, by the user's word of 2026-12-29. What stands in its way, found that day: a query of a class with no
   `serialize` answers JSON text too; the plan's description of a nested value has no Pure type for a field, no way to tell a property
   that is absent from one that is null, and none of a fetch's options; five of the databases have real nested values; and the JSON
   stays where a program uses `serialize(…)` as a String and where the test runner compares answers.

The user, 2026-12-26: "Let's also not lose pure m2m and typed m2m/graph fetch as later follow-ups too".

## The old code goes with the steps

What the rewrite cannot say yet falls to the old composition: `SourceQueries.NotHere`, nine places. A step is not done while its places stand.

| Step | Its places | Then deleted |
|---|---|---|
| 3 | `extent`, first place that asks `fromPure`; `SourceTrees.serialize` (a checked fetch over tables) | |
| 4 | `read` and `unmapped` (several lines for one property); `given`, `extent`, `targetSet` (a merged class not read as one); `linked` (an association's set of another mapping) | `NotHere`, `ClassSources.composeModelToModel` and all that serves it: about 400 lines |
| 5 | | `CastNav`, `CastReRoot`: about 235 lines |
| 6, by the ruling of 2026-12-29 | `at`, `linked`: a dated class from one that keeps no dates | |

## What the user decides

**Open:**

1. *(Answered 2026-12-30: step 8's design page for `^Class` is signed, "Okay your recommendations for both", with a made
   object of a class that no set maps handed on as it was made; and legend-engine's wrong values are fixed, "Yes we should
   fix wrong answers like #2". The page: `docs/designs/2026-12-30-an-object-made-in-a-line.md`.)*
2. Step 4's design page. 3. Step 5: the register row `json-record-class-read-where-asked` (a name alone that two
   classes share is refused only where the query asks the object's class; the recommendation is to keep it), and the
   row `checked-source-of-nested-classes` (a checked source shows every value read of a record that is read as a class
   and as one under it; the recommendation is to keep it). Its other question is closed: a `"@type"` that names nothing usable is read as legend-engine reads it, in every edition.
4. Step 7: the one old answer that changes with `!=` (`ResolveTemporalContextTest.liftedFilterUnderNotEqualExcludesUnmatchedParents`).
5. *(Answered 2027-01-02, the last row of the table below: a sum and a joined text of nothing.)*

**Decided, and to be kept to:**

| When | What | Their words |
|---|---|---|
| Dec 24 | Legend-engine's bugs are not copied; otherwise each edition's answers | "we should fix bugs in engine but otherwise stick to each editions answers unless it's a bug that doesn't make sense" |
| Dec 25 | The design and its build order | "Yes to both model to model and dates in json" |
| Dec 25 | Eight answers of lite's stand, among them: `take` and `first` cut the objects made; two matches in a merge are an error; two objects with one id from two tables stay two | "Yes keep lite's answer in all eight cases" |
| Dec 25 | A question about a list is asked of the whole list; a function of nobody is nothing | "Yes pure's answers" |
| Dec 25 | An old test that expects a refusal may change to the right answer, and is named at the merge; none is deleted | "Change the tests" |
| Dec 26 | A doubtful answer is asked of Pure as well | "try same thing in pure - pure sometimes has better m2m support or more correct" |
| Dec 27 | The basics before the edge cases | "keep working on the big buckets and keep moving edge cases to edge case list" |
| Dec 27 | Step 3's 15 answers over tables that gain a source | "Agreed on step 3" |
| Dec 29 | The program's goals and the order of its steps | the top of this page, and "The order" |
| Dec 29 | A dated class filled from one that keeps no dates: the object is there at every date, over tables too. Built with step 6; legend-engine's test `nonMilestonedSourceToMilestonedTargetProperty::testWithHardcodedDate`, which lite passes today, then fails, with a register row | "Pure answer is good for date one but remind me what it does and what engine does" |
| Dec 29 | A line of a mapping in Pure that asks whether a column's document is there answers (step 2c) | "yes answering correctly is always good?" |
| Dec 29 | A test's CSV: `\"` in a quoted cell is read as legend-engine's loader reads it (register S191, amended) | "okay" |
| Dec 29 | A filtered list of a JSON column keeps the row with no match, where legend-engine's SQL drops it (register `json-column-list-row-with-no-match`) | "keep" |
| Dec 29 | The answers of step 2d and of the first-of-a-list fix that moved from a refusal to an answer | "moving to correctly answered always good" |
| Dec 30 | What lite writes as CSV doubles a backslash in a quoted cell (register S191); two shapes of the first of a list are refused by name | "sure backslash rule and first fine" |
| Dec 30 | The big pieces on `main` before any edge case, and no edge-case questions meanwhile | "can you please focus like I asked on the big ticket items so we can get the basics working?" |
| Jan 1 | The subtypes piece lands, and its two register rows keep lite's answer: a JSON record's `"@type"` is read only where its class is asked (`json-record-class-read-where-asked`), and a checked fetch's source shows every value read of a record (`checked-source-of-nested-classes`) | "Yes merge 780 and 801" |
| Jan 1 | A pull request of this program that is green, reviewed and holds no decision is merged without asking | "Yes merge if green, reviewed, and no decisions going forward" |
| Jan 1 | The JSON column pieces (#789) land after a third failed look, with five new answers recorded as wrong (the class's name through a `map` of an object that `toOne()` holds and that is not there) and their guard kept as temporary; `toOne()`'s own raise is the next piece, looked at closely (`FOLLOW-UPS.md`) | "Let's land this and add for the next session to look closely and carefully" |
| Jan 1 | The objects made of a list read the list's owner (#802): the section "Built, 2027-01-01" added to the signed design page; five answers of `main` that silently multiplied the owner's rows become refusals by name; ten new answers are recorded as wrong in a list's order on DuckDB | "Okay I'll take all your recommendations" |
| Jan 1 | What is left is built in the order users need it, written down and kept to ("The order", its second table) | "We need to write this down so we don't stray, then do it" |
| Jan 1 | A fetch's serializer options: a single object that is not there is written `null` when only empty lists are left out, legend-engine's own answer (`ListOfOneValueTest.withoutEmptySetsAnEmptyListIsLeftOut`, its expectation corrected) | accepted 2027-01-01, as "Start here" recorded that day; landed on "Yes go ahead with 802 and serializer" |
| Jan 1 | The big pieces of model to model before `toOne()` is looked at again | "let's do the other big chunky pieces of work before we revist toOne", "Would like to get the big pieces of m2m done then revist" |
| Jan 1 | A join through a list that a JSON column holds: the design (`docs/designs/2026-12-31-a-join-through-a-list.md`); `typeName()` of an object a JSON column holds names the class it is read as, in every edition (register `json-column-type-name`); the two answers of `main` where an arm of `match` that needs two values took one move to Pure's | "Okay I'll take all your recommendations" |
| Jan 2 | A sum and a joined text of nothing are `0` and `''` over tables too, as Pure has them (`docs/designs/2026-12-31-a-list-of-nothing.md`), with its three choices as recommended: the four functions legend-engine's SQL gets wrong answer Pure's in its edition too; a group's total and `average` are left as they are. And the 124 answers of `main` that its first part moves (pull request #815) | "Yes to all three, merge 815 and start piece 2" |
| Jan 2 | Each piece of the order has a branch of its own with a draft pull request on it, so that a piece waiting on a review or on the user does not hold the next | "Yes to all three, merge 815 and start piece 2" (asked: "May I push one new branch per piece and open draft pull requests on them, starting with piece 2?") |
| Jan 2 | A list's items as the rows of a query: the design (`docs/designs/2027-01-01-a-lists-items-as-the-rows-of-a-query.md`), with its two choices as recommended: lists written in the line are paired by place; lists of data of two different lists are refused by name | "Yes to all three, merge 815 and start piece 2" (asked: "Do you sign off piece 2's design page with its two recommended choices, so I start building it?") |

**Asked and not ruled:** #727's list of one, cut or keep (2026-12-29). It landed kept ("A list of one, and a document that
does not fit").

**A note on the date's.** It was given while this page said "Pure gives the object". Asked again that day, legend-pure gives the objects
only at the root and for every version; a property read at a date fails inside it, because the objects it makes carry no date. So the
answer rests on the rule (what keeps no dates is the same at every date), on legend-engine's own answers from JSON and at the root, and
on that test's own comment and its neighbour marked to be fixed. The user was told so the same day.

A test's expected answer that moves otherwise, a SQL size pin that rises and a new difference from legend-engine still go to the user first (`AGENTS.md`).

## What Pure says

Asked where legend-engine's answer looked doubtful (`bazel run //tools/reference:pure_ask -- FILE.pure`, about 15 seconds; legend-pure
5.99.0, which runs a mapping by `core/store/m2m/inMemory.pure`).

| Asked | Pure | Legend-engine | So |
|---|---|---|---|
| A sum, or a joined text, of nothing | `0`, `''` | the same over JSON; null in its SQL (F82) | over JSON `0` and `''`; over tables null, as signed, until the user says otherwise |
| A column of an object none of whose lists has a value | one empty row | cannot make a table from JSON | one empty row |
| `extends` between two Pure sets | refused by name | accepted, and nothing taken from the set extended | lite refuses |
| Two lines for one plain value | the last line's | refused | lite refuses |
| Several lines of objects | put together, line by line | the same, but a line to a set the class's root leaves out is dropped with no error | Pure's: step 4 |
| One object for each item of a list | one each; two lists go side by side | one each | step 4 |
| `first`, `take` or a filter over objects made so | applied to them | passed over | applied, as ruled |
| An object made in a line | the object, where its class is mapped | right in its plainest forms; a wrong value, with no error, where a value inside it is worked out with an operator; fails inside on four forms (`model-to-model/step-8/ANSWERS.md`) | Pure's: step 8 |
| A merge | fails for more than one object | one object, of the first of each | one for each record, as signed |
| `match`, `instanceOf`, a cast on a list of subtypes | answers each | in part | Pure's are step 5's expected answers |
| `!=` over a list its filter empties | the object is kept | the same | step 7: lite drops it |
| `Firm.all().people->…` as rows | the people | | step 7 |
| A dated class from one that keeps no dates (asked 2026-12-29) | at the root at a date, and every version: the objects. A property at a date: fails inside | from JSON the objects, at the owner's date or another (every version fails inside). From tables nothing, in every form, though the objects at the root at a date | the objects: ruled 2026-12-29, step 6 |

## Out of the plan

56 of legend-engine's 231 tests: XML (12), units of measure (6), objects held in memory or a list with no stated order (13), and 25 written in
a form lite's runner cannot read (13 of them of an object handed on with no mapping of its class, which the feature check asks instead).

Not planned until somebody asks (the user, 2026-12-29): `internalize` and `externalize`, which lite declares and refuses when a query
is planned; and a mapping's old-style tests (`MappingTests [...]`), which lite reads and never runs. A mapping's `testSuites` do run.

## How it is run

- Only model to model, one step at a time, from the latest `main`; each pull request merges before the next starts.
- A step's finish line is written here before its code, and only the user changes it. When it is met: one review, one round of fixes, merge.
- What turns up on the way goes to `FOLLOW-UPS.md`, unless it breaks what `main` answers right.
- After each step the numbers above are measured again and reported.
- A step that misses its finish line twice stops, and the user is told.
- What is saved in `model-to-model/` is deleted by the pull request that uses it.

## What landed

| | What | Pull request |
|---|---|---|
| Before the plan | questions about other objects as queries of their own; table queries; graph fetches and nested JSON as the answer | #629, #665, #682 |
| Step 1 | merged classes, links between mapped classes | #696 |
| Step 2a | a property with no line takes the source's own of the same name | #716 |
| Step 2b | nested JSON: the objects and lists of a document, read under a class mapped in Pure | #727 |
| Step 2c, and step 2d's first piece | a JSON column of a table: under a class mapped in Pure, and read by a query over the table's class | #760 |
| Step 2d's second piece | a JSON column of rows that a relation function makes, and of a table with no key | #765 |
| Step 3 | a checked fetch says where each object came from; the source's own rules are not worked out yet | #766 |
| `&&` and `||` | read as a value, each side is worked out only where Pure reads it | #769 |
| The use-case suite | the queries a user would write and every query a review has asked, with lite's answer to each, run on every pull request | #796 |
| Step 8's first part | `^Class`: an object made in a line of a mapping written in Pure | #777 |
| Step 5's first two pieces | a JSON record says its class; a checked fetch of such a record | #780 |
| Step 6's first batch | functions in a mapping's line | #801 |
| Step 2d's third and fourth pieces | the class of an object a JSON column holds, one item of a held list by its place, `typeName()`, a join through a list | #789 |
| Step 8's second part | `^Class`: the objects made of a list read the list's owner | #802 |
| Step 6's second batch | a fetch's serializer options: keys of no value and empty lists left out, a DateTime's format | #811 |
| The order's first piece, its first part | a total and a joined text of a list of nothing are `0` and `''` over tables too | #815 |
