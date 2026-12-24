# Your task: learn and design steps 7 and 6 of the Lakehouse program: data quality rules; barriers, availability and schedules

Designs only, two short pages, each with the choices for the user. No product code before the user signs a page
(`AGENTS.md`, "Design first"). After a sign-off, which the lead will pass on with the user's own words, this session
builds that page: data quality rules first, since nothing else waits on them.

## The user's words (2026-12-22)

"learn about other lakehouse constructs like barriers/availability, data quality rules, and any others we can spot".

The signed page (`docs/designs/2026-12-22-lakehouse-end-to-end.md`) has them as its last two steps: "6. Barriers,
availability and schedules." and "7. Data quality rules, run as ordinary queries.", and says under "The later
steps": "Step 6: only the shape of a barrier and of an availability is public, not how they run. Watermarks, which
`asReproducible` and `forWatermarkId` name, belong here." and "Step 7: upstream has three kinds of rule: on classes,
on relations, and a comparison of two relations."

## Page one: data quality rules (step 7)

- Read upstream first: legend-engine's data quality extension (Apache-2.0, in the pinned sources: look for
  `legend-engine-xts-dataquality`), and legend-studio's editor and protocol for it (attach and clone
  `finos/legend-studio`). Find the three kinds of rule, their grammar and JSON, what running one returns, and how a
  failing rule is reported.
- Lite's stance, already signed: a rule runs as an ordinary query, planned and executed like any other (one
  compiler, one planner, one exec; the database does the work; no second evaluator). The page says how each kind of
  rule becomes a query, where it runs (a data space's execution context for a rule on classes; a deployment for one
  on a dataset or an access point), what the answer is (the rows that break it, a count, or both), and what lite
  refuses by name.
- Where rules meet the rest of the Lakehouse: a rule on an ingest's dataset after a load, on a data product's access
  point, on a materialized view. Whether a failing rule may stop a load or a view from landing is a choice for the
  user: give its downside either way. Do not design the trigger itself: page two's.
- The apps: say what Query, DataCube and the demo would show, in one paragraph; build nothing there in the first
  pull request unless the user asks.

## Page two: barriers, availability and schedules (step 6)

- What is public: the shapes in legend-studio's protocol (an ingest's `barrier?`, `autoTrigger?`, `evaluationUser?`,
  `compute?`; a data product's availability; anything about schedules, watermarks, `asReproducible`,
  `forWatermarkId`). Write down exactly what each shape holds and what, if anything, upstream says it means. Where
  upstream is silent, say so: lite's answer there is a register row the user rules, never a guess presented as
  upstream's.
- What lite has to build on: loading is a command, not a service (`load`; the user's answer 4 on the signed page);
  batches are numbered for each ingest; `batch_metadata` records every batch; a sibling session is designing
  materialized views (step 4), which owns "a view is recomputed by a command"; another builds reads as of a batch
  (step 2e). Lite's server does not sign in to databases yet (a design of its own, not started), so anything that
  must run by itself on a schedule has no home in lite today: the page must say plainly what lite would do instead
  (for example: the commands are what a scheduler of the user's own calls) and what that costs.
- Keep it small: what a barrier and an availability would mean in lite, the least that makes them useful, and what
  is left refused by name.

## Also: "any others we can spot"

While you read upstream's Lakehouse protocol, list every construct lite does not have yet, one line each (what it is,
where it is declared upstream, whether lite reads it, refuses it by name, or ignores it). The lead knows of: business
dates as a write mode (`batch_milestoned_business_temporal`; the user asked for it, its design waits for four answers
of theirs); `TemporalSnapshot` as a read mode; the other preprocessors; Avro. Put the list in your report, not in the
pages.

## Deliverables

`docs/designs/2026-12-24-data-quality-rules.md` and `docs/designs/2026-12-24-barriers-and-availability.md`, each one
page in the form of `docs/designs/README.md`, with an example a user can read, plain English, wrapped at 120
columns, "Not yet signed off." in the sign-off line. One draft pull request on your branch that holds only the two
pages: open it with the first page and add the second when it is written. After each page, report to the lead: the
choices as a numbered list, each with its downside and your recommendation. Then wait for the sign-off before any
product code; if the user signs one page before the other, the lead will arrange how they land.
