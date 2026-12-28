S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; date -u +%H:%M
for x in "n614 n612" "n612 n615"; do set -- $x; for c in "$B/projects.json json 10 12 engine" "$B/trading.json json 10 12 engine"; do $B/pairs2.sh $1 $2 $c | grep "^both"; done; done; date -u +%H:%M
