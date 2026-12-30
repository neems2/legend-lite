cd /tmp/claude-0/s/062577429011/scratchpad/dates
one() { for p in $4; do [ $p = probe.py ] || cp $3/keep.duckdb $3/t.duckdb; sh run.sh $1 $2 $3 $p; [ $p = probe.py ] && cp $3/t.duckdb $3/keep.duckdb; done; }
one libs1c.so /home/user/step1 s1c "probe.py probe2.py probe3.py probe4.py probe5.py probe6.py probe7.py probe8.py probe10.py probe11.py" 2>&1 | tail -20
