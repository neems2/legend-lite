package com.legend.warehouse.server.duck;

import static org.junit.jupiter.api.Assertions.fail;

import java.lang.management.ManagementFactory;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;

/**
 * PROBE (never merged): Windows' warehouse crash (M7), round 2. Round 1 found the second chance's exception flags 0x89:
 * EXCEPTION_STACK_INVALID, the dispatcher finding the stack pointer below the TEB's StackLimit. This round logs, at
 * every C++ throw and guard page, the thread's stack pointer against its TEB limits, and at the crash the pages
 * between; then the crash without each earlier class, and the suite with the JIT off, C1 alone and bigger stacks.
 */
class M7WarehouseProbeTest {

    static final String P = "com.legend.warehouse.";
    static final List<String> BEFORE = List.of("WarehouseCorsTest", "WarehouseServerTest", "WarehouseJdbcTest",
            "server.AppModeTest", "WarehouseArrowTest", "server.PostgresCatalogTest", "server.duck.DuckLibraryTest",
            "WarehouseJdbcJsonTest", "WarehouseImportFolderTest");
    static final String CRASH = "WarehouseEntitlementsTest";
    static final List<String> SUITE = List.of("--select-package=com.legend.warehouse",
            "--exclude-classname=.*\\.WarehousePostgresLiveTest", "--exclude-classname=.*\\.M7WarehouseProbe.*");
    static final String LIMITS = ".printf \\\"tid=%x rsp=%p limit=%p base=%p dealloc=%p guarantee=%x\\\\n\\\", @$tid,"
            + " @rsp, poi(@$teb+0x10), poi(@$teb+0x8), poi(@$teb+0x1478), dwo(@$teb+0x1748)";
    static final String DUMP = ".echo M7 DUMP; .lastevent; r; " + LIMITS + "; !vprot @rsp; !vprot poi(@$teb+0x10);"
            + " !vprot poi(@$teb+0x10)-0x1000; !vprot poi(@$teb+0x10)-0x2000; !vprot poi(@$teb+0x10)-0x3000;"
            + " !vprot poi(@$teb+0x10)-0x4000; !vprot poi(@$teb+0x1478); !teb; kn 60; .exr -1; q";

    @Test
    void probe() throws Exception {
        String java = ProcessHandle.current().info().command().orElseThrow();
        List<String> jvm = ManagementFactory.getRuntimeMXBean().getInputArguments();
        String cp = System.getProperty("java.class.path");
        Path work = Files.createTempDirectory("m7");
        say("java " + java + "\njvm " + jvm);
        Path cdb = null;
        for (String c : List.of("C:\\Program Files (x86)\\Windows Kits\\10\\Debuggers\\x64\\cdb.exe",
                "C:\\Program Files\\Windows Kits\\10\\Debuggers\\x64\\cdb.exe")) {
            if (Files.exists(Path.of(c))) {
                cdb = Path.of(c);
                break;
            }
        }
        say("cdb " + cdb);

        // the suspected cause: compiled Java entered from native code (the identity function's upcalls) bangs the
        // stack below Windows' guard page; HotSpot then commits the pages itself and the TEB's limit stays behind.
        // The check: the same runs with every thread's stack touched at its start (the guard page walked down in
        // order), against controls in the same job
        List<String> all = new ArrayList<>(BEFORE);
        all.add(CRASH);
        List<String> select = all.stream().map(c -> "--select-class=" + P + c).toList();
        List<String> pre = List.of("-XX:+UnlockDiagnosticVMOptions", "-XX:+AlwaysPreTouchStacks");
        run("all (control)", javaCmd(java, jvm, List.of(), cp, select), 300, false);
        run("all, stacks pretouched", javaCmd(java, jvm, pre, cp, select), 300, false);
        run("suite (control)", javaCmd(java, jvm, List.of(), cp, SUITE), 300, false);
        run("suite, stacks pretouched", javaCmd(java, jvm, pre, cp, SUITE), 300, false);
        run("all, stacks pretouched, again", javaCmd(java, jvm, pre, cp, select), 300, false);
        run("all (control), again", javaCmd(java, jvm, List.of(), cp, select), 300, false);
        run("suite, stacks pretouched, again", javaCmd(java, jvm, pre, cp, SUITE), 300, false);
        fail("M7 probe (never merged): the results are printed above");
    }

    static List<String> javaCmd(String java, List<String> jvm, List<String> extra, String cp, List<String> select) {
        List<String> cmd = new ArrayList<>(List.of(java));
        cmd.addAll(extra);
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
        for (String v : List.of("TEST_PREMATURE_EXIT_FILE", "XML_OUTPUT_FILE", "TESTBRIDGE_TEST_ONLY",
                "TEST_TOTAL_SHARDS", "TEST_SHARD_INDEX", "TEST_SHARD_STATUS_FILE")) {
            pb.environment().remove(v);
        }
        long t0 = System.nanoTime();
        Process p = pb.start();
        p.getOutputStream().close();
        String outs = System.getenv("TEST_UNDECLARED_OUTPUTS_DIR");
        Path out = outs == null ? Files.createTempFile("m7-out", ".txt")
                : Path.of(outs).resolve("m7-" + name.replaceAll("[^A-Za-z0-9]+", "_") + ".txt");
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
        List<String> lines = Files.readAllLines(out, StandardCharsets.ISO_8859_1);
        StringBuilder s = new StringBuilder("== M7 CASE " + name + ": exit " + code + " (0x" + Integer.toHexString(code)
                + ")" + (done ? "" : " TIMED OUT") + " in " + ms + " ms, " + lines.size() + " lines\n");
        String lastStart = null;
        int ehs = 0;
        for (String l : lines) {
            if (l.contains("[probe]") && l.contains(" start ")) {
                lastStart = l;
            }
            if (l.contains("M7 EH")) {
                ehs++;
            }
            if (l.contains("tests successful") || l.contains("tests failed") || l.contains("tests found")) {
                s.append("   ").append(l.strip()).append('\n');
            }
        }
        s.append("   last start: ").append(lastStart).append("\n   M7 EH lines: ").append(ehs).append('\n');
        if (whole) {
            // from the crashing test's start (or 300 lines back) to the end
            int from = Math.max(0, lines.size() - 300);
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).contains("start") && lines.get(i).contains("ownersLoadFromTheImportDirectoryOnly")) {
                    from = Math.max(0, i - 5);
                }
            }
            for (String l : lines.subList(from, Math.min(lines.size(), from + 900))) {
                s.append("   | ").append(l).append('\n');
            }
        } else {
            for (String l : lines.subList(Math.max(0, lines.size() - 12), lines.size())) {
                s.append("   | ").append(l).append('\n');
            }
        }
        say(s.toString());
    }

    static void say(String s) {
        System.out.println(s);
        System.out.flush();
    }
}
