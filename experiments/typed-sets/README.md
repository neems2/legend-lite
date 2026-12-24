# Typed sets: the spike's tools (not for merge)

- **The models.** The real model: every `projects/*/*.pure` except `projects/timeseries` and `projects/pricing`,
  each followed by a blank line, concatenated. The trading model: `bazel build //scripts/corpus:trading_model`
  (`bazel-bin/scripts/corpus/trading-model.pure`).
- **The loop.** Build one deploy jar that holds the core (any `java_binary` of the core's, its `_deploy.jar`), then
  `experiments/typed-sets/loop.sh <deploy jar> <overlay dir> <path to javac>` and run with the overlay first:
  `java -Xmx6g -cp <overlay>:<deploy jar> com.legend.compiler.spec.SetsBench <model.pure> 40`.
- **The modes** (`-Dlegend.spike=`): `sets` (the default: a set built directly from the Pure the normalizer writes,
  the first half), `off` (the type-checker's walk, as on `main`), `quick` (a mapping checked by its names only),
  `ceiling` (typing a set costs nothing).
- **The shadow check** (`-Dlegend.spike.shadow=true`): every set built both ways and compared; `SetsBench` prints the
  counts (`same`, `DIFFERENT`, `WRONG`, and each reason a set fell back).
