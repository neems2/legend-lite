#!/usr/bin/env bash
B=/tmp/claude-0/s/042001204567/scratchpad/s6/bench; : > $B/inh3.txt
for k in routed plain; do $B/pairj.sh now p633c $B/inh-$k.pure engine 2 100 >> $B/inh3.txt 2>&1; done
for m in projects trading; do $B/pairj.sh now p633c $B/$m.json json 2 40 >> $B/inh3.txt 2>&1; done; echo done >> $B/inh3.txt
