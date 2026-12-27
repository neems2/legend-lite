#!/usr/bin/env bash
# the guard step against 707: four cells in Chromium, then four on the JVM
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
o=/tmp/claude-0/s/042001204567/scratchpad/s6/bench/headguard.txt; : > $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh views guard /tmp/claude-0/s/042001204567/scratchpad/s6/bench/projects.json json 4 24 engine >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh views guard /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.json json 4 24 engine >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh views guard /tmp/claude-0/s/042001204567/scratchpad/big/model.pure lite 3 16 lite >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh views guard /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.pure lite 3 16 lite >> $o
HOSTS=jvm OUT=/tmp/claude-0/s/042001204567/scratchpad/s6/bench/aloneguard.txt /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone.sh 1 6 views guard
python3 /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone.py /tmp/claude-0/s/042001204567/scratchpad/s6/bench/aloneguard.txt views guard >> $o
echo done >> $o
