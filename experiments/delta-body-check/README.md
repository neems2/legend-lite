# SPIKE: an edit-time delta of the body check (2026-12-24)

Not for landing. `Compiler.compileFailuresDelta(text, edition, held)` builds the model in full and reuses, from the
check before, each function's clean result that the edit cannot have changed (`com.legend.compiler.delta.Reads`, the
recording view of the model and the kept state; `Fp`, the fingerprint; `com.legend.compiler.IndexReads`, the fast
path's element reads). `Shadow.java` here is the shadow check: random single edits, the delta check against the full
check, the failures compared as the door words them.

Run without Bazel: build `//core:server_deploy.jar`, compile the spike's files over it with `javac` into an overlay
directory, then

    java -cp overlay:server_deploy.jar:. Shadow <model.pure> <edits> <seed> [kind,kind...] [out-dir]

`-Ddelta.fast=false` turns the fast path off (answers compared for every unit); `-Ddelta.cross=true` asks the slow
way too for every unit the fast path lets stand and counts each disagreement; `-Ddelta.trust=true` is a measurement
only (every kept result stands unasked: the floor); `-Ddelta.prepass=K:Mapping,...` names the kinds of element a
mapping's expansion is taken to depend on whole.
