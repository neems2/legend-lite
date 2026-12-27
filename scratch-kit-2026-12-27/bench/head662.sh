#!/usr/bin/env bash
# 662's head against main (633's landing): four cells in Chromium, then four on the JVM
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
o=/tmp/claude-0/s/042001204567/scratchpad/s6/bench/head662.txt; : > $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh p633e p662e /tmp/claude-0/s/042001204567/scratchpad/s6/bench/projects.json json 4 24 engine >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh p633e p662e /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.json json 4 24 engine >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh p633e p662e /tmp/claude-0/s/042001204567/scratchpad/big/model.pure lite 3 16 lite >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh p633e p662e /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.pure lite 3 16 lite >> $o
HOSTS=jvm OUT=/tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone662e.txt /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone.sh 1 6 p633e p662e
python3 /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone.py /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone662e.txt p633e p662e >> $o
echo done >> $o
