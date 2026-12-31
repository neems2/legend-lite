# One object for each item of a list, with values of the list's owner (2026-12-31)

**Not signed off yet.** A draft for the user. Pieces A and B are built as a trial, not pushed (see "The trial");
piece C is not built. It is the plan's row "the other ways to fill an object", its largest part: legend-engine's
starred lines (11 of its model to model tests, and the 18 "row explosion" tests of its mapping features) and part 2
of `docs/designs/2026-12-30-an-object-made-in-a-line.md` ("one for each of a list whose values also read the list's
owner, fetched").

## The problem

A person has orders. A mapping wants one target object for each order, holding the order's item and the person's
name. There are two ways to write it, and they mean the same:

    // Pure's way: a line makes the objects
    *Person: Pure { ~src SPerson  k: $src.id,
                    lines: $src.orders->map(o | ^Line(owner = $src.first, item = $o.item)) }

    // legend-engine's way: a set with starred lines, read at a property of another set, or asked itself
    *Person: Pure { ~src SPerson  k: $src.id,  lines: $src }
    *Line:   Pure { ~src SPerson  owner: $src.first,  item*: $src.orders.item }

`main` refuses both. The first: a list's object may read its own item and nothing of the row the list is of. The
second: "M2M explosion 'item*' is a roadmap feature".

## Piece A, built: a list's object may read the list's owner

A list inside a fetch is already asked as a question of its own, a subquery, and the values it needs of the row
around it are handed in as its places (`resolver/Questions`, on `main`). The values of the list's objects were not
opened that way; now they are. An object's value may read the list's owner in two ways and no other. One value of
the owner (`$src.first`, a value worked out of several) is a place, handed in as a column of the list's rows, so that
every value of an object is its own row's. A list the object holds that is read of the owner (`all: $src.tags`, an
object or a list of objects of the owner's) is asked of the owner as a question of its own, with rows of its own.
Any other read of the owner left in a value is refused by name (below), and so is a held list that has no rows of
its own. Nothing else changes: no new kind of node, nothing in the lowering, and the SQL is one statement that reads the owner's column inside the list's subquery (the two mappings
above, over tables, as lite writes them on DuckDB):

    SELECT CAST(json_object('k', t0.ID, 'lines',
               (SELECT coalesce(json_group_array(json_object('owner', t0.FI, 'item', t1.ITEM)), '[]')
                FROM ORD AS t1 WHERE t0.ID = t1.PID)) AS VARCHAR) AS result
    FROM PE AS t0

About 115 lines in the resolver. 20 ways were asked from JSON and from tables and compared with Pure's own answers
(`//tools/reference:pure_ask`): the 18 that lite answers are Pure's, lists two deep among them. Recorded:
`core/src/test/resources/worked-answers/owner-reads.txt`, 46 questions.

The source that a checked fetch reports holds what the list's objects read of the owner too: the walker of a tree's
reads (`SourceTrees.read`) is told the objects of the graphs around the one it walks.

## Piece B, built: a set with starred lines, read at a property

Legend-engine works each starred line out as a list in which a value that is not there is kept as nothing in its
place, checks that the lists are of one size, and makes object 1 of the first of each, object 2 of the second, and so
on (`graphFetchInMemory.pure`, `updateConventionsForExplosion`: its `map` keeps nulls).

Where every starred line is a path of properties through the same one list (`item*: $src.orders.item, street*:
$src.orders.address.street`), that is exactly "one object for each item of the list": the sizes always agree and
nothing is paired by place. So:

- **The normalizer** writes the set's function as it would be written by hand, with the builder it writes every set
  with: `map(extent, src | map($src.orders, item | ^Line(owner = $src.first, item = $item.item)))`. A value read
  through an enumeration mapping is read through it; a property that holds exactly one is given one, also where the
  item lacks it, as legend-engine gives it.
- **The resolver**, where a line hands a source object to such a set, takes what the set makes of that object: the
  list of made objects, which is piece A's shape. From there on nothing knows a starred line was written.

Two files of the normalizer and three of the resolver, about 230 lines; no new kind of node, nothing in the lowering,
the SQL of piece A.

Asked of legend-engine itself (`//tools/engine-runner:testable`), 25 questions: every one of them that lite answers
is legend-engine's answer. Recorded: `worked-answers/starred-lines.txt`, 50 questions, and
`worked-answers/owner-reads-more.txt`, 21, the shapes an independent look found faults in (below).

**Refused, each by name:**

- the set asked at the root, where no line gives it a source object: piece C;
- a starred line that is no path through one list (a list written out, a filtered list, lines of two lists):
  legend-engine pairs such lists by their place, which over tables has no order to go by;
- a property that holds at most one, given such a set (legend-engine raises where a source has two items);
- an object of another set held by each made object (`firm: $src.firm` beside the starred lines), fetched;
- such a set with a `~filter`, or in a union;
- the made objects of a list of plain values (`$src.orders.item->map(i | ^Line(item = $i))`), fetched. The
  `^Class` commit that waits (pull request #777) wrote the bare values there, wrongly; it refuses by name now;
- such objects read through a second mapping (the source class is itself mapped in Pure), fetched; as columns they
  answer;
- a value of the owner that is a question (`n: $src.orders->size()`, and a choice made on one,
  `if($src.firm->isEmpty(), ...)`), fetched; as columns it answers;
- a list of plain values of the owner's that each made object holds (`all: $src.tags`, worked on or not, and the
  same of an object made of one object, `$src.firm->map(x | ^L(a = $src.tags))`), fetched from JSON, where the
  owner's own record holds the list: it has no rows of its own to be asked of, and read where it stands it was read
  off the item's record, a wrong answer. Over tables it answers, and so does such a list of an object of the owner's
  (`$src.firm.tags`). As columns it answers; from JSON an ordered question about it (`joinStrings`) comes out
  reversed, as the same list read under another does on `main` with no mapping
  (`$s.orders->map(o | $s.tags)->joinStrings(',')`);
- a value that reads the owner and is neither of the two above (a question about the owner's list that reads the
  item too, `n: $src.tags->filter(t | $t != $o.item)->size()`), fetched: it was answered wrongly over tables. As
  columns it answers;
- a line that reads the starred list again (`all: $src.orders.item` beside `item*: $src.orders.item`), as columns;
  fetched, it answers. It is a list read again inside a function of each of its items, which `main` answers wrongly
  in a query with no mapping at all (one value an item, where it is every item's): the planner refuses it for every
  query now, and the refusal is part of pull request #777's commit that waits.

**An independent look failed the first build on five faults,** each fixed where it came from and not where it
showed: the list read again, above (a wrong answer, refused in the planner); a checked fetch's source that left out
what the list's objects read of the owner (the walker of reads, above); an internal error through a second mapping
(refused by name, above); an internal error where a line's own lambda used the name the normalizer gave the item
(the item is named afresh where the set's function is put in a line); an item's absent value read through an
enumeration mapping raising, where legend-engine keeps nothing (the starred value is read through the same function
as any line's).

**A second look failed it on what a made object holds inside it.** An object made inside an object of the list, made
of the owner or reading one of the owner's values (`m: $src.firm->map(f | ^X(b = $f.name + $o.item))`), reached DuckDB
from JSON as a statement it refused; over tables SQLite gave a list of the owner's (`a: $src.tags`) wrongly, one row
for the whole table; and the made objects fetched with a value of the owner and none of the item were refused over
tables. One cause: which query a database takes an aggregate for. The lowering makes each aggregate its select's own
(`OwnAggregates`, pull request #777), and DuckDB's dialect writes a select's values first where an aggregate holds a
JSON member read of its own rows beside a column of a row around (`ArrowsInAggregates`: DuckDB tries `->` as a
lambda's arrow first, and takes such an aggregate for the query around). They answer now, the same on DuckDB and
SQLite, and on H2 as far as its lists go. Recorded: `worked-answers/made-inside-made.txt`, 179 of the questions that
look asked, each on the three databases. The four left out join two lists of tables end to end
(`$src.tags->concatenate($src.alt)`): fetched, DuckDB gives the two sides in either order from one run to the next,
on `main` too and with no made object (the follow-ups).

## Piece C, not built: the set asked at the root

    Line.all()->graphFetch(#{Line{owner, item}}#)->serialize(...)

The rows of the query are the items of every source object's list, each with its owner's values. Three of
legend-engine's model to model tests ask this, and the 18 "row explosion" tests of its mapping features ask it of a
list of plain values (`description*: $src.description`). What `main` has: a query whose rows are a list's own objects
(`SPerson.all().orders->graphFetch(...)`) and one whose rows are a value of both
(`SPerson.all()->map(p | $p.orders->map(o | $p.first + ':' + $o.item))`). What is missing is the fetch of made objects
over such rows.

Proposed: the same step piece A takes inside a list, taken at the top. The root's rows are the list's rows with the
owner's values they need added as columns (an inner join for tables, the unnesting of the list for JSON), and the
objects are written off those rows. One statement, no subquery per owner. It is tried before it is built, as every
piece here was, and a query over made objects that asks more than a fetch or columns stays refused by name.

## What is asked of the user

1. Sign-off of pieces A and B as built. They land after pull request #777, as its part 2.
2. The go for piece C as proposed.

## The trial

The tag `trial-own4`, in this session's container only. On top of the earlier local work (the JSON column pieces and
the rule trial) and of the `^Class` commit that waits.
