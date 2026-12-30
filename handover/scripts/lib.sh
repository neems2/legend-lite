#!/bin/bash
# lib.sh <n>: the library built from ll2
cd /home/user/ll2; export PATH=$PATH:/root/.local/bin; S=/tmp/claude-0/s/873238964811/scratchpad
bazel build --jobs=3 //native:compiler > $S/n$1.log 2>&1 && cp -f bazel-bin/native/libcompiler.so $S/lib$1.so; grep -E "error:|Elapsed|completed" $S/n$1.log | tail -5
