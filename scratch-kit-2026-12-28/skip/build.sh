#!/usr/bin/env bash
# compiles the copy that can leave a part of a check out
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; B=$S/bench; O=$S/skip; J=$B/jdk/bin; jars=$(ls $S/time/jars/*.jar | tr '\n' ':')
rm -rf $O/classes $O/ask; mkdir -p $O/classes $O/ask $B/many/classes
(cd $O/src && find . -name '*.java' > ../sources && $J/javac -nowarn -proc:none -Xmaxerrs 50 -cp "$jars" -d ../classes @../sources 2>&1 | grep -v "^Note" | head -20)
$J/javac -nowarn -proc:none -cp "$O/classes:$jars" -d $O/classes $B/OneCheck.java 2>&1 | head -5
$J/javac -nowarn -proc:none -cp "$O/classes:$jars" -d $O/ask $B/turns/Ask.java 2>&1 | head -5
$J/javac -nowarn -proc:none -d $B/many/classes $B/many/Many.java 2>&1 | head -5
echo "classes $(find $O/classes -name '*.class' | wc -l)"
