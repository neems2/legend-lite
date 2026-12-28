#!/usr/bin/env bash
# browser.sh <commit> <pr>: the commit's browser modules built, timed in Chromium against main's (chrome/both), and the numbers put in the pull request's description
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; B=$S/bench; R=repos/neems2/legend-lite; n=b$(echo $1 | cut -c1-6)
bash $B/plain.sh $n $1 lite engine; (cd /home/user/legend-lite; bazel shutdown) > /dev/null 2>&1
ls $S/chrome/$n/lite/classes.wasm $S/chrome/$n/engine/classes.wasm $S/chrome/both/lite/classes.wasm $S/chrome/both/engine/classes.wasm > /dev/null || exit 1
: > $S/s2/browser.txt
for cell in "$S0/big/model.pure lite lite projects" "$B/trading.pure lite lite trading" "$B/projects.json json engine projects" "$B/trading.json json engine trading"; do set -- $cell $1 $2
  echo "$3 $4: $(bash $B/pairs2.sh both $n $1 $2 6 12 $3 | grep '^both:' | cut -d' ' -f7-)" >> $S/s2/browser.txt; set -- $5 $6; done
cat $S/s2/browser.txt; [ $(grep -c '%' $S/s2/browser.txt) = 4 ] || exit 1
gh api $R/pulls/$2 --jq .body > $S/s2/body.now && python3 - $1 <<'PY'
import sys
S='/tmp/claude-0/s/042001204567/scratchpad/s6/s2/'; s=open(S+'body.now').read(); a='## Tier and design'; assert s.count(a)==1
s=s.replace(a,f'''**One edit in Chromium, `{sys.argv[1][:10]}` against `main`**, both modules in one tab, 12 launches of 12 pairs a line:

```
{open(S+'browser.txt').read().strip()}
```

{a}'''); open(S+'body.new','w').write(s)
PY
gh api -X PATCH $R/pulls/$2 -F body=@$S/s2/body.new --jq '"description updated: \(.number)"'
