#!/usr/bin/env bash
# rest.sh <classes> <root> <tests dir> <out>: integration, normalizer and compiler tests in two halves, what only Bazel can give left out
S=/tmp/claude-0/s/042001204567/scratchpad/s6
for half in '^com\.legend\.integration\.[A-H]' '^com\.legend\.integration\.[I-Z]' '^com\.legend\.(normalizer|compiler)\.'; do
  MISS=60 bash $S/unit/some.sh $1 $2 $3 "$half" 3 400 2>&1 | grep -a "^classes\|^  FAIL\|NOT RUN\|^slow"
done | grep -av "embedded.postgres.root\|embedded.clickhouse.root\|PRICING_PROJECT_FILES\|SourceFiles.Holder\|sql.corpus.regress\|ExceptionInInitializerError" > $4
