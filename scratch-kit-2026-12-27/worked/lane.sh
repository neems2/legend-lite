#!/usr/bin/env bash
# one.sh <classes> <root> <file name>: the worked answers of one file, by hand, on DuckDB
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; r=$2
cp=$c:/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+product_jars+h2/jar/h2-2.5.252.jar:/root/.cache/bazel/_bazel_root/e8817d619d2dbe75028d8b0114f08e2c/external/+product_jars+sqlite_jdbc/jar/sqlite-jdbc-3.53.1.0.jar:$(ls $S/time/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':')$S/fuzz/gap/lib:$S/fuzz/gap/lib/duckdb_jdbc-2.0.1.0.jar; o=$(mktemp -d $S/worked/out.XXXX); mkdir -p $o/src/com/legend/integration
python3 - $r $3 $o <<'PY'
import re,sys
r,f,o=sys.argv[1:]
s=open(r+'/core/src/test/java/com/legend/integration/WorkedAnswersTest.java').read()
s,n=re.subn(r'(FILES = List\.of\()[^;]*;',r'\1"'+f+r'");',s); assert n==1
open(o+'/src/com/legend/integration/WorkedAnswersTest.java','w').write(s)
PY
$J/javac -nowarn -proc:none -cp "$cp" -sourcepath $o/src:$r/core/src/test/java -d $o $S/unit/RunTest.java $o/src/com/legend/integration/WorkedAnswersTest.java 2>&1 | grep -v "^Note" | head -20
$J/java -Xss16m -Xmx1500m --enable-native-access=ALL-UNNAMED -Duser.timezone=GMT $LANE -Dlegend.duckdb.library=$(ls $S/fuzz/gap/lib/libduckdb_java.so_linux_amd64*) -cp "$o:$cp:$r/core/src/main/resources:$r/core/src/main/edge:$r/core/src/test/resources" RunTest com.legend.integration.WorkedAnswersTest 2>&1
rm -rf $o
