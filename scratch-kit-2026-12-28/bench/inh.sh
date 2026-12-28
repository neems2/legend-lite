#!/usr/bin/env bash
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; : > $B/inh.txt
for k in routed plain; do for p in "pre601 now" "now p628n" "p628n p633c" "pre601 p633c"; do $B/pairj.sh $p $B/inh-$k.pure lite 2 80 >> $B/inh.txt 2>&1; done; done; echo done >> $B/inh.txt
