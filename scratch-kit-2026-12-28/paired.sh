#!/usr/bin/env bash
# paired.sh <side A> <side B> <door> <model> <pairs>: two builds of /tmp/claude-0/s/042001204567/scratchpad/s6/time in one JVM, one run of each in turn
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
jars=$(ls /tmp/claude-0/s/042001204567/scratchpad/s6/time/jars/*.jar | tr '\n' ':')
side() { echo "/tmp/claude-0/s/042001204567/scratchpad/s6/time/$1/classes:/tmp/claude-0/s/042001204567/scratchpad/s6/time/$1/src/core/src/main/resources:/tmp/claude-0/s/042001204567/scratchpad/s6/time/$1/src/core/src/main/edge:$jars"; }
"/home/user/legend-lite/bazel-bin/core/product_sql_measure.runfiles/rules_java++toolchains+remotejdk25_linux/bin/java" -Xss256m -Xmx6g -Duser.timezone=GMT -cp /tmp/claude-0/s/042001204567/scratchpad/s6/paired Paired "$(side $1)" "$(side $2)" /tmp/claude-0/s/042001204567/scratchpad/hand/work/$4.pure $3 $5
