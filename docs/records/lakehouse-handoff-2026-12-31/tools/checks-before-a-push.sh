#!/bin/bash
# The checks near this work, before a push. At the root of a checkout or worktree:
#   checks-before-a-push.sh            runs every line of checks-before-a-push.txt that this checkout has (a lower step lacks the later ones)
#   checks-before-a-push.sh teams      only those with `teams` in their name
#   LIST=1 checks-before-a-push.sh     says which they are, and runs nothing
# CI runs everything. This finds, in minutes, what CI would tell in an hour.
set -u; here=$(cd "$(dirname "$0")" && pwd); list=$(grep -- "${1:-/}" "$here/checks-before-a-push.txt") || { echo "nothing of the list is named so"; exit 2; }
one=$(echo "$list" | grep -v ':all$'); have=$(echo "$list" | grep ':all$')
[ -n "$one" ] && have="$have $(bazel query --keep_going --noshow_progress "set($(echo "$one" | tr '\n' ' '))" 2> /dev/null)"
have=$(echo $have); [ -n "$have" ] || { echo "this checkout has none of them"; exit 2; }
[ -n "${LIST:-}" ] && { echo "$have" | tr ' ' '\n'; exit 0; }
exec bazel test $have
