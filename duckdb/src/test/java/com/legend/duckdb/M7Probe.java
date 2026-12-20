package com.legend.duckdb;

import java.nio.file.Path;
import java.util.Map;

/** PROBE (never merged): one case of Windows' crash per JVM (M7ProbeTest starts each). */
public final class M7Probe {

    private M7Probe() {
    }

    public static void main(String[] args) throws Exception {
        Duck.load(Path.of(args[0]));
        String kase = args[1];
        Path dir = Path.of(args[2]);
        Runnable r = () -> {
            try {
                run(kase.replace("-big", "").replace("-thread", ""), dir);
            } catch (Throwable t) {
                say("threw " + t);
            }
        };
        if (kase.endsWith("-big")) {
            Thread t = new Thread(null, r, "m7-big", 256L << 20);
            t.start();
            t.join();
        } else if (kase.endsWith("-thread")) {
            Thread t = new Thread(r, "m7-thread");
            t.start();
            t.join();
        } else {
            r.run();
        }
        say("exit normally");
    }

    static void say(String s) {
        System.out.println("[m7] " + s);
        System.out.flush();
    }

    static void run(String kase, Path dir) throws Exception {
        Path imp = dir.resolve("import");
        String inside = imp.resolve("in.csv").toString();
        String outside = dir.resolve("outside.csv").toString();
        String missing = dir.resolve("missing.csv").toString();
        try (DuckDatabase db = DuckDatabase.memory(Map.of()); DuckConnection c = db.connect()) {
            switch (kase) {
                case "binderr" -> one(c, "SELECT * FROM no_such_table");
                case "missing" -> one(c, "SELECT * FROM read_csv('" + missing + "')");
                case "inside-open" -> one(c, "SELECT * FROM read_csv('" + outside + "')");
                case "offnodirs" -> {
                    one(c, "SET enable_external_access = false");
                    one(c, "SELECT * FROM read_csv('" + outside + "')");
                }
                case "allowed", "allowed-inside", "copy", "readtext", "install", "settrue", "attach", "twoconn",
                        "slashes" -> {
                    one(c, "SET allowed_directories = ['" + imp + "']");
                    one(c, "SET enable_external_access = false");
                    switch (kase) {
                        case "allowed" -> one(c, "SELECT * FROM read_csv('" + outside + "')");
                        case "allowed-inside" -> one(c, "SELECT * FROM read_csv('" + inside + "')");
                        case "copy" -> one(c, "COPY (SELECT 1 AS a) TO '" + outside + "'");
                        case "readtext" -> one(c, "SELECT * FROM read_text('" + outside + "')");
                        case "install" -> one(c, "INSTALL httpfs");
                        case "settrue" -> one(c, "SET enable_external_access = true");
                        case "attach" -> one(c, "ATTACH '" + dir.resolve("elsewhere.duckdb") + "' AS elsewhere");
                        case "slashes" -> one(c, "SELECT * FROM read_csv('" + outside.replace('\\', '/') + "')");
                        case "twoconn" -> {
                            try (DuckConnection c2 = db.connect()) {
                                one(c2, "SELECT * FROM read_csv('" + outside + "')");
                            }
                        }
                        default -> throw new IllegalArgumentException(kase);
                    }
                }
                default -> throw new IllegalArgumentException(kase);
            }
        }
    }

    static void one(DuckConnection c, String sql) {
        say("-> " + sql);
        try {
            say("<- ran, rows " + c.run(sql));
        } catch (DuckException e) {
            say("<- refused: " + e.getMessage().replace('\n', ' '));
        }
    }
}
