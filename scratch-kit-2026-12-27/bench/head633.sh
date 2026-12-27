#!/usr/bin/env bash
# 633's head against main (628's): four cells in Chromium, then four on the JVM
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
o=/tmp/claude-0/s/042001204567/scratchpad/s6/bench/head633.txt; : > $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh p628n p633e /tmp/claude-0/s/042001204567/scratchpad/s6/bench/projects.json json 4 24 engine >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh p628n p633e /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.json json 4 24 engine >> $o
HOSTS=jvm OUT=/tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone633e.txt /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone.sh 1 4 main628 p633e
python3 /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone.py /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone633e.txt main628 p633e >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh p628n p633e /tmp/claude-0/s/042001204567/scratchpad/big/model.pure lite 3 16 lite >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh p628n p633e /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.pure lite 3 16 lite >> $o
echo done >> $o
