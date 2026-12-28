#!/usr/bin/env bash
# anscmp.sh <commit A> <commit B>: one line a comparison of what answers.sh kept
S=/tmp/claude-0/s/042001204567/scratchpad/s6; R=/home/user/legend-lite
a=$S/ans/$(git -C $R rev-parse --short=10 "$1")/answers; b=$S/ans/$(git -C $R rev-parse --short=10 "$2")/answers
for f in $a/*.txt; do n=$(basename $f .txt); if cmp -s $f $b/$n.txt; then echo "IDENTICAL $n ($(wc -l < $f) lines)"; else echo "DIFFERS   $n ($(diff $f $b/$n.txt | grep -c '^[<>]') lines)"; diff $f $b/$n.txt | grep '^[<>]' | head -${3:-4} | cut -c1-${4:-260}; fi; done
