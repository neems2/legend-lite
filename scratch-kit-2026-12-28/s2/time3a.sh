S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; read M A T2 T3 < $S/s2/chain.txt; export PATH=/root/.local/bin:$PATH
$B/plain.sh n0 $M lite engine; $B/plain.sh n614 $A lite engine; $B/plain.sh n612 $T2 lite engine; $B/plain.sh n615 $T3 lite engine
cd /home/user/legend-lite; bazel shutdown; git branch --show-current; date -u +%H:%M
for c in "$B/projects.json json 10 12 engine" "$B/trading.json json 10 12 engine" "$S/../big/model.pure lite 10 12 lite" "$B/trading.pure lite 10 12 lite"; do echo "$c" | sed 's#.*/##'; $B/pairs2.sh n0 n614 $c | grep "^both"; done; date -u +%H:%M
