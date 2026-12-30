S=/tmp/claude-0/s/873238964811/scratchpad
export LEGENDLITE_PCT_CLOUD_PROPERTIES=$HOME/.legendlite/cloud-pct.properties T=history_loads_snowflake_test C=com.legend.exec.HistoryLoadsSnowflakeTest
LOG=mus0 $S/jt2.sh 'NoSuchTestAtAll' > /dev/null 2>&1
export NOCOMPILE=1
run() { for k in "$@"; do LOG=mus_${IN_TURN:-0}_$k $S/jt2.sh "MadeUp#$k\$" > $S/mus_${IN_TURN:-0}_$k.txt 2>&1; done; }
run changes added & run allThereIs changesByDay & run allOfAPart allOfADay & run changesByDayJoined allOfADayJoined & wait
export IN_TURN=1
run changes added & run allThereIs changesByDay & run allOfAPart allOfADay & run changesByDayJoined allOfADayJoined & wait
for f in $S/mus_?_*.txt; do echo "== $(basename $f)"; cut -c1-500 $f | head -12; done
