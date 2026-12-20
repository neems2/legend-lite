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
 * PROBE (never merged): Windows' warehouse crash (M7), round 4: every access violation inside a thread's own
 * stack logged (who touched below the guard page), and at the crash every thread's stack regions. Round 2: Round 1 found the second chance's exception flags 0x89:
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
    static final String DUMP = ".echo M7 DUMP; .lastevent; r; " + LIMITS + "; !address -f:Stack; kn 60; .exr -1; q";
    /** An access violation inside the faulting thread's own stack: logged with the instruction and the frames. */
    static final String STACK_AV = "sxe -c \".if ((@$exr_param1 >= poi(@$teb+0x1478)) & (@$exr_param1 < poi(@$teb+0x8)))"
            + " { .echo M7 STACKAV; " + LIMITS + "; .printf \\\"addr=%p rip=%p\\\\n\\\", @$exr_param1, @rip;"
            + " u @rip L1; kn 14 }; gn\" av";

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

        // 1. the suite under cdb: every C++ throw and guard page logged with the thread's limits, the crash dumped
        if (cdb != null) {
            Path script = work.resolve("m7.cdb");
            String eh = "sxd -c2 \"" + DUMP + "\" eh";
            Files.writeString(script, String.join("\n",
                    ".symfix",
                    STACK_AV, "sxi ii", "sxi dz", "sxe -c \"gh\" ch",
                    "sxe -c \".echo M7 GP; " + LIMITS + "; .printf \\\"addr=%p\\\\n\\\", @$exr_param1; kn 10; gn\" gp",
                    "sxe -c \".echo M7 SOV; " + LIMITS + "; kn 10; gn\" sov",
                    eh,
                    "sxe -c \"" + DUMP + "\" c0000028",
                    "sxe -c \"" + DUMP + "\" c0000409",
                    "g", ""));
            say("script:\n" + Files.readString(script));
            List<String> cmd = new ArrayList<>(List.of(cdb.toString(), "-G", "-hd", "-cf", script.toString(), java));
            cmd.addAll(child(jvm, cp, SUITE));
            run("suite under cdb", cmd, 900, true);
        }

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
        // every stack access violation, with the test running when it came (the first 80)
        String during = null;
        int avs = 0;
        for (int i = 0; i < lines.size(); i++) {
            String l = lines.get(i);
            if (l.contains("[probe]") && l.contains(" start ")) {
                during = l;
            }
            if (l.contains("M7 STACKAV")) {
                avs++;
                if (avs <= 80) {
                    s.append("   AV#").append(avs).append(" during ").append(during).append('\n');
                    for (String a : lines.subList(i + 1, Math.min(lines.size(), i + 24))) {
                        if (a.contains("M7 STACKAV") || a.contains("[probe]")) break;
                        s.append("   av| ").append(a).append('\n');
                    }
                }
            }
        }
        s.append("   M7 STACKAV count: ").append(avs).append('\n');
        if (whole) {
            // from the crashing test's start (or 300 lines back) to the end
            int from = Math.max(0, lines.size() - 300);
            for (int i = 0; i < lines.size(); i++) {
                if (lines.get(i).contains("start") && lines.get(i).contains("ownersLoadFromTheImportDirectoryOnly")) {
                    from = Math.max(0, i - 5);
                }
            }
            for (String l : lines.subList(from, Math.min(lines.size(), from + 4000))) {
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
