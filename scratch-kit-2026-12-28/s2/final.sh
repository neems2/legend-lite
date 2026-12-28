#!/usr/bin/env bash
# final.sh <commit> <pr>: the commit timed on the JVM against main in lite's and legend-engine's mode, the numbers put in the pull request's description
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; R=repos/neems2/legend-lite; rm -rf $B/jvm/c4 $B/turns/ask-c4
cd $S/../wt/ops; bash $S/s2/jvmtime.sh c7 $1 both 3
o=$B/turns/c7-both-json.txt; rm -f $o*
for model in projects trading; do
  bash $B/turns/turns.sh both c7 $o.$model.a json $model 3 0,1 & bash $B/turns/turns.sh both c7 $o.$model.b json $model 3 2,3 & wait; cat $o.$model.[ab] >> $o; done
(python3 $B/turns/sum.py $B/turns/c7-both.txt; python3 $B/turns/sum.py $o) | grep launches > $S/s2/final.txt; cat $S/s2/final.txt
[ $(wc -l < $S/s2/final.txt) = 4 ] || exit 1
gh api $R/pulls/$2 --jq .body > $S/s2/body.now && python3 - $1 <<'PY'
import sys
S='/tmp/claude-0/s/042001204567/scratchpad/s6/s2/'; s=open(S+'body.now').read(); a='## Tier and design'
assert s.count(a)==1
s=s.replace(a,f'''**One edit on the JVM, `{sys.argv[1][:10]}` against `main`**, both builds in one JVM, 6 launches a line; `lite` is lite's mode, `json` legend-engine's; minus is less time, the spread in brackets:

```
{open(S+'final.txt').read().strip()}
```

{a}'''); open(S+'body.new','w').write(s)
PY
gh api -X PATCH $R/pulls/$2 -F body=@$S/s2/body.new --jq '"description updated: \(.number)"'
