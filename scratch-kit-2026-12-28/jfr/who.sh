#!/usr/bin/env bash
# who.sh <out> <method>: the callers of a method inside the writing of functions, by the 6 frames above it
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS; S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; mkdir -p $S/jfr/w; [ $S/jfr/w/Who.class -nt $S/jfr/Who.java ] || $B/jdk/bin/javac -nowarn -d $S/jfr/w $S/jfr/Who.java; $B/jdk/bin/java -cp $S/jfr/w Who $S/jfr/$1.jfr "$2" ${3:-6} ${4:-12}
