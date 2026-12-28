S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; M=45424d54b5f5e3ce1cf9d710f33dc5b62d600e1d; H=762677db58b9ebebb916ad67e3aa7d616951b0b7; export PATH=/root/.local/bin:$PATH; date -u +%H:%M
($B/jvmbuild.sh m739 $M & $B/jvmbuild.sh s739 $H & wait)
$S/plancount/cells.sh m739 s739 > /dev/null 2>&1; python3 $S/s2/tot.py m739 s739; date -u +%H:%M
$B/plain.sh m739 $M lite engine; $B/plain.sh s739 $H lite engine; cd /home/user/legend-lite; bazel shutdown; git branch --show-current; date -u +%H:%M
$B/beside.sh m739 s739 $S/s2/beside739.txt lite:projects:16 lite:trading:16 json:projects:12 json:trading:12; python3 $B/beside.py $S/s2/beside739.txt; date -u +%H:%M
for c in "$S/../big/model.pure lite 8 12 lite" "$B/trading.pure lite 8 12 lite" "$B/projects.json json 8 12 engine" "$B/trading.json json 8 12 engine"; do $B/pairs2.sh m739 s739 $c | grep "^both"; done; date -u +%H:%M
