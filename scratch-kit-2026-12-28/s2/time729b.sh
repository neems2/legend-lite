B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; o=$B/perf-m729-h729
HOSTS=jvm DOORS="json lite" MODELS="trading" OUT=$o/jvm2.txt $B/alone.sh 1 16 m729 h729; python3 $B/alone.py $o/jvm2.txt m729 h729
$B/pairs.sh m729 h729 $B/trading.json json 5 12 engine; $B/pairs.sh m729 h729 $B/trading.pure lite 5 12 lite; date -u +%H:%M
