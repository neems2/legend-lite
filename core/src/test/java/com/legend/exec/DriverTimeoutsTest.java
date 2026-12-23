// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.base.RunControl;
import com.legend.base.RunScope;
import com.legend.error.NotImplementedException;
import com.legend.model.AuthenticationSpec;
import com.legend.model.ConnectionDefinition;
import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.model.ConnectionSpecification;
import com.legend.planner.ConnectionPlans;
import com.legend.testbackend.Fixture;
import jdk.net.ExtendedSocketOptions;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.InetAddress;
import java.net.ServerSocket;
import java.net.Socket;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * NO DRIVER WAITS FOREVER: each database reached over a network is opened as its connector configures its driver, on a
 * server that accepts and never answers, by a run with a second left, and its open and first read end. A new database
 * does not compile here until its row says how its server is reached, and a connector that begins to open one fails
 * until it does; a driver known to wait is named with why, and leaves the list once it ends. A network lost after a
 * driver has signed in is another test's, on a real server ({@code SilentNetworkPostgresTest}); that the system looks
 * for one is this class's.
 */
class DriverTimeoutsTest {

    /** The longest: Trino's, whose driver reads its bound between attempts of 30 seconds. And slack for a loaded
     *  machine. */
    private static final Duration ENDS_WITHIN = Duration.ofSeconds(45);

    /** The drivers that still wait, and why. An entry is a decision, never a way past a failure. */
    private static final Map<DatabaseType, String> WAITS = Map.of(
            DatabaseType.H2, "its driver ignores JDBC's network timeout and has one for a connection's whole life"
                    + " alone (NETWORK_TIMEOUT), which would end a long query; an H2 server is a test's database",
            DatabaseType.Snowflake, "its login ends only with loginTimeout and HTTP_CLIENT_SOCKET_TIMEOUT both set, and"
                    + " the second bounds every read: to be set once run on an account");

    /** A session on {@code type}'s server at {@code port} of this machine, or null where no connector opens one over a
     *  network. */
    private static Supplier<Sessions.Session> server(DatabaseType type, int port) {
        ConnectionSpecification here = new ConnectionSpecification.StaticDatasource("127.0.0.1", port, "app");
        return switch (type) {
            case Postgres, MariaDB, MySQL, H2 -> opened(type, opening(type, here));
            case Trino -> opened(type, opening(type, new ConnectionSpecification.Trino("127.0.0.1", port, null, null,
                    null, false)));
            // its specification names an account, never a host
            case Snowflake -> opened(type, new Sessions.Opening.Url("jdbc:snowflake://127.0.0.1:" + port
                    + "/?ssl=off&user=u&password=p"));
            case MongoDB -> () -> connector(type).open(ConnectionPlans.of(new ConnectionDefinition("t::C", null, type,
                    here, new AuthenticationSpec.UsernamePassword("u", "systemproperties:user.name"))));
            // in this process
            case DuckDB, SQLite -> null;
            // no connector opens one
            case DB2, MemSQL, Sybase, SybaseIQ, Composite, SqlServer, Hive, Presto, BigQuery, Redshift, Databricks,
                    Spanner, Athena, Oracle, ClickHouse, Aurora, Deephaven, Kafka, Files, Simulated -> null;
        };
    }

    private static DatabaseConnector connector(DatabaseType type) {
        return Connectors.of(ConnectionPlans.type(type));
    }

    private static Supplier<Sessions.Session> opened(DatabaseType type, Sessions.Opening opening) {
        return () -> Sessions.open((Sessions.Opening.Url) opening, connector(type), null);
    }

    private static Sessions.Opening opening(DatabaseType type, ConnectionSpecification specification) {
        return Sessions.openingFor(ConnectionPlans.of(new ConnectionDefinition("t::C", null, type, specification,
                new AuthenticationSpec.TestAuth())));
    }

    /** A server that accepts and never answers, one database's own. */
    private record Silent(ServerSocket listening, List<Socket> accepted) implements AutoCloseable {

        static Silent server() throws IOException {
            Silent made = new Silent(new ServerSocket(0, 50, InetAddress.getByName("127.0.0.1")),
                    new CopyOnWriteArrayList<>());
            Thread.ofVirtual().start(() -> {
                try {
                    while (true) {
                        made.accepted.add(made.listening.accept());
                    }
                } catch (IOException closed) {
                    // the test is over
                }
            });
            return made;
        }

        @Override
        public void close() throws IOException {
            listening.close();
            for (Socket socket : accepted) {
                socket.close();
            }
        }
    }

    @Test
    void everyDriversOpenAndReadEndOnAServerThatNeverAnswers() throws Exception {
        Map<DatabaseType, Silent> servers = new TreeMap<>();
        Map<DatabaseType, FutureTask<Void>> reads = new TreeMap<>();
        try {
            for (DatabaseType type : DatabaseType.values()) {
                Silent silent = Silent.server();
                servers.put(type, silent);
                Supplier<Sessions.Session> server = server(type, silent.listening.getLocalPort());
                if (server != null) {
                    FutureTask<Void> reading = new FutureTask<>(() -> read(type, server), null);
                    Thread.ofPlatform().daemon().start(reading);
                    reads.put(type, reading);
                }
            }
            long end = System.nanoTime() + ENDS_WITHIN.toNanos();
            Map<DatabaseType, String> waiting = new TreeMap<>();
            for (Map.Entry<DatabaseType, FutureTask<Void>> each : reads.entrySet()) {
                DatabaseType type = each.getKey();
                try {
                    each.getValue().get(Math.max(0, end - System.nanoTime()), TimeUnit.NANOSECONDS);
                    throw new AssertionError(type + " was answered by a server that never answers");
                } catch (ExecutionException ended) {
                    assertTrue(ofItsDriver(ended), type + " failed, but not by its driver: " + ended.getCause());
                } catch (TimeoutException stillWaiting) {
                    waiting.put(type, WAITS.getOrDefault(type, "its connector bounds neither its open"
                            + " (DatabaseConnector.serverAccess) nor, where its driver ignores JDBC's, its reads"));
                }
                assertFalse(servers.get(type).accepted.isEmpty(), type + "'s driver never reached its server");
            }
            assertEquals(new TreeMap<>(WAITS), waiting, "the drivers still waiting after " + ENDS_WITHIN);
        } finally {
            for (Silent silent : servers.values()) {
                silent.close();
            }
        }
    }

    /** The system probes a server database's connection while nothing arrives on it, where {@link KeptAlive} makes its
     *  sockets: they have the probes' times on every platform, and Linux, which lists a connection's next probe, says
     *  the driver left them on. */
    @Test
    void aServersQuietConnectionIsProbed() throws Exception {
        try (Socket made = new KeptAlive().createSocket()) {
            assertTrue(made.getKeepAlive());
            assertEquals(KeptAlive.QUIET, made.getOption(ExtendedSocketOptions.TCP_KEEPIDLE));
            assertEquals(KeptAlive.BETWEEN, made.getOption(ExtendedSocketOptions.TCP_KEEPINTERVAL));
            assertEquals(KeptAlive.UNANSWERED, made.getOption(ExtendedSocketOptions.TCP_KEEPCOUNT));
        }
        for (DatabaseType type : List.of(DatabaseType.Postgres, DatabaseType.MariaDB, DatabaseType.MySQL)) {
            assertEquals(KeptAlive.class.getName(), connector(type).serverAccess().getProperty("socketFactory"));
            if (System.getProperty("os.name").equals("Linux")) {
                assertProbed(type);
            }
        }
    }

    private static void assertProbed(DatabaseType type) throws Exception {
        try (Silent silent = Silent.server()) {
            int port = silent.listening.getLocalPort();
            FutureTask<Void> reading = new FutureTask<>(() -> read(type, server(type, port)), null);
            Thread.ofPlatform().daemon().start(reading);
            long end = System.nanoTime() + DatabaseConnector.OPENS_WITHIN.dividedBy(2).toNanos();
            Duration next = nextProbe(port);
            while (next == null && System.nanoTime() - end < 0) {
                Thread.sleep(10);
                next = nextProbe(port);
            }
            assertTrue(next != null && next.toSeconds() <= KeptAlive.QUIET, type + "'s next probe is in " + next);
        }
    }

    /** How soon Linux probes this process's connection to {@code port}, or null while no probe is due. */
    private static @com.legend.base.Nullable Duration nextProbe(int port) throws IOException {
        for (Path table : List.of(Path.of("/proc/self/net/tcp"), Path.of("/proc/self/net/tcp6"))) {
            // a machine without IPv6 has no table of its connections
            for (String row : Files.exists(table) ? Files.readAllLines(table) : List.<String>of()) {
                // its number, its own address, the other's, its state, its queues, its timer: 02 and the hundredths of
                // a second left where a probe is due
                String[] of = row.strip().split("\\s+");
                if (of[2].endsWith(String.format(Locale.ROOT, ":%04X", port)) && of[5].startsWith("02:")) {
                    return Duration.ofMillis(10 * Long.parseLong(of[5].substring(3), 16));
                }
            }
        }
        return null;
    }

    private static boolean ofItsDriver(Throwable failure) {
        return failure != null && (failure instanceof java.sql.SQLException
                || failure.getClass().getName().startsWith("com.mongodb.") || ofItsDriver(failure.getCause()));
    }

    /** A session on {@code server} and its first statement, for a run its timer would cancel in a second. */
    private static void read(DatabaseType type, Supplier<Sessions.Session> server) {
        RunControl control = new RunControl((run, left) -> { });
        control.bound(Duration.ofSeconds(1));
        try (var serving = RunScope.serving(control); Sessions.Session session = server.get()) {
            Fixture.on(session, type).execute(type == DatabaseType.MongoDB ? "{\"ping\": 1}" : "SELECT 1");
        }
    }

    /** What {@link #server} says no connector opens is refused by each, whatever specification it is declared with. */
    @Test
    void noConnectorOpensAServerThisTestDoesNot() {
        for (DatabaseType type : DatabaseType.values()) {
            if (!com.legend.database.Databases.answersQueries(type) || server(type, 1) != null) {
                continue;
            }
            for (ConnectionSpecification specification : ConnectorsTest.SPECIFICATIONS.values()) {
                if (specification instanceof ConnectionSpecification.LocalFile
                        || specification instanceof ConnectionSpecification.InMemory) {
                    continue;
                }
                assertThrows(NotImplementedException.class, () -> opening(type, specification), type
                        + " opens a server: say how in server(), so its driver's waits are held here (" + specification
                        + ")");
            }
        }
    }
}
