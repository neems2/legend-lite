export ASK=/tmp/claude-0/s/727355092056/scratchpad/ask-lite
T=580 bash /home/user/legend-lite/docs/records/parity-program-2026-12-23/model-to-model/ask/ask.sh $1 $2 $3 2>&1 | tr -d '\000' | sed 's/ at \[.*//' | cut -c1-${W:-700}
