S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench
$B/plain.sh m730 6eeac914d4a97de4f8d7270a6dc7f883fd15d74c lite engine; $B/plain.sh c730 0c6b87e38115332d0dafb9d4effd3b0332cf6d16 lite engine
export PATH=/root/.local/bin:$PATH; cd /home/user/legend-lite; bazel shutdown; git branch --show-current; date -u +%H:%M
$B/beside.sh m730 c730 $S/s2/beside736.txt lite:projects:16 lite:trading:16 json:projects:12 json:trading:12; python3 $B/beside.py $S/s2/beside736.txt; date -u +%H:%M
for c in "$S/../big/model.pure lite 6 12 lite" "$B/trading.pure lite 6 12 lite" "$B/projects.json json 5 12 engine" "$B/trading.json json 5 12 engine"; do $B/pairs2.sh m730 c730 $c | grep "^both"; done; date -u +%H:%M
