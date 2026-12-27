#!/usr/bin/env bash
# more2.sh <out> <first> <last> <door> <model name> <builds..>: more JVM rounds of one cell, into <out>, once the head's timing has ended
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; o=$1; a=$2; z=$3; d=$4; m=$5; shift 5; bs=("$@"); n=${#bs[@]}; f=$B/$m.json
while pgrep -f head633.sh > /dev/null; do sleep 2; done; cd /tmp
for r in $(seq $a $z); do for i in $(seq 0 $((n-1))); do b=${bs[$(((i+r)%n))]}; echo "jvm $b $d $m $r $($B/one.sh $b $d $f 60 2>&1 | tail -1 | cut -c1-70)" >> $o; done; done
echo done >> $o.end
