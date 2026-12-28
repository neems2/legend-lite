#!/usr/bin/env bash
# finish729.sh: once the browser reading is whole, its number into the plan and the description, both pushed; otherwise says it is not
S0=/tmp/claude-0/s/042001204567/scratchpad; S=$S0/s6; r=/tmp/claude-0/-home-user-legend-lite/16fe650c-acb0-5e50-9b17-98ebaf4a48e5/tasks/bake3ntyi.output
grep -q "^both:" $r || { echo "not yet"; date -u +%H:%M:%S; exit 0; }
cat $r
t=$(python3 - "$r" <<'EOF'
import re,sys
l=[x for x in open(sys.argv[1]) if x.startswith('both:')][0]
m=re.search(r'middle A (\d+) B (\d+) ms: ([+-][\d.]+)% \(\+-([\d.]+)\)',l); a,b,p,e=m.groups()
print('%s to %s (%s%% (%s))'%(a,b,p,e))
EOF
); echo "=> $t"
python3 $S/s2/numbers729.py "$t"; cd $S0/wt/ops && git add -A && git commit -q -F - <<'EOF'
The plan: item 2.1a timed at its head

Co-Authored-By: Claude Opus 5.6 <noreply@anthropic.com>
Claude-Session: https://claude.ai/code/session_0195rQEoUHi4xVPxKuztWYvk
EOF
for i in 1 2 3 4; do git push origin claude/building-operations-1798386729 2>&1 | tail -1 && break || sleep $((i*2)); done
gh api -X PATCH repos/neems2/legend-lite/pulls/729 -F body=@$S/s2/body-new.md --jq '"729: "+.state+", draft "+(.draft|tostring)+", head "+.head.sha[0:10]+", description "+(.body|length|tostring)+" characters"'
gh api repos/neems2/legend-lite/pulls/729 --jq .body | grep -n "timed at the head\|grouped-set-graph-fetch\|Generated" | cut -c1-140
gh api "repos/neems2/legend-lite/commits/d98bbd8180/status" --jq '.statuses[0] | .context+": "+.state'; git status --short | wc -l; echo "main $(git ls-remote origin refs/heads/main | cut -c1-10)"
