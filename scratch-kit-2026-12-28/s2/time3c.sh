S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; read M A T2 T3 < $S/s2/chain.txt; read x x B6 x < $S/s2/three.txt
($B/jvmbuild.sh j0 $M & $B/jvmbuild.sh j612 $B6 & wait); $B/jvmbuild.sh jall $T3
$S/plancount/cells.sh j0 j612 jall > /dev/null 2>&1; for x in j612 jall; do echo "== $x"; python3 $S/s2/tot.py j0 $x; done; date -u +%H:%M
$B/beside.sh j0 jall $S/s2/beside-all.txt json:projects:20 json:trading:20; python3 $B/beside.py $S/s2/beside-all.txt; date -u +%H:%M
