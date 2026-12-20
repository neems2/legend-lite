package com.legend.warehouse.server.duck;

import static org.junit.jupiter.api.Assertions.fail;

import com.legend.testing.Runfile;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import org.junit.jupiter.api.Test;

/** PROBE (never merged): each case of Windows' warehouse crash in a JVM of its own, its exit code and output printed. */
class M7WarehouseProbeTest {

    @Test
    void probe() throws Exception {
        Path lib = Runfile.property("warehouse.duckdb.library").toAbsolutePath();
        String java = ProcessHandle.current().info().command().orElseThrow();
        String cp = System.getProperty("java.class.path");
        StringBuilder all = new StringBuilder("java " + java + "\n");
        for (String kase : List.of("file-macros", "file-macros-thread", "mem-macros", "file-raw", "mem-raw",
                "file-macros-missing", "file-macros-binderr", "file-macros-inside-first", "file-macros-copy", "two-dbs",
                "core-file")) {
            Path data = Files.createTempDirectory("warehouse-w2");
            Files.createDirectories(data.resolve("import"));
            Files.writeString(data.resolve("import").resolve("people.csv"), "name,age\nann,31\nbo,42\n");
            Path outside = Files.createTempFile("warehouse-w2-outside", ".csv");
            Files.writeString(outside, "a\n1\n");
            Process p = new ProcessBuilder(java, "--enable-native-access=ALL-UNNAMED", "-Duser.name=tester", "-cp", cp,
                    "com.legend.warehouse.server.duck.M7WarehouseProbe", lib.toString(), kase, data.toString(),
                    outside.toString()).redirectErrorStream(true).start();
            String out = new String(p.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
            int code = p.waitFor();
            all.append("== ").append(kase).append(": exit ").append(code).append(" (0x")
                    .append(Integer.toHexString(code)).append(")\n").append(out);
        }
        System.out.println(all);
        fail("M7 warehouse probe (never merged):\n" + all);
    }
}
