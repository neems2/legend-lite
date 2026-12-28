#!/usr/bin/env bash
# real.sh <a> <b> <model files...>: what differs between two builds' answers of random models, but for how a mapping's record reads
# and the functions now declared with their gap
S=/tmp/claude-0/s/042001204567/scratchpad/s6; cd $S/fuzz; a=$1; b=$2; shift 2
clean() { grep -v "MappingDefinition(qualifiedName\|RAISED NotImplementedException: the [a-z ]*mapping .* is not supported" "$1"; }
for m in "$@"; do diff <(clean $m.$a) <(clean $m.$b) > $m.$a-$b.real; echo "$m: $(grep -c '^[<>]' $m.$a-$b.real) lines really differ, $(grep '^>' $m.$a-$b.real | grep -c '	') of them answers to a query or a function"; done
