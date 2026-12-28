#!/usr/bin/env bash
# one.sh <build> <lite|engine> <model> <runs>
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; O=$B/jvm/$1; jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
exec $B/jdk/bin/java -Xmx6g -Xss16m -Duser.timezone=GMT -cp "$O/classes:$O/src/core/src/main/resources:$O/src/core/src/main/edge:$jars" OneCheck $2 $3 $4
