package com.legend.duckdb;

import com.legend.base.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Where DuckDB's native library is: given explicitly ({@code --duckdb-library}), or, in a native image, beside the
 * executable (where //warehouse:serve and //datacube:app put it). Never extracted from DuckDB's JDBC jar into a
 * temporary directory (Bazel workplan P1-16), never looked for in runfiles (the build rebuild's L1c): a JVM started
 * without it fails, naming the flag.
 */
public final class DuckLibrary {

    private DuckLibrary() {
    }

    /**
     * Loads DuckDB: from {@code explicit} when given; in a native image, from beside the executable (the image ships
     * with it). On the JVM there is no default: pass the library.
     */
    public static void load(@Nullable Path explicit) throws IOException {
        if (explicit != null) {
            Duck.load(explicit);
        } else if (nativeImage()) {
            Duck.load(besideExecutable());
        } else {
            throw new IOException("DuckDB's library is not given: pass --duckdb-library FILE (" + resourceName() + ")");
        }
    }

    /** The library beside a native executable: under its platform name, or {@code libduckdb_java.so}. The images
     *  (//warehouse:serve, //datacube:app) carry the warehouse's library, so its jar's name is the one looked for. */
    private static Path besideExecutable() throws IOException {
        Path dir = executableDir("--duckdb-library");
        for (String name : new String[] {warehouseResourceName(), "libduckdb_java.so"}) {
            Path p = dir.resolve(name);
            if (Files.isRegularFile(p)) return p;
        }
        throw new IOException("DuckDB's library is not beside the executable in " + dir + " ("
                + warehouseResourceName() + " or libduckdb_java.so); pass --duckdb-library");
    }

    /** Whether this is a native image, whose DuckDB library and extensions ship beside it. */
    public static boolean nativeImage() {
        return System.getProperty("org.graalvm.nativeimage.imagecode") != null;
    }

    /** The running executable's directory; {@code flag} is what to pass instead when it cannot be told. */
    public static Path executableDir(String flag) throws IOException {
        String command = ProcessHandle.current().info().command().orElseThrow(
                () -> new IOException("cannot tell where this executable is; pass " + flag));
        Path dir = Path.of(command).toAbsolutePath().getParent();
        if (dir == null) throw new IOException("no directory for " + command + "; pass " + flag);
        return dir;
    }

    /** DuckDB's name, as its drivers report it (JDBC's {@code getDatabaseProductName}). */
    public static final String NAME = "DuckDB";

    /** DuckDB's version, as its drivers report it ("v1.5.5"). */
    public static String version() {
        return Duck.api().version();
    }

    /** The resource name core's DuckDB JDBC jar (2.0.1.0, tools/deps/jars_table.bzl) uses for this platform:
     *  //duckdb:library's file name, which the server's folder carries beside its jar. Since 2.0 each of the jar's
     *  libraries is named by its platform, and it carries none for Intel macOS. */
    public static String resourceName() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        boolean arm = arm();
        if (os.contains("mac")) {
            if (arm) return "libduckdb_java.so_macos_arm64";
            throw new IllegalStateException("no DuckDB library for Intel macOS: DuckDB 2's jar carries none");
        }
        return elsewhere(os, arm);
    }

    /** The resource name the warehouse's DuckDB JDBC jar (1.5.5.1, tools/deps/jars_table.bzl) uses for this platform:
     *  //warehouse:duckdb_library's file name, which its native images carry beside them. 1.5's jars carry one library
     *  for both Macs, osx_universal; elsewhere the same name as core's ({@link #resourceName}). Goes when the
     *  warehouse's DuckDB moves to 2. */
    static String warehouseResourceName() {
        String os = System.getProperty("os.name", "").toLowerCase(Locale.ROOT);
        if (os.contains("mac")) return "libduckdb_java.so_osx_universal";
        return elsewhere(os, arm());
    }

    /** The name on Linux and Windows, the same in both jars. */
    private static String elsewhere(String os, boolean arm) {
        if (os.contains("linux")) return arm ? "libduckdb_java.so_linux_arm64" : "libduckdb_java.so_linux_amd64";
        if (os.contains("windows")) return "libduckdb_java.so_windows_amd64";
        throw new IllegalStateException("no DuckDB library for " + os + "/" + System.getProperty("os.arch", ""));
    }

    private static boolean arm() {
        String arch = System.getProperty("os.arch", "").toLowerCase(Locale.ROOT);
        return arch.equals("aarch64") || arch.equals("arm64");
    }
}
