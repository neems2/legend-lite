cd /tmp; out=/tmp/claude-0/s/042001204567/scratchpad/s6/mj/chrome.txt; : > $out
cell() { echo "$1: $(bash /tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs2.sh main742 b743 $2 $3 $5 $6 $4 | grep '^both:' | cut -d' ' -f5-)" >> $out; }
cell "lite 600 model joins" /tmp/claude-0/s/042001204567/scratchpad/s6/joins/one-model.pure lite lite 2 8
cell "engine 600 model joins" /tmp/claude-0/s/042001204567/scratchpad/s6/mj/tj/one-model.json json engine 2 8
cell "lite 200x3 model joins" /tmp/claude-0/s/042001204567/scratchpad/s6/joins/three-model.pure lite lite 2 8
cell "engine 200x3 model joins" /tmp/claude-0/s/042001204567/scratchpad/s6/mj/tj/three-model.json json engine 2 8
cell "lite 600 table joins" /tmp/claude-0/s/042001204567/scratchpad/s6/joins/one-table.pure lite lite 2 8
cell "engine 600 table joins" /tmp/claude-0/s/042001204567/scratchpad/s6/mj/tj/one-table.json json engine 2 8
cell "lite 1200 model joins" /tmp/claude-0/s/042001204567/scratchpad/s6/joins/g1200.pure lite lite 2 6
cell "engine 1200 model joins" /tmp/claude-0/s/042001204567/scratchpad/s6/mj/tj/g1200.json json engine 2 6
echo joins-done >> $out
cell "lite projects" /tmp/claude-0/s/042001204567/scratchpad/big/model.pure lite lite 6 12
cell "lite trading" /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.pure lite lite 6 12
cell "engine projects" /tmp/claude-0/s/042001204567/scratchpad/s6/bench/projects.json json engine 6 12
cell "engine trading" /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.json json engine 6 12
echo all-done >> $out
