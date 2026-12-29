#!/usr/bin/env bash
# guards.sh <classes> <root> [test fqn...]: core's source-reading guard tests by hand (no Bazel)
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS TEST_SRCDIR
S=/tmp/claude-0/s/042001204567/scratchpad/s6; J=$S/bench/jdk/bin; c=$1; r=$2; shift 2
t=${@:-$(cat $S/unit/guards.txt)}
w=$(mktemp -d $S/unit/guards.XXXX); ln -s $r $w/_main; mkdir $w/o
git -C $r ls-files core/src json/src python/legend_lite spec/src pct/src datacube/src test-runner compatibility gates tools | sed 's|^|_main/|' > $w/list
cp=$c:$(ls $S/time/jars/*.jar $S/unit/lib/*.jar | tr '\n' ':')
$J/javac -nowarn -proc:none -cp "$cp" -sourcepath $r/core/src/test/java -d $w/o $S/unit/RunTest.java $(for x in $t; do echo $r/core/src/test/java/$(echo $x | tr . /).java; done) 2>&1 | grep -v "^Note" | head -20
mkdir $w/outs; (cd $c && $J/jar cf $w/core.jar .); echo $w/core.jar > $w/jars; export TEST_UNDECLARED_OUTPUTS_DIR=$w/outs; cd $w && $J/java -Xss16m -Xmx1500m -Duser.timezone=GMT -Dlegend.product.jars=$w/jars -Dlegend.sources=$w/list -Dcore.literal_unroll=_main/core/src/main/java/com/legend/compiler/spec/LiteralUnroll.java -Dcore.build_file=_main/core/BUILD.bazel -Dcore.edge_tests_bzl=_main/core/edge_tests.bzl -Dcore.gates_build_file=_main/gates/BUILD.bazel -cp "$w/o:$cp:$r/core/src/main/resources:$r/core/src/main/edge:$r/core/src/test/resources" RunTest $t 2>&1
cd $S && rm -rf $w
