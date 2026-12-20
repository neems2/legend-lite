package com.legend.duckdb;

import static org.junit.jupiter.api.Assertions.fail;

import com.legend.testing.Runfile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** PROBE (never merged): each case of Windows' crash in a JVM of its own, its exit code and its output printed. */
class M7ProbeTest {

    @Test
    void probe() throws Exception {
        Path lib = Runfile.property("legend.duckdb.library.rlocation").toAbsolutePath();
        Path dir = Files.createTempDirectory("m7");
        Files.createDirectories(dir.resolve("import"));
        Files.writeString(dir.resolve("import").resolve("in.csv"), "a\n1\n");
        Files.writeString(dir.resolve("outside.csv"), "a\n1\n");
        String java = ProcessHandle.current().info().command().orElseThrow();
        String cp = System.getProperty("java.class.path");
        StringBuilder all = new StringBuilder("java " + java + "\n");
        for (String kase : List.of("binderr", "missing", "inside-open", "offnodirs", "allowed-inside", "allowed",
                "allowed-thread", "allowed-big", "slashes", "twoconn", "copy", "readtext", "attach", "install",
                "settrue")) {
            Process p = new ProcessBuilder(java, "--enable-native-access=ALL-UNNAMED", "-cp", cp,
                    "com.legend.duckdb.M7Probe", lib.toString(), kase, dir.toString()).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int code = p.waitFor();
            all.append("== ").append(kase).append(": exit ").append(code).append(" (0x")
                    .append(Integer.toHexString(code)).append(")\n").append(out);
        }
        System.out.println(all);
        fail("M7 probe (never merged):\n" + all);
    }
}
