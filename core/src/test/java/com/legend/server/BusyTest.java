// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.base.PoolSettings;
import com.legend.json.Json;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A REQUEST FOR A KEPT DATABASE IN ANOTHER REQUEST'S USE IS ANSWERED BUSY AT LITE'S OWN DOOR (the serving path's D13;
 * the kind, a 503 telling the client when to ask again, is signed with the design of 2026-12-14; the wait is the
 * door's, the server's {@code --busy-wait}, 30 seconds by default), and legend-engine's door names none: the user's
 * ruling of 2026-12-15, {@code EdgeBusyTest} its other half): a real server, lite's own routes on Jetty, here with a
 * wait of two seconds, and a request for an in-memory database another holds waits them, then is answered 503 with
 * {@code Retry-After: 1}, a second whatever the wait, and the kind {@code busy}; once the other lets it go, the same
 * request is answered. The server's other routes are not held meanwhile: {@code /health} answers while the request
 * waits. The setting itself is read by name, refused out of its range; and so is what the server keeps open to its
 * databases, whose default a start warns of.
 */
final class BusyTest {

    private static final String MODEL = """
            ###Relational
            Database busy::DB ( Table T ( ID INTEGER PRIMARY KEY ) )
            ###Connection
            RelationalDatabaseConnection busy::Conn { store: busy::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime busy::RT { mappings: []; connections: [ busy::DB: [ db: busy::Conn ] ]; }
            """;

    /** The wait before busy this test's server is given: longer than the second {@code Retry-After} says. */
    private static final Duration WAIT = Duration.ofSeconds(2);

    /** Far above the wait before busy, far below a test's patience: how long a request may take. */
    private static final Duration BOUND = Duration.ofSeconds(30);

    @Test
    @DisplayName("a request for a kept in-memory database in another's use waits its wait, then is a 503 busy, Retry-After 1")
    void aRequestForADatabaseInUseIsAnsweredBusy() throws Exception {
        var ctx = com.legend.Compiler.compileModel(MODEL);
        // the kept database's table, so the request answered once the holder lets go reads one
        Seed.sql(MODEL, "CREATE TABLE IF NOT EXISTS T (ID INTEGER)", "busy::RT");
        Served.Carried carried = Served.on(LegendHttpServer.LITE, LegendHttpServer.NO_SOURCES,
                Transport.Listen.DEFAULT_STALL, Transport.Listen.DEFAULT_KEEP_ALIVE,
                Transport.Limits.named(null, null, null, null, null), WAIT);
        carried.server().start();
        try (HttpClient client = HttpClient.newHttpClient()) {
            try (com.legend.exec.Sessions.Session held = ServerSessions.session(ctx, "busy::RT")) {
                long started = System.nanoTime();
                java.util.concurrent.CompletableFuture<HttpResponse<String>> waiting =
                        client.sendAsync(post(carried), HttpResponse.BodyHandlers.ofString());
                // the database is held and a request for it is on its way or waiting: the health route, which
                // reads no database, is answered all the same (no order between the two is asserted: a loaded
                // runner could answer either first)
                HttpResponse<String> health = client.send(HttpRequest.newBuilder()
                        .uri(URI.create("http://localhost:" + carried.transport().port() + "/health"))
                        .timeout(BOUND).GET().build(), HttpResponse.BodyHandlers.ofString());
                assertEquals(200, health.statusCode(), health.body());
                HttpResponse<String> answer = waiting.get(BOUND.toSeconds(), java.util.concurrent.TimeUnit.SECONDS);
                Duration took = Duration.ofNanos(System.nanoTime() - started);
                assertEquals(503, answer.statusCode(), answer.body());
                assertEquals("busy", ((Json.Obj) Json.parse(answer.body())).getString("kind"), answer.body());
                assertEquals("1", answer.headers().firstValue("Retry-After").orElse(null),
                        "a second, not the wait: " + answer.headers());
                assertTrue(took.compareTo(WAIT) >= 0, "answered busy before its wait: " + took);
                assertTrue(!com.legend.exec.Sessions.closed(held), "the holder's session is untouched");
            }
            HttpResponse<String> answer = client.send(post(carried), HttpResponse.BodyHandlers.ofString());
            assertEquals(200, answer.statusCode(), answer.body());
        } finally {
            carried.server().stop();
        }
    }

    @Test
    @DisplayName("--busy-wait: a whole number of seconds from 0 to 3600, 30 where none is named")
    void theWaitBeforeBusyIsASetting() {
        assertEquals(Duration.ofSeconds(30), LegendHttpServer.busyWait(null));
        assertEquals(Duration.ZERO, LegendHttpServer.busyWait("0"));
        assertEquals(Duration.ofSeconds(30), LegendHttpServer.busyWait(" 30 "));
        assertEquals(Duration.ofHours(1), LegendHttpServer.busyWait("3600"));
        for (String refused : java.util.List.of("3601", "-1", "1.5", "a second", "", "99999999999999999999")) {
            IllegalArgumentException e = org.junit.jupiter.api.Assertions.assertThrows(
                    IllegalArgumentException.class, () -> LegendHttpServer.busyWait(refused), refused);
            assertTrue(e.getMessage().startsWith("--busy-wait takes a whole number of seconds from 0 to 3600"),
                    e.getMessage());
        }
        assertTrue(LegendHttpServer.USAGE.contains("--busy-wait SECONDS"), LegendHttpServer.USAGE);
    }

    @Test
    @DisplayName("--max-connections, --max-databases, --database-idle, --connection-lifetime: 100, 64, 600 s and 1800 s"
            + " where none is named; a value that is no whole number in its range refused by name")
    void whatIsKeptOpenIsASetting() {
        PoolSettings unnamed = LegendHttpServer.kept(null, null, null, null);
        assertEquals(PoolSettings.DEFAULT, unnamed);
        assertEquals(new PoolSettings(100, Duration.ofSeconds(600), Duration.ofSeconds(1800), Duration.ofMinutes(1),
                64), unnamed);
        assertEquals(new PoolSettings(3, Duration.ofSeconds(5), Duration.ofSeconds(6), unnamed.evictEvery(), 4),
                LegendHttpServer.kept("3", " 4 ", "+5", "6"));
        for (String flag : List.of("--max-connections", "--max-databases", "--database-idle",
                "--connection-lifetime")) {
            String most = flag.startsWith("--max-") ? "10000" : "86400";
            for (String refused : List.of("0", "-1", most + "0", "1.5", "many", "", "99999999999999999999")) {
                IllegalArgumentException e = assertThrows(IllegalArgumentException.class, () -> LegendHttpServer.kept(
                        flag.equals("--max-connections") ? refused : null,
                        flag.equals("--max-databases") ? refused : null,
                        flag.equals("--database-idle") ? refused : null,
                        flag.equals("--connection-lifetime") ? refused : null), flag + " " + refused);
                assertTrue(e.getMessage().startsWith(flag + " "), e.getMessage());
                assertTrue(e.getMessage().endsWith("from 1 to " + most + ", not " + refused), e.getMessage());
            }
            assertTrue(LegendHttpServer.USAGE.contains("  " + flag + " "), flag);
        }
    }

    @Test
    @DisplayName("a start warns where one PostgreSQL database may take every place, as it may by default")
    void aStartWarnsWhereOneDatabaseCanTakeEveryPlace() {
        String warned = warning("16", null, null);
        assertTrue(warned != null && warned.startsWith("WARNING: ") && warned.contains("16 queries")
                && warned.contains("100 connections") && warned.contains("30 s"), warned);
        assertTrue(warned.endsWith("--max-connections 8 --busy-wait 1"), warned);
        assertNull(warning("16", "8", "1"), "what it advises");
        assertNull(warning("16", "8", "5"));
        assertNotNull(warning("16", "9", "1"), "more connections than half the places");
        assertNotNull(warning("16", "8", "6"), "few connections, and a long wait for one, which has a place too");
        assertNull(warning("3", "1", "1"), "what it advises where the places are odd");
        assertNull(warning("1", null, null), "no place to keep free");
    }

    private static @com.legend.base.Nullable String warning(String queries,
            @com.legend.base.Nullable String connections, @com.legend.base.Nullable String busyWait) {
        return LegendHttpServer.oneDatabaseTakesAll(Transport.Limits.named(queries, null, null, null, null),
                LegendHttpServer.kept(connections, null, null, null), LegendHttpServer.busyWait(busyWait));
    }

    /** {@code query/run}'s request for the table's ids, as JSON. */
    private static HttpRequest post(Served.Carried carried) {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", MODEL);
        request.put("query", Json.parse(com.legend.door.Parse.lambdaJson("|#>{busy::DB.T}#->select(~ID)", false)));
        request.put("runtime", "busy::RT");
        request.put("format", "json");
        return HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + carried.transport().port() + LiteV1Planning.API + "query/run"))
                .timeout(BOUND)
                .POST(HttpRequest.BodyPublishers.ofString(Json.toCompact(request))).build();
    }
}
