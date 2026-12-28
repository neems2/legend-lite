S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; date -u +%H:%M
for c in "$B/projects.json json 20 12 engine" "$B/trading.json json 20 12 engine"; do $B/pairs2.sh n612 n615 $c | grep "^both"; done; date -u +%H:%M
