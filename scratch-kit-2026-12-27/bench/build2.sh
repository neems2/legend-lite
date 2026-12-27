#!/usr/bin/env bash
# The builds that time 628 alone and 662: the JVM's classes and the browser's modules; the main tree is put back on its branch at the end.
cd /home/user/legend-lite; export PATH=/root/.local/bin:$PATH; S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench
one() { # name commit target kind
  git checkout -q --detach $2 || exit 1
  bazel build --jobs=3 //wasm:$3 2>&1 | grep "ERROR\|error:" | head -3
  mkdir -p $S/chrome/$1/$4; cp -rL bazel-bin/wasm/$3/. $S/chrome/$1/$4/; chmod -R u+w $S/chrome/$1; echo "$1 $4 $(stat -c %s $S/chrome/$1/$4/classes.wasm) $(date +%H:%M)"; }
one p628 d0dae08dd7 planner_dir lite
one p662 ed9099f417 engine_planner_dir engine
one p662 ed9099f417 planner_dir lite
git checkout -q claude/resolved-at-load-1798230000; git log --oneline -1; git status --short | grep -v "^??"
bazel shutdown
$B/jvmbuild.sh p628 d0dae08dd7; $B/jvmbuild.sh p662 ed9099f417; echo built
