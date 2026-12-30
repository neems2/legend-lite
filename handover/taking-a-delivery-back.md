# Taking a delivery back

For the user to decide. Nothing is built.

A wrong file was loaded this morning. The desk wants its tables as they were before it, and the record of what happened kept.
Sending the right file mends most of it, and that works today. It cannot remove a row that should never have come: a trade
that is in the wrong file and not in the right one stays.

## The rule

**Taking a delivery back is one more batch. It puts the rows back as they were before the delivery, and deletes nothing.**

```python
ll.take_back(MODEL, DEPLOY, "desk::Trades", request="eod-2026-12-22")     # or batch=41
```

Batch 41 brought the wrong file. Batch 42 ends what 41 began, and brings back what 41 ended. The record says "42 took back
41, by whom, at what time". The delivery goes back whole: all its files and all its datasets, never one of them.

## What it means

| | |
|---|---|
| **The table now** | As it was before the delivery. The next file lands on that. |
| **What was known then** | Unchanged. Who asks for 10 o'clock this morning still sees the wrong rows, since that is what people saw. |
| **Business dates** | What was true on each date is again what was held before the delivery, for old dates too. |
| **The views on it** | They follow, as after a load. Until then they still show the wrong rows. |
| **A view behind a barrier** (it waits for trades and prices, say) | It goes back to its own last state from before the delivery, at once, without asking its barrier. Else it would keep the wrong prices until tomorrow, or join new trades to old prices, which its barrier is there to stop. It moves on when the right file comes. |
| **A product over them** | Shows the same as what it reads. Its refresh number goes up, since something changed; its business date goes back to yesterday, so another team's "is Tuesday ready" says no again. |
| **Another team's own views** | They see a higher number and refresh when their scheduler next runs. Lite cannot call back a copy or a report already sent out. |
| **The wrong file sent again** | Refused: "it was taken back". An id of its own says that it is meant. |
| **Taken back by mistake** | Take back the take-back: the same thing once more. |

## Later deliveries on top

**Refused, unless they go back too.** `take_back(..., with_later=True)` takes back 41 and every batch of that feed after it, as
one batch, and its answer lists them, to be sent again.

Why not only 41? Because the history cannot tell. Trade A is wrong in 41, and 42 sends the same values for A. A row that comes
again as it was leaves no trace, so nothing shows that 42 said it too. Taking back 41 alone would remove what 42 confirmed, without
a word.

Where each delivery is the whole table, a later one has already replaced it: it is refused with "42 has replaced it, nothing of
it is left".

## What else is refused

- **A table that only grows** (`AppendOnly`), at first. Its rows have no end, so they could only be deleted, and past answers would
  change. The same for a view that only adds what is new. Both need a way to end a row; that is a second step, if wanted.
- **A delivery whose earlier rows are gone,** where the model does not keep every version.
- **One from before a change of the dataset's key, dates or type.** A column added since is fine: it is empty in the rows that
  come back.
- **A batch of a view.** Take back the delivery that it read.

Whoever loads may take back, and needs no right to make anything.

## Downsides

- It is loud on purpose: every dependent sees one more change, and a business date that goes back. A scheduler that thinks a date
  only moves forward will be surprised.
- With a week of deliveries on top, the week has to be sent again. The desk must still have the files: lite keeps their names
  and checksums, not their rows.
- Between the take-back and the refresh, the tables are right and the views are not yet, as after any load.
- It costs about what the delivery cost: the same rows are written again.
- The table keeps the wrong rows for ever. Where they must not exist at all (someone's private data), this is not the tool.

## Against the other ways

| Another way | Why not |
|---|---|
| Delete the batch's rows, as if it never was | Fast, but yesterday's report no longer comes out the same, and the record says a thing that the table does not. |
| Point readers at an older batch | Each reader has to know, and the next load brings the wrong rows back. |
| Send the opposite rows by hand | What desks do today. It works for a row or two, and goes wrong with the views. |

## Tried by hand, 2026-12-30, on DuckDB and Postgres

Monday right; Tuesday wrong in both trades and prices, one trade that should not exist; a view that joins the two.

- The batch put back as one more: trades, prices and, after its refresh, the view are Monday's again. Tuesday as known then still
  shows the wrong rows. The right file then lands as usual.
- A delivery that repeats a row does leave no trace of it.

Not tried: Snowflake, business dates, the barrier, an added column, another team's product.

## To decide

1. One more batch that deletes nothing: yes? *Recommended.*
2. Later deliveries on top: refuse, or take them back too when asked. *Recommended.* Or guess row by row, which can lose data.
3. Views behind a barrier go back at once. *Recommended.* Or they wait, and show the wrong rows meanwhile.
4. The business date a product shows goes back. *Recommended.* Or it stays, and says "ready" over yesterday's data.
5. Tables that only grow: later. *Recommended.*
