Another team's data product is read on one's own deployment, as its own team deployed it. On DuckDB too, a product is now read as it is deployed; only a class with dates is still worked out from the tables there, exactly as before.

**What a person sees**

- **RISK asks on its own deployment.** It includes the desk's data space, joins its own class to the desk's by a model join, and needs rights on the desk's product alone. Nothing of the desk's is loaded, planned or asked for beside that product.
- **A team with nothing to deploy** writes `deploys: [ ]` and asks.
- **What the desk changes in its model and does not deploy changes nothing for anyone.** A column that is in the model and not yet in the database is refused: "desk::Book.positions (...) is not there as this model has it: deploy desk::On first".
- **On DuckDB a product must be deployed before it is read**, as on Postgres and Snowflake.
- **Which products are one's own** is told by the deployment's `deploys`. Any other is read as the deployment that does name it made it, on the same database; where none does, the words say to put it in one.

**Not in this step, and refused by name:** a materialized view, or a product to be deployed, over another team's product (step 2 of the page).

**A wrong answer found on the way, and mended.** On DuckDB a deployed function given a value of the row beside it answered for its own rows: 4, 4, 4 where 2, 1, 1 is right. A macro reads its argument inside its own text, where the caller's `t0` was taken for the macro's `t0`. Each macro's names are now its own. Lite's own statement works such a value out in a query beside the call and gives the function that query's column, so a file that an earlier lite deployed is answered right too, with nothing deployed again, and a function may be given its own result (`DeployedAccessPointsDuckDbTest.aMacroOfAnEarlierLiteIsGivenTheValuesOfTheRowBesideIt`, on the old macro's text).

## Answers that move

They go to the user, whole, before this lands.

| What was asked | Before | Now | What to do instead |
|---|---|---|---|
| Another team's deployed product, on one's own deployment on the same database | Refused, unless one's own deployment loads its data | Answered as that team deployed it | |
| `deploys: [ ]` | Refused | Taken: a team that only asks | |
| An access point that only hands on a function saying `Relation<Any>` | On DuckDB answered; elsewhere deployed, and then not read | Answered on all three | |
| **DuckDB**, a product changed and not deployed again | The new function's rows | The deployed one's rows; a new column or access point is refused by name | Deploy again |
| **DuckDB**, an access point sorted by a column it does not show | Answered in that order | Its deploy is refused, as on Postgres and Snowflake already | Show the column, or sort where it is asked |
| A product no deployment names | Worked out from the tables | Refused by name | Put it in the `deploys` of a deployment, and deploy |
| Of such a product, an access point no database can hold: a parameter of another kind than one value (or a list of String, Integer, StrictDate or an enumeration), a pivot that writes no values, two names that differ in case alone | Answered | Refused | Write the pivot's values, another name, `%latest` in the function in place of a `LatestDate` parameter; the other parameters have no equal |
| An access point or a materialized view of one's own over a product that one's own deployment does not name | Answered, where the data is loaded there (on DuckDB an access point wherever the file has the data) | The deploy is refused by name | Name that product in one's own `deploys` too. The catch: one's deploy then also makes that team's view, as one's own copy of the model has it. Step 2 does it properly |
| **DuckDB**, a class with dates over a product | From the tables | The same: 961 questions asked of both, none different | |
| **DuckDB**, the same over a product that ANOTHER deployment deploys, where one's own deployment loads the data | Answered at any date | Answered at `%latest` with a processing date; any other date refused by name | Map the class to the dataset, or ask an access point that takes the date |
| **DuckDB**, one's own class with dates over a product written over a class with dates | Refused | Still refused, though the page lists it as to mend: it comes with past dates | |
| Two teams' products that read each other through classes | Refused | Refused in other words, by the access points' names | |

## A note, nothing changed

A `ModelJoin` is held to less than legend-pure holds it to: legend-pure wants the lambda's parameters named after the association's ends, and refuses, when it compiles, two parameters of one name and an end whose class has no mapping. Lite takes typed parameters of other names, and compiles `{p, p|true}`. This PR leaves that as it was.

## Proof

- The page's story, by Python, every number worked out by hand: `//python:teams_test` (DuckDB), `//python:teams_postgres_test` (Postgres 16, an account for each team), `//python:teams_snowflake_live_test` (Snowflake, two of the user's roles, the second with no secondary role).
- Every kind of question of a product, from a second deployment, by Java's runner, which lite's server runs: `DeployedAccessPoints.anotherDeploymentReadsAProductAsItIsDeployed`.

## Tier and design

Tier: 2
Design: docs/designs/2026-12-29-teams-use-each-others-models.md

https://claude.ai/code/session_01XmdJ7kTnE1WqnVeaHmWzRX

---
_Generated by [Claude Code](https://claude.ai/code)_
