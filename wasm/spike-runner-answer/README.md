# A spike, never for merging (2026-12-15): where legend-engine's answer is written for a host that only plans

Two ways were tried, both giving today's bytes:

1. **One Java writer, on the runner's side** (`//wasm:engine_writer`, `com.legend.edge.wasm.WriterExports`): the
   writer as a browser module of its own with no planner in it, fed the plan half (data) and the host's rows, as JSON
   text or as columns. 1,567 classes and 1.84 MB (0.62 MB gzipped), against the engine module's 10,243 and 9.64 MB.
2. **A writer written by hand in TypeScript** (`engine-answer.ts`), reading a frame and spelling names the plan half
   carries (`HostAnswers.jsonPlan`'s `write`, `Presenter.engineSpelling`, `PureV1Writer.frame`).

Measured on Node 22 (not a browser), six columns (two texts, two integers, two Floats, nulls), the best of three:

| Rows | Today | Today, a Float's token written directly | The writer module fed columns | By hand in JavaScript |
|---|---|---|---|---|
| 1,000 | 29 ms | 21 ms | 12 ms | 1 ms |
| 100,000 | 2,675 ms | 1,935 ms | 1,095 ms | 106 ms |
| 500,000 | 17,683 ms | 12,393 ms | 8,455 ms | 567 ms |

Inside the writer module, 100,000 rows (`profile.mjs`, before the Float change): cells out of JavaScript 45 ms; row
objects 210 ms; `RowDecode.cells` 68 ms; `Double.toString` of the Float cells about 270 ms (TeaVM's is about five times
V8's); 1.2 million `StringWriter` writes 60 ms; the rest, about 1,200 ms, the writer's work a row and a cell at a time.

Run: `bazel build //wasm:engine_writer //wasm:engine_planner`, then
`node --experimental-wasm-exnref --max-old-space-size=7000 wasm/spike-runner-answer/measure.mjs
"$(readlink -f bazel-bin/wasm/engine_planner)" "$(readlink -f bazel-bin/wasm/engine_writer)"`.
`corpus.mjs` compares the TypeScript writer with Java's cell kind by cell kind (add `--experimental-strip-types`, and
the repository's root as its second argument).
