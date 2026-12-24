#!/bin/bash
# Spike tool, not for merge. A compile loop without Bazel: the branch's changed core sources and SetsBench, compiled
# over a deploy jar of the core into an overlay directory.
#   experiments/typed-sets/loop.sh <deploy jar> <overlay dir> [javac]
set -e
jar=$1; out=$2; javac=${3:-javac}
cd "$(git rev-parse --show-toplevel)"
files=$( (git diff --name-only origin/main; git ls-files --others --exclude-standard) | grep '^core/src/main/java/.*\.java$' | sort -u)
rm -rf "$out"; mkdir -p "$out"
$javac -nowarn -proc:none -Xmaxerrs 30 -cp "$jar" -d "$out" $files experiments/typed-sets/SetsBench.java
echo "compiled $(echo "$files" | wc -l) files into $out"
