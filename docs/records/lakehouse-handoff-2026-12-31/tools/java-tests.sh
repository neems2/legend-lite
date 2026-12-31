#!/bin/bash
# core's Java tests without Bazel, for the loop while writing. At the root of a checkout or worktree:
#   java-tests.sh build                                  about a minute; again after any change to a .java file
#   java-tests.sh run com.legend.planner.KeptBaseTest    seconds; several classes, or class#method, with their packages
# Bazel must have built a core test once in this container (bazel build //core:core_tests_planner //core:core_tests_exec): the jars, the
# JDK and DuckDB's library are the ones it fetched. OUTPUT_BASE names that output base where the checkout is another worktree.
# It is javac and JUnit alone: NullAway, the guards and the format check run in Bazel and in CI. Not while Bazel builds the native image: both
# want the memory. A test that starts its own Postgres refuses root here: run those by Bazel (docs/CLOUD_SESSIONS.md, "Root").
set -u; what=${1:?build or run}; shift
OB=${OUTPUT_BASE:-$(bazel info output_base 2> /dev/null)}; BIN=$OB/execroot/_main/bazel-out/k8-fastbuild/bin
O=${JAVA_TESTS_OUT:-/tmp/legend-lite-java-tests/$(pwd | sha256sum | cut -c1-8)}; JB=$(ls -d "$OB"/external/rules_java++toolchains+remotejdk25_linux/bin)
if [ "$what" = build ]; then
  rm -rf "$O"; mkdir -p "$O/classes"
  { find -L "$OB"/external/+product_jars+* "$OB"/external/rules_jvm_external++maven+* -name '*.jar' | grep -v 'h2_engine'
    find -L "$BIN/external" -name 'librunfiles.jar' -o -name 'runfiles.jar' | head -n 1; } | sort | paste -sd: > "$O/jars"
  cat > "$O/RunTests.java" <<'J'
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.launcher.core.*;
import org.junit.platform.launcher.listeners.*;
public class RunTests { public static void main(String[] names) {
  var asked = LauncherDiscoveryRequestBuilder.request();
  for (String n : names) asked.selectors(n.contains("#") ? DiscoverySelectors.selectMethod(n) : DiscoverySelectors.selectClass(n));
  var heard = new SummaryGeneratingListener(); LauncherFactory.create().execute(asked.build(), heard); var s = heard.getSummary();
  for (var f : s.getFailures()) { String m = String.valueOf(f.getException());
    System.out.println("FAIL " + f.getTestIdentifier().getLegacyReportingName() + " :: " + f.getTestIdentifier().getDisplayName() + "\n   " + m.substring(0, Math.min(m.length(), 9000)));
    for (var e : f.getException().getStackTrace()) if (e.getClassName().startsWith("com.legend")) { System.out.println("      at " + e); break; } }
  System.out.println("RAN " + s.getTestsStartedCount() + " passed " + s.getTestsSucceededCount() + " failed " + s.getTestsFailedCount() + " skipped " + s.getTestsSkippedCount());
  System.exit(s.getTestsFailedCount() > 0 || s.getTestsStartedCount() == 0 ? 1 : 0); } }
J
  # the few tests left out stand on classes that Bazel alone generates (the planted boundary)
  { echo -cp; cat "$O/jars"; find core/src/main/java base/src/main/java json/src/main/java duckdb/src/main/java arrow_ipc/src/main/java testing/src/main/java core/src/main/jetty -name '*.java'
    grep -rL --include=*.java '\bBoundary\b\|PlantedBoundary\|class OneEditionFinishLineTest\|class BoundaryLiteExportsTest\|class EditionReadsLedgerTest\|class MongoDbPlanTest\|class DoorInputsRegistryTest' core/src/test/java
    echo "$O/RunTests.java"; } > "$O/args"
  "$JB/javac" -J-Xmx2500m -proc:none -nowarn -Xmaxerrs 200 -d "$O/classes" "@$O/args" > "$O/javac.txt" 2>&1; e=$?
  grep 'error:' "$O/javac.txt" | head -n 40; echo "javac exit $e, all it said: $O/javac.txt"; exit $e
fi
lib=$(ls "$BIN"/duckdb/libduckdb_java.so_* | head -n 1)
{ echo -cp; echo "$O/classes:core/src/main/resources:core/src/test/resources:base/src/main/resources:duckdb/src/main/resources:$(cat "$O/jars")"; } > "$O/run"
"$JB/java" -Xmx3g --enable-native-access=ALL-UNNAMED "-Dlegend.duckdb.library=$lib" "@$O/run" RunTests "$@" 2>&1 | grep -v '^WARNING\|SLF4J'; exit "${PIPESTATUS[0]}"
