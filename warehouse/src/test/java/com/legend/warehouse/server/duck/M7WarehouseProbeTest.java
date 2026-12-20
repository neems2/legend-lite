package com.legend.warehouse.server.duck;

import static org.junit.jupiter.api.Assertions.fail;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * PROBE (never merged): Windows' warehouse crash (M7) in one round. The suite as Bazel runs it, in a JVM of its own
 * under cdb, so the crash prints its native stack and the thread's stack limits; then the crashing class beside each
 * class that ran before it, each pair in a JVM of its own, to name the class that leaves what the crash needs.
 */
class M7WarehouseProbeTest {

    static final String P = "com.legend.warehouse.";
    // the classes that ran before the crash, in the crashing JVM's order (Windows run of 2026-12-20, 16:58)
    static final List<String> BEFORE = List.of("WarehouseCorsTest", "WarehouseServerTest", "WarehouseJdbcTest",
            "server.AppModeTest", "WarehouseArrowTest", "server.PostgresCatalogTest", "server.duck.DuckLibraryTest",
            "WarehouseJdbcJsonTest", "WarehouseImportFolderTest");
    static final String CRASH = "WarehouseEntitlementsTest";
    static final List<String> SUITE = List.of("--select-package=com.legend.warehouse",
            "--exclude-classname=.*\\.WarehousePostgresLiveTest", "--exclude-classname=.*\\.M7WarehouseProbe.*");

    @Test
    void probe() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        List<String> jvm = ManagementFactory.getRuntimeMXBean().getInputArguments();
        String cp = System.getProperty("java.class.path");
        Path work = Files.createTempDirectory("m7");
        say("java " + java + "\njvm " + jvm + "\ncp " + cp);
        Path cdb = null;
        for (String c : List.of("C:\\Program Files (x86)\\Windows Kits\\10\\Debuggers\\x64\\cdb.exe",
                "C:\\Program Files\\Windows Kits\\10\\Debuggers\\x64\\cdb.exe")) {
            if (Files.exists(Path.of(c))) {
                cdb = Path.of(c);
                break;
            }
        }
        say("cdb " + cdb);

        // 1. the suite under cdb: the C++ exception's second chance, or the unwinder's bad stack, prints the stack
        if (cdb != null) {
            Path script = work.resolve("m7.cdb");
            Files.writeString(script, String.join("\n",
                    ".symfix",
                    // the JVM's own exceptions (polls, null checks, stack banging) pass silently; an exception a
                    // debugger alone raises (a closed bad handle) is handled as if never raised
                    "sxi av", "sxi sov", "sxi gp", "sxi ii", "sxi dz", "sxe -c \"gh\" ch",
                    "sxd -c2 \".echo M7 SECOND CHANCE; .lastevent; r; !teb; kn 150; .exr -1; lm; ~*kn 12; q\" eh",
                    "sxe -c \".echo M7 BAD STACK; .lastevent; r; !teb; kn 150; .exr -1; lm; ~*kn 12; q\" c0000028",
                    "sxe -c \".echo M7 STATUS c0000409; .lastevent; r; !teb; kn 150; q\" c0000409",
                    "g", ""));
            // -hd: no debug heap, so the heap is laid out as without a debugger
            List<String> cmd = new ArrayList<>(List.of(cdb.toString(), "-G", "-hd", "-cf", script.toString(), java));
            cmd.addAll(child(jvm, cp, SUITE));
            run("suite under cdb", cmd, 900, true);
        }
        // 2. the suite with no debugger, in a JVM of its own: the crash outside Bazel's own JVM
        run("suite", javaCmd(java, jvm, cp, SUITE), 600, false);

        // 3. the crashing class alone, beside each earlier one, then the halves and the whole list
        Map<String, List<String>> cases = new LinkedHashMap<>();
        cases.put("alone", List.of(CRASH));
        for (String b : BEFORE) {
            cases.put(b, List.of(b, CRASH));
        }
        List<String> first = new ArrayList<>(BEFORE.subList(0, 5));
        first.add(CRASH);
        cases.put("first five", first);
        List<String> last = new ArrayList<>(BEFORE.subList(5, BEFORE.size()));
        last.add(CRASH);
        cases.put("last four", last);
        List<String> all = new ArrayList<>(BEFORE);
        all.add(CRASH);
        cases.put("all, by class", all);
        for (var e : cases.entrySet()) {
            List<String> select = e.getValue().stream().map(c -> "--select-class=" + P + c).toList();
            run(e.getKey(), javaCmd(java, jvm, cp, select), 300, false);
        }
        fail("M7 probe (never merged): the results are printed above");
    }

    static List<String> javaCmd(String java, List<String> jvm, String cp, List<String> select) {
        List<String> cmd = new ArrayList<>(List.of(java));
        cmd.addAll(child(jvm, cp, select));
        return cmd;
    }

    static List<String> child(List<String> jvm, String cp, List<String> select) {
        List<String> cmd = new ArrayList<>(jvm);
        cmd.addAll(List.of("-cp", cp, "com.legend.tools.junit.JUnitMain"));
        cmd.addAll(select);
        return cmd;
    }

    static void run(String name, List<String> cmd, int seconds, boolean whole) throws Exception {
        ProcessBuilder pb = new ProcessBuilder(cmd).redirectErrorStream(true);
        // the child is no Bazel test: it writes no test.xml and touches none of the parent's protocol files
        for (String v : List.of("TEST_PREMATURE_EXIT_FILE", "XML_OUTPUT_FILE", "TESTBRIDGE_TEST_ONLY",
                "TEST_TOTAL_SHARDS", "TEST_SHARD_INDEX", "TEST_SHARD_STATUS_FILE")) {
            pb.environment().remove(v);
        }
        long t0 = System.nanoTime();
        Process p = pb.start();
        p.getOutputStream().close();
        Path out = Files.createTempFile("m7-out", ".txt");
        Thread pump = new Thread(() -> {
            try (var in = p.getInputStream()) {
                Files.copy(in, out, java.nio.file.StandardCopyOption.REPLACE_EXISTING);
            } catch (Exception ignored) {
                // the probe prints what it has
            }
        });
        pump.start();
        boolean done = p.waitFor(seconds, TimeUnit.SECONDS);
        if (!done) {
            p.descendants().forEach(ProcessHandle::destroyForcibly);
            p.destroyForcibly();
            p.waitFor();
        }
        pump.join(10_000);
        int code = p.exitValue();
        long ms = (System.nanoTime() - t0) / 1_000_000;
        List<String> lines = Files.readAllLines(out, StandardCharsets.UTF_8);
        StringBuilder s = new StringBuilder("== M7 CASE " + name + ": exit " + code + " (0x" + Integer.toHexString(code)
                + ")" + (done ? "" : " TIMED OUT") + " in " + ms + " ms, " + lines.size() + " lines\n");
        // the last test each class started, and the counts
        String lastStart = null;
        for (String l : lines) {
            if (l.contains("[probe]") && l.contains(" start ")) {
                lastStart = l;
            }
            if (l.contains("tests successful") || l.contains("tests failed") || l.contains("tests found")) {
                s.append("   ").append(l.strip()).append('\n');
            }
        }
        s.append("   last start: ").append(lastStart).append('\n');
        int from = whole ? Math.max(0, firstMarker(lines) - 40) : Math.max(0, lines.size() - 25);
        if (whole && firstMarker(lines) < 0) {
            from = Math.max(0, lines.size() - 200);
        }
        for (String l : lines.subList(from, lines.size())) {
            s.append("   | ").append(l).append('\n');
        }
        say(s.toString());
    }

    static int firstMarker(List<String> lines) {
        for (int i = 0; i < lines.size(); i++) {
            if (lines.get(i).contains("M7 SECOND CHANCE") || lines.get(i).contains("M7 BAD STACK")
                    || lines.get(i).contains("M7 STATUS")) {
                return i;
            }
        }
        return -1;
    }

    static void say(String s) {
        System.out.println(s);
        System.out.flush();
    }
}
