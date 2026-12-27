#!/usr/bin/env bash
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; : > $B/inh2.txt
for k in routed plain; do for p in "now p633c" "now p628n" "pre601 now"; do $B/pairj.sh $p $B/inh-$k.pure engine 2 100 >> $B/inh2.txt 2>&1; done; done; echo done >> $B/inh2.txt
