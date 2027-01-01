# Hand-over files for the model to model program (2027-01-01)

A scratch branch: never merged as it is. It holds what was only in the session that ran this program until
2027-01-01, for the session that takes over. That session may be in another account: it cannot read the old one.

**The entry point is on `main`:** `docs/records/parity-program-2026-12-23/MODEL-TO-MODEL-PLAN.md`, "Start here".
This page only adds what that page does not have yet.

## Where things stand (2027-01-01, 16:10 UTC)

- **On `main`:** the use-case suite (#796), `^Class` (#777), subtypes (#780), a first piece of step 6 (#801), JSON
  columns (#789, merged at 15:55 UTC as `2478026e88`). Legend-engine's own model to model tests: 91 of 231. JSON
  column tests: 107 of 156.
- **`main`'s CI on `2478026e88`:** 59 jobs green and one still running when this was written. Read it first. Two
  tests of another program timed out today on slow runners and passed on a re-run (`//core:history_made_up_test`,
  `//core:pricing_postgres_test`).
- **#802** (`claude/made-objects-read-the-owner`, draft, head `190b438435`): reviewed at `c4e2326e24`; the commit
  after it is Markdown only (the user's sign-off line on the design page, four follow-ups). The old session is
  unsubscribed from it. What is left is below.
- **The serializer's options** (`claude/serializer-options`, `b142cf141d`, no pull request): as "Start here" says.
- **Parked for the user's word on a design:** #790, #791, `claude/lists-over-tables-design`.

## What is left to land #802

"Start here" on `main` lists the steps. Two of them have changed:

1. The sign-off line is already on the design page (`190b438435`). Do not add it again.
2. A merge of `main` conflicts in four files. Take `main`'s text of all four, then:
   - `use-cases/KNOWN.txt`, `use-cases/plans/ClickHouse.txt`, `use-cases/plans/Trino.txt` are written by the suite:
     append `review-questions.q` (beside this page: the third look's 11 questions, model `TWk`) to a file of
     `core/src/test/resources/use-cases/` such as `reviews-791.txt`, then ask, `record` and `plans`
     (`model-to-model/grid/README.md`, "The suite CI runs").
   - `MODEL-TO-MODEL-PLAN.md`: put #802's two edits back. Row 8 of "The order" ends: "a fresh trial first. Its made
     objects' half is built (2027-01-01): the objects made of a list read the list's owner, by the lowering's own
     stack of rows, which takes the place of that half of the parked #791". In "Left of it, each tried before it is
     built", the item "one for each of a list whose values also read the list's owner" goes, and this sentence
     follows the list: "(One for each of a list whose values also read the list's owner is built, 2027-01-01: the
     design's last section.)". Then say in "In short", "Start here" and "What landed" that #789 and #802 landed, and
     add #802's row to "What the user decides" (the words are in "Start here").

In the same commit, two corrections to `FOLLOW-UPS.md` (found after #789 was pushed):

- The entry "`toOne()` of an object a record holds has no raise of its own" says "over a JSON column never: the next
  entry". The next entry is now the one on a cast after `toOne()`: the JSON column entry is the one after it.
- Add to that entry what was read in the pinned sources on 2027-01-01 (under Bazel's `external/`, the folders
  `+http_archive+legend_pure_src` and `+http_archive+legend_engine_src`):
  - **Pure raises in its Java runtime:** `CommonToMultiplicity.java` (interpreted) and `CompiledSupport.java`
    (compiled): "Cannot cast a collection of size N to multiplicity [1]".
  - **Legend-engine's in-memory run raises in Java:** the Java it generates calls `Library.toOne`
    (`core_external_language_java_conventions_essential/grammar/lang.pure`, function `toOne`), and
    `org/finos/legend/engine/plan/dependencies/util/Library.java` throws `IllegalStateException("Cannot cast a
    collection of size 0 to multiplicity [1]")` for nothing, and for a list that is not of one.
  - **Legend-engine's SQL does not check:** `core_relational/relational/pureToSQLQuery/pureToSQLQuery.pure` pairs
    `toOne_T_MANY__T_1_` with `processNoOp` ("Ignores the function and only processes the first parameter").
  - **Not asked yet:** what legend-engine's runner answers to the recorded questions (`use-cases/reviews-789`, models
    `Mapped` and `MappedHeld`), on a JSON source and on a JSON column.

## The user's words a new session needs

They are in the plan's table "What the user decides". Two matter at once:

- 2027-01-01: "Yes merge if green, reviewed, and no decisions going forward": a pull request of this program that is
  green, reviewed and holds no decision of the user's is merged without asking.
- 2027-01-01: "Let's land this and add for the next session to look closely and carefully": `toOne()` is the first new
  piece, looked at closely, with a design page before any code.

A new session still needs the user's own word, in that session, for what `AGENTS.md` says needs it (which branches it
may push to, a push to `main`, a design or a ruling).

## Tools that were only in the old session (`tools/`)

Small wrappers. Each has the old session's scratch folder written into it: change `S=` and the paths first.

| File | What it does |
|---|---|
| `build.sh <worktree> <name>` | compiles a worktree's `core` and `Ask.java` with `javac`, without Bazel, from the jars of one earlier Bazel build of `//core:core_tests_integration` |
| `ask-one.sh <build> <file.q> [h2\|sqlite]` | asks one file of questions of a build (`model-to-model/ask/ask.sh`) |
| `tests-without-bazel.sh` | `UseCasesTest`, `WorkedAnswersTest` on three lanes and `UseCasesOnEveryDatabaseTest`, with JUnit's console runner, in about 7 minutes |
| `post-review.py` | cuts a reviewer's report out of its transcript into the comment the audit gate reads |

Never run Bazel while one of them, or a reviewer that uses them, is running: the machine has too little memory.
