#!/usr/bin/env bash
# 707's head against main (662's landing): four cells in Chromium, then four on the JVM
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
o=/tmp/claude-0/s/042001204567/scratchpad/s6/bench/headviews.txt; : > $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh m662 views /tmp/claude-0/s/042001204567/scratchpad/s6/bench/projects.json json 4 24 engine >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh m662 views /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.json json 4 24 engine >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh m662 views /tmp/claude-0/s/042001204567/scratchpad/big/model.pure lite 3 16 lite >> $o
/tmp/claude-0/s/042001204567/scratchpad/s6/bench/pairs.sh m662 views /tmp/claude-0/s/042001204567/scratchpad/s6/bench/trading.pure lite 3 16 lite >> $o
HOSTS=jvm OUT=/tmp/claude-0/s/042001204567/scratchpad/s6/bench/aloneviews.txt /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone.sh 1 6 m662 views
python3 /tmp/claude-0/s/042001204567/scratchpad/s6/bench/alone.py /tmp/claude-0/s/042001204567/scratchpad/s6/bench/aloneviews.txt m662 views >> $o
echo done >> $o
