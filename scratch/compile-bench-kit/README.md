# Compile-time measuring kit (scratch: never merge this branch)

Shared by the sessions working on compile time, so every number is measured the same way.

**The yardstick** is the model check of the real model in a Chromium tab: `models/projects.pure` (3.3 MB of Pure, this
repository's `projects/` as one file) through the browser module's `modelCheckOrError`, the Studio flow, lite's
edition. `models/trading-model.pure` (2.4 MB, many sets that extend another) is the second model. The JVM misranks
the browser (allocation and small idioms cost far more in the WebAssembly module): a change is judged in Chromium.

## The browser module

```
export PATH=/root/.local/bin:$PATH
bazel build //wasm:planner_dir && cp -rL bazel-bin/wasm/planner_dir /somewhere/<name>
```

One directory a build (`classes.wasm` and `wasm-gc-module-runtime.js`). Build `main` into one and the change into
another.

## A and B in one tab

```
node browser/chrome-ab.mjs <dirA> <dirB> models/projects.pure <repo>/scripts/corpus/queries.pure 25
```

Alternating pairs after a warm-up; prints both medians, the ratio, in how many pairs B was faster, and whether the
check's answer was the same in every pair. With the trading model it also plans the corpus queries on a held model in
both builds and says whether the plans are the same. Chromium and Playwright are pre-installed in a cloud session.

Keep the machine quiet while it runs: no Bazel, no JVM run. A difference under about 3% needs 25 pairs or more and a
second run; one run with Bazel alongside showed 8% for a change that a quiet run showed as nothing.

## A CPU profile in Chromium

A build that keeps its function names: in `tools/teavm/TeaVmCompile.java` change `setObfuscated(true)` to `(false)`,
build and copy the directory, then `git checkout tools/teavm/TeaVmCompile.java`. Never commit that edit.

```
node browser/chrome-prof.mjs <dir> models/projects.pure 6 out.cpuprofile
node browser/prof-agg.mjs out.cpuprofile self|incl 40 [regex]
node browser/prof-under.mjs out.cpuprofile '<root substring>' leaf|inner|pair 30 [names, short: 'MapChecker::check']
node browser/prof-parents.mjs out.cpuprofile ...      (who calls a function)
node browser/prof-callers.mjs out.cpuprofile ...
```

## JVM probes (`jvm/`)

Scratch classes in the product's own packages (they reach package-private code). Never committed to a PR.

```
bazel build //core:product_sql_measure
R=bazel-bin/core/product_sql_measure.runfiles
JB=$R/rules_java++toolchains+remotejdk25_linux/bin
CP=$(find -L $R/_main $R -maxdepth 6 -name '*.jar' | sort -u | tr '\n' ':')
$JB/javac -nowarn -d out -cp "$CP" jvm/com/legend/compiler/spec/TreeHash.java
$JB/java -Xmx6g -Xss64m -Duser.timezone=GMT -cp "out:$CP" com.legend.compiler.spec.TreeHash models/projects.pure trees.txt
```

- `compiler.spec.TreeHash <model> <out>`: every function's typed tree as text. Run on `main` and on the change and
  `cmp` the two files: the proof that a change moves no typing.
- `integration.CheckTime <warm> <runs> <model>`: the whole check timed on the JVM.
- `integration.KindTime <model> <passes>`: typing time by kind of function (class sets, properties, ...).
- `integration.Vocab <model> <passes> <names>`: which calls the class sets are written with, weighted by typing time.
- `integration.ShowGen <model> <function...>`: a written function's body as Pure text.

## Where the time goes (real model, Chromium, 2026-12-23, after PRs 476 and 478)

Shares of the check (`LiteV1Api::operate` is 88% of samples; the rest is the garbage collector and the page):

| Part | Share |
|---|---|
| Typing every body (`SpecCompiler::compile`) | 35.7%, of which mappings' class sets are about two thirds |
| Writing the mappings' functions (`LegacyExpansion::write`) | 9.5% |
| Resolving names again in what was written (`SynthesizedNames::resolve`) | 3.8% (being removed) |
| Parsing the text (`ModelFromText::parse`) | 11.9% |
| Name resolution of the model (`NameResolver::resolveList`, inclusive) | 5.8% |
| Reading the request's JSON string | 2.6% |
| Mapping pre-pass (`MappingPrePass::run`) | 6.4% |
| Model context (`PureModelContext::from`) | 4.9% |
| Integrity check (`ModelIntegrity::check`) | 4.4% |
| Three walks after typing | about 2.5% |

Typing itself is flat: no function holds more than about 5% of it.
