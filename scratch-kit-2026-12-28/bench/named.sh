#!/usr/bin/env bash
# named.sh <name> [engine|lite]: the browser module of the main tree as it is, with its functions' names, in chrome/<name>/named (or named-lite)
cd /home/user/legend-lite; export PATH=/root/.local/bin:$PATH; S=/tmp/claude-0/s/042001204567/scratchpad/s6; k=${2:-engine}
t=engine_planner_dir; d=named; [ $k = lite ] && { t=planner_dir; d=named-lite; }
sed -i 's/tool.setObfuscated(true)/tool.setObfuscated(false)/' tools/teavm/TeaVmCompile.java
bazel build --jobs=3 //wasm:$t 2>&1 | grep "ERROR\|error:" | head -5
mkdir -p $S/chrome/$1/$d; cp -rL bazel-bin/wasm/$t/. $S/chrome/$1/$d/; chmod -R u+w $S/chrome/$1
git checkout -q -- tools/teavm/TeaVmCompile.java; echo "$1 $d $(stat -c %s $S/chrome/$1/$d/classes.wasm) $(date +%H:%M)"
