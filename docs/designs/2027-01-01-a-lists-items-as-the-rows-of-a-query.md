# A list's items as the rows of a query (2027-01-01)

**Signed off:** the user, 2027-01-02: "Yes to all three, merge 815 and start piece 2" (asked: "Do you sign off piece
2's design page with its two recommended choices, so I start building it?"; the choices are under "For the user",
the recommendation taken in each).

Row 2 of the order of what is left of model to model
(`MODEL-TO-MODEL-PLAN.md`, "What is left, in the order users need it"). It takes the place of
`docs/designs/2026-12-31-one-object-for-each-item-of-a-list.md`, parked with #791. Parts 1 and 2 below are trialled on
`main`, and so is part 3 for one level of `map`. Part 3 for two levels is measured and its home found by reading, and
is **not trialled**: its trial is the first step of its own pull request, and the page is amended before the build
goes on if the trial contradicts it.

## The problem

A person has orders. A mapping wants one object for each order, holding the order's item and the person's name:
flattening a parent and its children into rows, the commonest reason to write a mapping. Two ways to write it, which
mean the same:

    // Pure's way: a line makes the objects
    *Person: Pure { ~src SPerson  k: $src.id,
                    lines: $src.orders->map(o | ^Line(owner = $src.first, item = $o.item)) }

    // legend-engine's way: a set with starred lines
    *Person: Pure { ~src SPerson  k: $src.id,  lines: $src }
    *Line:   Pure { ~src SPerson  owner: $src.first,  item*: $src.orders.item }

`main` answers the first where the objects are a property's, fetched or as columns (#802). It refuses every set with
a starred line ("M2M explosion 'item*' is a roadmap feature"): 223 recorded refusals in the use-case suite. And it
refuses what a user asks next, in either way of writing and in a query's own code too: the made objects themselves as
the rows of a query.

    Line.all()->filter(l | $l.item == 'pen')->project([l | $l.owner, l | $l.item], ['owner', 'item'])
    SPerson.all()->map(p | $p.orders->map(o | ^Line(owner = $p.first, item = $o.item)))->filter(...)->project(...)

Of legend-engine's own tests, 4 read a starred set as a property (part 2), and 3 model-to-model tests and the 18 "row
explosion" tests of its mapping features ask the set at the root (part 3): fetches with a filter, a sort, `take`,
`drop`, `slice` and `first`, of a set over a list of plain values (`description*: $src.description`).

## The rule

**A set with starred lines makes, of each source object its `~filter` keeps, one object for each item of the list its
starred lines read. A line with no star gives the owner's value, the same in every object of that owner. An object a
query or a mapping makes is read like an object of a mapped class: each property is the value it was given.**

| The starred lines | What the set makes | |
|---|---|---|
| each a path through one list of the source's (`item*: $src.orders.item`, `street*: $src.orders.address.street`) | one object an order; none for a person with no order | legend-engine's answer |
| a list of plain values (`description*: $src.description`) | one object a value | legend-engine's answer; its 18 row explosion tests |
| a list written in the line (`side*: [$src.buy, $src.sell]`, one trade as two legs), several such lines | as many objects as the lists have places, each line's value at its place; lists of two lengths are an error when the model is compiled | legend-engine pairs by place and raises when it runs |
| lists of data of two different lists (`a*: $src.xs.v, b*: $src.ys.v`) | **refused by name** | legend-engine pairs them by place and raises where their sizes differ. Tables have no order to pair by |
| a property that holds at most one, given such a set | refused by name | legend-engine raises where a source has two items |

## How: one function, read in two places

1. **The normalizer writes the set's function, as it writes every set's:**
   `extent->filter(~filter)->map(src | items->map(item | ^Line(owner = $src.first, item = $item.item)))`. After it
   nothing knows that a starred line was written. No new kind of node.
2. **A line that hands the set a source object** (`lines: $src`) takes what the set makes of that object: the
   normalizer writes the inner half of the function in the line, which is Pure's way of writing it, above, and `main`
   answers that shape. No change in the resolver.
3. **The set asked at a query's root** is its function in the set's place, read like any query:
   `SPerson.all()->map(src | $src.orders->map(item | ^Line(...)))->filter(...)->project(...)`. A user can write
   exactly this in a query today, and `main` refuses it, for one level of `map` as for two ("class-result mapper reads
   its parameter 2 times"). So the gap is the planner's, and the fix is for every query that makes objects, not for
   starred lines. It is made where sets mapped in Pure are read today (`resolver/SourceQueries`, which writes a query
   over a set as a query over the set's source), so that a property's value may still walk to another class:
   - **One level** (`map(p | ^Line(...))`): a read of a made object's property is the value it was given. A filter, a
     sort, a cut, `project`, `groupBy`, a count and a fetch are then the source's own. No new plan shape. Trialled:
     the made objects are read as a set with no name, by the code that reads a named one.
   - **Two levels** (`map` of a list inside `map` of its owner): the rows are pairs of an owner and an item. A filter
     goes into the list, where it may read the owner too. Everything after needs the pairs as rows, and they are
     written as `main` already writes the one-value case: **a relation over the owner whose columns read through the
     one list**, one column for each value the later steps read, a row only where the list has an item. A sort,
     `take`, `drop`, `slice`, `distinct`, `groupBy` and a count are the relation's, over all pairs; a fetch writes
     each object from its row. One statement, one join for tables, one unnesting for JSON.
   - **One new fact in the planner:** "a row only where the list has an item", for a relation of several columns.
     Today it has it for one column (an empty value is dropped) and for a step (`whereThere`). This is the part the
     trial must prove, and it is what piece 1's second part (the rows after a step) settles, so that lands first.

## The trial (on `main` of 2027-01-01, not for landing)

- **Part 1:** the normalizer change of the parked #791 applies to `main` as it is (about 190 lines in three files).
- **Part 2:** 25 lines in the normalizer, nothing else. The sheet's 16 starred questions (JSON and tables): the
  fetch, the checked fetch, `take`, and both column forms answer (10); a filter, an `exists` and a `size` of the list
  inside a query's own lambda are refused as they are for Pure's way of writing it (6). A set's `~filter` answers.
- **Part 3, one level, trialled** (about 20 lines in `resolver/SourceQueries`): the six forms `main` refuses all
  answer, and rightly: a read of one property, a sort and `project`, a fetch, a filter and a count, a `groupBy`, and a
  value computed of two properties.
- **Part 3, two levels, measured, not built.** In a query's own code on `main`:
  - an object made by `map` and read after it is refused in every form asked: 6 of 6 with one level, 5 of 5 with two;
  - a nested `map` whose **value** reads the owner and the item answers (6 of 6), with a filter in the list that
    reads the owner, a filter on the owner, and a sort, `take` and `size` after it. It is planned as a relation of
    one column over the owner, as one join (`FROM PE LEFT OUTER JOIN ORD … WHERE ORD.PID IS NOT NULL`);
  - a `project` over the owner whose columns read through one list, a filter in it or not, pairs them by one join,
    and a sort, `take` and `groupBy` after it answer (6 of 6). It keeps a row for an owner with no item, which a list
    of made objects must not: the one new fact above.
- **Found on the way, on `main` today, not this page's to fix:** a cut inside a mapper is taken of all the rows.
  `SPerson.all()->map(p | $p.orders->sortBy(o | $o.qty)->take(1))->map(o | $o.item)` is each person's smallest
  order (`ink`, `cup`), and `main` answers `ink` alone. For `FOLLOW-UPS.md`, with legend-engine's answer read first.

## What moves

- No answer of `main`'s moves: refusals become answers. The suite's 223 recorded refusals and the three files of
  worked answers that hold one are recorded again as each part is built, each judged where the sheet has an oracle.
- Legend-engine's tests: the 4 of part 2, then the 3 and the 18 of part 3, counted when each is built, not promised.
- Deleted: the refusal in the normalizer. With part 3 a mapper that makes an object no longer reaches the "reads
  its parameter N times" refusal. #791 is closed unmerged.

## The build

Two pull requests. **A:** parts 1 and 2 (the normalizer only). **B:** part 3, its trial first. B needs piece 1's
second part (the rows after a step) to have landed, since both decide what a step's rows are.

## As built: the first pull request (parts 1 and 2)

- **Built:** the set's function (part 1) and a line that hands the set a source object (part 2), both in the
  normalizer. A starred set whose starred lines each read a path through one list of the source's is fetched, checked
  and read as columns where a line gives its objects to a property, with a `~filter` or without, from tables and from
  JSON. Its objects may hold, by a line with no star, the objects of another set with starred lines. A source the
  set's `~filter` does not keep has no objects, as legend-engine answers (asked of it: the owner is there with an
  empty list). The line may hand the set its own source or another object of the source's (`lines: $src.boss`): the
  set's lines read what they are handed, and the object handed is checked against the set's `~src` as one handed to
  a set with no starred line is (a class that is not the source's is a model error).
- **Measured:** 25 answers of `worked-answers/starred-lines.txt` are legend-engine's own, from JSON and from tables;
  the model-to-model sheet's ten starred questions that answer are right by its oracle.
- **Refused by name,** each where a query needs it, the model compiling:
  - the set's objects as a query's rows (`Line.all()`): part 3, the second pull request;
  - a property that holds at most one, given such a set;
  - starred lines that read two different lists;
  - a starred line that reads no list (`letter*: $src.initial`, one value), or is no path of properties from `$src`;
  - such a set whose objects hold the objects of a set with no starred line (each line its product, each its own
    order): the objects are read through that set, which an object made for each item is not yet. Refused whether
    the query reads that property or not;
  - a starred line that gives each item to another set with starred lines (`notes*: $src.orders`, the set of the
    notes starred too);
  - a property whose line gives it the objects of a set its own object is written inside (`sub: $src.boss`, the
    set of `sub` the line's own, or two such sets that hold each other): the other properties answer;
  - as of a set with no starred line: a property two of its lines give, and one its class requires that it gives
    no line (one with a default value has the default, its own class's or one of a class above);
  - an end of an association that the set gives no line, whether the mapping maps the association or not, and one
    two associations give under one name: lite follows an association from a set's own objects, and these are
    written where a line gives them. (A set with no starred line follows a mapped one, and is refused an unmapped
    one.)
  - a property whose line gives it the objects of a starred set of a mapping this one includes: the set's objects
    are written where a line gives them in the set's own mapping alone, so a query through the mapping that
    includes it answers the other properties, as on `main` (`FOLLOW-UPS.md`).

  A property refused of such a set's objects is refused where a query reads it, and the objects' other properties
  answer (`resolver/SourceQueries`: an object made in place keeps a refusal in its property's place, as a set's
  function does).
- **Two rows of the rule's table wait for the resolver, which the trial had not asked:** a fetch of the objects made
  of a list of plain values (`tag*: $src.tags`; as columns they answer), and a list written in the line
  (`side*: [$src.buy, $src.sell]`). `main` refuses both written Pure's way too, in every spelling tried (a written
  list of `^Leg(...)`, a `map` over `[0, 1]`, `concatenate`): "reads the objects that the line makes of a list of
  values that are no objects" and "reads the object that the line builds". So they are no normalizer's work: each is
  built where the resolver learns that read, before or with part 3, and stays refused by name until then. The
  user's choice stands (lists written in the line are in).

## Not in this page

A filter, an `exists` or a `size` of a list of made objects inside a query's own lambda (the 6 above): the same gap
for Pure's way of writing it, on `FOLLOW-UPS.md`'s list of what is left of `^Class`. Lists of data paired by place
from JSON, where a place exists.

## For the user

**Chosen, 2027-01-02: the recommendation in each** (the user: "Yes to all three, merge 815 and start piece 2").

1. Sign-off of the rule and the way, with the trial of part 3's two levels still to come.
2. **Lists written in the line, paired by place:** in (recommended: it is what "one trade as two legs" needs, and the
   lengths are known when the model is compiled), or refused for now.
3. **Lists of data of two different lists:** refused by name (recommended), or paired by place from JSON only.
