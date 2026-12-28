S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; date -u +%H:%M
for c in "$B/projects.json json 10 12 engine" "$B/trading.json json 10 12 engine" "$S/../big/model.pure lite 10 12 lite" "$B/trading.pure lite 10 12 lite"; do $B/pairs2.sh n0 n612 $c | grep "^both"; done; date -u +%H:%M
