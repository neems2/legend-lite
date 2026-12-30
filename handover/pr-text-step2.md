A team can keep rows of its own over another team's data product, and share a product of its own built on one. Step 2 of the page; step 1 is #757.

**What a person sees**

- **RISK keeps a view over the desk's product.** Its `refresh` lands nothing where the desk landed nothing and changed no logic, and lands once where it did. The rows and the state of the desk's product they are of are read by one statement, so what the desk lands meanwhile is in it whole or not at all.
- **RISK shares a product built on the desk's**, and FINANCE reads it with rights on RISK's product alone.
- **Each access point says which state it is in**, by a view beside it, `positions_refreshed` beside `positions`: its number, a digest of its logic, and what it stands on of other teams. `refreshed` and `refreshed_from` say the same of a whole product, for people.
- **All of a refresh is of one state of the other teams.** Where one of them moves between two views nothing lands, and it runs again by itself.
- **A circle of teams** is refused by the deploy that would close it, though no one model has it whole.
- The owner gives `positions_refreshed` with `positions`. A deploy or a refresh that may not read either, or that reads a column that is not deployed, is refused by its name before anything is made.

## Answers that move

They go to the user, whole, before this lands.

| What was asked | Before | Now | Why |
|---|---|---|---|
| A refresh of a view over another team's product | Refused: "... a refresh does not read another team's product yet" | It lands, and its record says which state it read | This step |
| A deploy of a product over another team's | Refused: "... is not deployed yet" | Deployed over what that team deployed | This step |
| What any deploy answers | A row for each access point | Two more for each product: `refreshed` and `refreshed_from` | Each product says its state |
| An access point named `refreshed`, `refreshed_from` or `refreshes` | Deployed | Refused by name | The names are lite's |
| An access point named `x_refreshed` beside one named `x` | Deployed | Refused by name | The name is that of the state of `x` |
| A command that Postgres takes back for a deadlock | Fails in Postgres's words | Runs again, a few times | A deploy and a refresh of two teams can each wait for the other |
| What a deploy leaves behind where an access point is taken out of the model | It, and its `_as_of`, are "left over" | Its `_refreshed` too | It has one |
| The past of an access point that reads another team's directly | (it was not deployed) | None, and the deploy's answer says whose it is to ask for | Not done, below |

## What is not done

- **A barrier does not see another team's product.** Rule 6 of the products' page says that `latest` has a row for each access point a team's views read; it has rows for the team's own deployment's ingests alone. A barrier on an ingest whose views read nothing but another team's product is refused.
- **A state says no business date** (rule 4 of that page), and what a batch says of itself (its attributes) is not carried to who reads the product.
- **An access point's number moves as each view under it lands**, not once all that follow a load by themselves have (rule 5).
- **A landing of one team's starts no refresh of another's:** that team's own scheduler does.
- **An access point that reads another team's product directly has no past of its own**, on every database and whatever the owner gave. The past is given apart from the rows; if the deploy depended on it, an owner who gives rows alone would keep RISK from deploying, or a right given by somebody else would change what RISK's deploy makes. What RISK keeps in a view of its own has its past. The other way is to refuse the deploy until the past is given.
- What a kept view stands on further back is named without a number.
- On Snowflake two deploys at the same moment can still close a circle between them. It then refuses to read the state views of either, in its own words.
- A product's columns where its logic is not in the model, and what a data space publishes (step 3).

## How it is tested

`python/tests/graphs.py` makes up graphs of three to six teams, then loads, refreshes, refused refreshes, changes of logic, new columns, circles, and on Postgres another team that lands in the middle of a refresh. It works out what each view must hold and who is behind from the feeds alone, and compares after every step: 60 graphs on DuckDB, 120 on Postgres.

## Tier and design

Tier: 2
Design: docs/designs/2026-12-29-teams-use-each-others-models.md
