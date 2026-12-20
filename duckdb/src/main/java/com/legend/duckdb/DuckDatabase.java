package com.legend.duckdb;

import static java.lang.foreign.ValueLayout.ADDRESS;

import com.legend.base.Nullable;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.Map;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * A DuckDB database: a private one in memory, or a file through the process's one instance cache
 * ({@code duckdb_get_or_create_from_cache}), so every opening of one file in the process shares one engine on it, as
 * DuckDB's JDBC driver's cache did; each opened with the binding's corrections ({@link #CORRECTIONS}) and its
 * caller's settings ({@code duckdb_set_config}: {@code access_mode}, {@code memory_limit}, {@code temp_directory}).
 * A file open while another opening holds it with other settings is DuckDB's own refusal. Closing it lets go of this
 * opening; the engine ends when no opening and no connection holds it.
 */
public final class DuckDatabase implements AutoCloseable {

    private final MemorySegment handle;
    private final String name;
    private final AtomicBoolean closed = new AtomicBoolean();

    /** The process's one instance cache, made on first use and never destroyed (an engine it holds lives as long as
     *  an opening of it). */
    private static volatile @Nullable MemorySegment cache;

    private DuckDatabase(MemorySegment handle, String name) {
        this.handle = handle;
        this.name = name;
    }

    /**
     * The settings every database this binding opens carries before its caller's, which name none of them: DuckDB
     * 2.0.1's {@code projection_pullup} optimizer off. It answers wrongly: a query joining two LEFT joins, each kept
     * by an EXISTS, then comparing the two sides' ids, loses rows (the Cypher lanes' variable-length paths, measured
     * 2026-12-20; {@code DuckRoundTripTest.projectionPullupIsOff} holds the smallest such query). It is new in DuckDB
     * 2, so DuckDB 1.5 refuses its name; the plan's session statements cannot carry it, since Python's and the
     * browser's DuckDB 1.5 run the same plans. Every opening goes through here, the instance cache's included, so
     * no two openings of one file differ by it.
     */
    static final Map<String, String> CORRECTIONS = Map.of("disabled_optimizers", "projection_pullup");

    /** A private database in memory, gone when it is closed and its last connection with it. */
    public static DuckDatabase memory(Map<String, String> settings) throws DuckException {
        return open(null, settings, false);
    }

    /** The file {@code path}'s database, shared with every other opening of it in this process. */
    public static DuckDatabase file(String path, Map<String, String> settings) throws DuckException {
        return open(path, settings, true);
    }

    private static synchronized MemorySegment cache() throws Throwable {
        MemorySegment c = cache;
        if (c == null) {
            c = (MemorySegment) Duck.api().createInstanceCache.invokeExact();
            cache = c;
        }
        return c;
    }

    private static DuckDatabase open(@Nullable String path, Map<String, String> given, boolean cached)
            throws DuckException {
        for (String name : CORRECTIONS.keySet()) {
            if (given.containsKey(name)) {
                throw new IllegalArgumentException("the setting " + name + " is the binding's own"
                        + " (DuckDatabase.CORRECTIONS): a caller names none of them");
            }
        }
        Map<String, String> settings = new java.util.LinkedHashMap<>(CORRECTIONS);
        settings.putAll(given);
        Duck d = Duck.api();
        try (Arena a = Arena.ofConfined()) {
            MemorySegment configOut = a.allocate(ADDRESS);
            if ((int) d.createConfig.invokeExact(configOut) != 0) {
                throw new DuckException(0, "DuckDB made no configuration");
            }
            MemorySegment config = configOut.get(ADDRESS, 0);
            try {
                for (Map.Entry<String, String> e : settings.entrySet()) {
                    MemorySegment name = Duck.cString(a, "a setting's name", e.getKey());
                    MemorySegment value = Duck.cString(a, "the setting " + e.getKey(), e.getValue());
                    int state = (int) d.setConfig.invokeExact(config, name, value);
                    if (state != 0) {
                        throw new DuckException(0, "DuckDB refused the setting " + e.getKey() + "=" + e.getValue());
                    }
                }
                MemorySegment out = a.allocate(ADDRESS);
                MemorySegment error = a.allocate(ADDRESS);
                error.set(ADDRESS, 0, MemorySegment.NULL);
                MemorySegment where = path == null ? MemorySegment.NULL
                        : Duck.cString(a, "the database's path", path);
                int state = cached
                        ? (int) d.getOrCreateFromCache.invokeExact(cache(), where, out, config, error)
                        : (int) d.openExt.invokeExact(where, out, config, error);
                if (state != 0) {
                    MemorySegment m = error.get(ADDRESS, 0);
                    String message = m.equals(MemorySegment.NULL) ? null : d.owned(m);
                    throw new DuckException(0, message == null || message.isEmpty()
                            ? "DuckDB could not open " + (path == null ? "a database in memory" : path) : message);
                }
                return new DuckDatabase(out.get(ADDRESS, 0), path == null ? ":memory:" : path);
            } finally {
                d.destroyConfig.invokeExact(configOut);
            }
        } catch (DuckException e) {
            throw e;
        } catch (Throwable t) {
            throw Duck.fail(t);
        }
    }

    /** A new connection to it, the caller's to close. */
    public DuckConnection connect() throws DuckException {
        if (closed.get()) {
            throw new DuckException(0, "the database " + name + " is closed");
        }
        Duck d = Duck.api();
        try (Arena a = Arena.ofConfined()) {
            MemorySegment out = a.allocate(ADDRESS);
            if ((int) d.connect.invokeExact(handle, out) != 0) {
                throw new DuckException(0, "DuckDB could not connect to " + name);
            }
            return new DuckConnection(out.get(ADDRESS, 0), name);
        } catch (DuckException e) {
            throw e;
        } catch (Throwable t) {
            throw Duck.fail(t);
        }
    }

    /** Where it is: its file, or {@code :memory:}. */
    public String name() {
        return name;
    }

    /** This opening let go ({@code duckdb_close}); the engine ends when no opening and no connection holds it. Once. */
    @Override
    public void close() {
        if (!closed.compareAndSet(false, true)) {
            return;
        }
        try (Arena a = Arena.ofConfined()) {
            MemorySegment p = a.allocate(ADDRESS);
            p.set(ADDRESS, 0, handle);
            Duck.api().close.invokeExact(p);
        } catch (Throwable t) {
            throw Duck.fail(t);
        }
    }
}
