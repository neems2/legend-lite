#!/usr/bin/env bash
# The browser modules the table needs; the main tree is put back on its branch at the end.
cd /home/user/legend-lite; export PATH=/root/.local/bin:$PATH; S=/tmp/claude-0/s/042001204567/scratchpad/s6
one() { # name commit target kind
  git checkout -q --detach $2 || exit 1
  bazel build --jobs=4 //wasm:$3 2>&1 | grep "ERROR\|error:" | head -3
  mkdir -p $S/chrome/$1/$4; cp -rL bazel-bin/wasm/$3/. $S/chrome/$1/$4/; chmod -R u+w $S/chrome/$1; echo "$1 $4 $(stat -c %s $S/chrome/$1/$4/classes.wasm) $(date +%H:%M)"; }
one main4 34f8806fb8 planner_dir lite
one start b2525b6d74 planner_dir lite
one start b2525b6d74 engine_planner_dir engine
git checkout -q --detach 37ca487dd0; sed -i 's/tool.setObfuscated(true)/tool.setObfuscated(false)/' tools/teavm/TeaVmCompile.java
bazel build --jobs=4 //wasm:planner_dir 2>&1 | grep "ERROR\|error:" | head -3
mkdir -p $S/chrome/p633b/named-lite; cp -rL bazel-bin/wasm/planner_dir/. $S/chrome/p633b/named-lite/; chmod -R u+w $S/chrome/p633b/named-lite; echo "p633b named-lite $(stat -c %s $S/chrome/p633b/named-lite/classes.wasm)"
git checkout -q -- tools/teavm/TeaVmCompile.java; git checkout -q claude/resolved-at-load-1798230000; git log --oneline -1; git status --short | grep -v "^??"
bazel shutdown; echo done
