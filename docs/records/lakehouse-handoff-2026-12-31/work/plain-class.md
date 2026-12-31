# A class with no dates, over a table that keeps history

**The owner approved this on 27 December 2026. It was then neither written up nor built, and it had dropped out of the list.** They were
asked: "Shall I write that up as a one-page design and build it: current rows by default, and an earlier batch when the query asks for
one?" Their answer: "Yes current rows by default and using what legend has for version is great".

## What happens today

Run on 31 December on DuckDB, with CI's package of `main` and with that of #784: the same rows. Trade 1 was loaded as 10 and then as 15;
trade 2 stays 5. The current rows are (1, 15) and (2, 5). To see it, after the story was played once:

```bash
cd /tmp/handoff/work && PACKAGE=$(ls -d /tmp/legend-lite-story/pkg-* | head -n 1) \
  /tmp/legend-lite-story/venv/bin/python -W ignore plain-class.py $(mktemp -d)
```

| Asked | Rows |
|---|---|
| A query of the class, `t::Plain.all()` | (1, 10), (1, 15), (2, 5): the old row too, without a word |
| A data product over the class | The same, so a total counts trade 1 twice |
| A view that lite keeps, over the same class | (1, 15), (2, 5) |
| The class at an earlier batch, by `forVectorJSON` | Refused by name |

So the ordinary thing, a team's product over its own class, adds old and new rows together, and one text means two things.

## What was approved

1. **The current rows by default,** in a query and a product as in a kept view: a class with no dates cannot tell versions apart, so hardly
   anybody wants old and new rows added together.
2. **An earlier batch by Legend's own function,** which datasets have already: `->forVectorJSON('{"desk__Positions": {"batchId": 2}}')`. It is
   to work on classes too. It names the ingest, because each ingest numbers its own batches.
3. **Every version, or the rows as known on a day:** both work today. `.allVersions()` gives every version, and a class that is marked as dated
   takes `.all(%2026-12-01)`.
4. **Nothing in the mapping.** Every such class would need a line more, and a forgotten line is how people get wrong totals.

**The downsides they were told.** A model that reads every version through such a class today gets only the current rows until it asks for
`.allVersions()`. And nothing in the model says that only the current rows come back.

## What is to be done

- Read in the pinned sources what legend-engine gives here. If it gives every version, this is a deliberate difference: a register row.
- Two things that were not asked, for that page to say: which editions change, and what a class with no dates gives when it is made from a dated class.
  Today that is every version (`SourceQueries.everyVersion`).
- One page in `docs/designs/` with the above, and the owner's words on that page. It also amends
  `docs/designs/2026-12-26-any-query-as-a-view-or-a-product.md`, which leaves the question open under "What it will not do".
- Build it on DuckDB, Postgres and Snowflake, with a list of the answers that change, and a new step in the story: a class with no dates.
