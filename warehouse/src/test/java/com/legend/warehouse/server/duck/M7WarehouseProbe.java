package com.legend.warehouse.server.duck;

import com.legend.duckdb.Duck;
import com.legend.duckdb.DuckConnection;
import com.legend.duckdb.DuckDatabase;
import com.legend.duckdb.DuckException;
import java.nio.file.Path;
import java.util.Map;

/** PROBE (never merged): one case of Windows' warehouse crash per JVM (M7WarehouseProbeTest starts each). */
public final class M7WarehouseProbe {

    private M7WarehouseProbe() {
    }

    public static void main(String[] args) throws Exception {
        Duck.load(Path.of(args[0]));
        String kase = args[1];
        Path data = Path.of(args[2]);
        Path outside = Path.of(args[3]);
        Runnable r = () -> {
            try {
                run(kase.replace("-thread", ""), data, outside);
            } catch (Throwable t) {
                say("threw " + t);
            }
        };
        if (kase.endsWith("-thread")) {
            Thread t = new Thread(r, "warehouse-statement");
            t.setDaemon(true);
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

    static void run(String kase, Path data, Path outside) throws Exception {
        Path imp = data.resolve("import");
        String readOutside = "SELECT * FROM read_csv('" + outside + "')";
        String readInside = "SELECT * FROM read_csv('" + imp.resolve("people.csv") + "')";
        String readMissing = "SELECT * FROM read_csv('" + data.resolve("missing.csv") + "')";
        switch (kase) {
            case "file-macros", "file-macros-binderr", "file-macros-inside-first", "file-macros-copy" -> {
                try (Database db = Database.open(data.resolve("main.duckdb"))) {
                    say("opened file, locking down");
                    db.lockDown(imp);
                    try (Conn c = db.connect("alice")) {
                        switch (kase) {
                            case "file-macros" -> one(c, readOutside);
                            case "file-macros-binderr" -> one(c, "SELECT * FROM no_such_table");
                            case "file-macros-inside-first" -> {
                                one(c, readInside);
                                one(c, readOutside);
                            }
                            case "file-macros-copy" -> one(c, "COPY (SELECT 1 AS a) TO '" + outside + "'");
                            default -> throw new IllegalArgumentException(kase);
                        }
                    }
                }
            }
            case "file-macros-missing" -> {
                try (Database db = Database.open(data.resolve("main.duckdb")); Conn c = db.connect("alice")) {
                    one(c, readMissing);
                }
            }
            case "mem-macros" -> {
                try (Database db = Database.open(null)) {
                    db.lockDown(imp);
                    try (Conn c = db.connect("alice")) {
                        one(c, readOutside);
                    }
                }
            }
            case "file-raw", "mem-raw" -> {
                try (Database db = Database.open(kase.startsWith("file") ? data.resolve("main.duckdb") : null)) {
                    db.lockDown(imp);
                    try (Conn c = new Conn(db, db.rawConnect())) {
                        one(c, readOutside);
                    }
                }
            }
            case "two-dbs" -> {
                try (Database system = Database.open(data.resolve("system.duckdb"))) {
                    system.lockDown(null);
                    try (Database db = Database.open(data.resolve("main.duckdb"))) {
                        db.lockDown(imp);
                        try (Conn c = db.connect("alice")) {
                            one(c, readOutside);
                        }
                    }
                }
            }
            case "core-file" -> {
                try (DuckDatabase db = DuckDatabase.file(data.resolve("core.duckdb").toString(), Map.of());
                        DuckConnection c = db.connect()) {
                    core(c, "SET allowed_directories = ['" + imp + "']");
                    core(c, "SET enable_external_access = false");
                    core(c, readOutside);
                }
            }
            default -> throw new IllegalArgumentException(kase);
        }
    }

    static void one(Conn c, String sql) {
        say("-> " + sql);
        try (Result r = c.execute(sql)) {
            say("<- ran");
        } catch (DuckException e) {
            say("<- refused: " + e.getMessage().replace('\n', ' '));
        }
    }

    static void core(DuckConnection c, String sql) {
        say("-> " + sql);
        try {
            say("<- ran, rows " + c.run(sql));
        } catch (DuckException e) {
            say("<- refused: " + e.getMessage().replace('\n', ' '));
        }
    }
}
