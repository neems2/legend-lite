// A TRIAL BY HAND, never committed: a company with alice, a Postgres with a million trades, and lite's server, kept up until told to stop.
package com.legend.server;

import com.legend.executionplan.DataStores;
import com.legend.json.Json;
import com.legend.testing.EmbeddedKerberosPostgres;
import org.junit.jupiter.api.Test;

import javax.security.auth.Subject;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;

class TrialGridCompanyTest {

    @Test
    void up() throws Exception {
        EmbeddedKerberosPostgres realm = new EmbeddedKerberosPostgres(Path.of(System.getenv("TEST_TMPDIR")));
        realm.change("CREATE ROLE alice LOGIN", "CREATE ROLE bob LOGIN", "GRANT CREATE ON DATABASE postgres TO alice");
        Subject alice = EmbeddedKerberosPostgres.signIn("alice");
        Served.Carried lite = Served.on(LegendHttpServer.LITE, LegendHttpServer.NO_SOURCES, Transport.Listen.DEFAULT_STALL,
                Transport.Listen.DEFAULT_KEEP_ALIVE, new Transport.Limits(8, 8, 64L << 20, Duration.ofSeconds(5), Duration.ofMinutes(5)),
                LegendHttpServer.BUSY_WAIT, realm.keytab());
        lite.server().start();
        String model = Files.readString(Path.of(System.getProperty("trial.model"))).replace("PORT", String.valueOf(realm.port()));
        HttpClient client = HttpClient.newHttpClient();
        String at = "http://localhost:" + lite.transport().port();
        byte[] file = ("ID,SYMBOL,DESK,REGION,TRADER,TRADE_DATE,BOOKED_AT,QTY,PRICE,NOTIONAL,PNL,HEDGED\n"
                + "seed,AAPL,Rates,EMEA,alice,2024-01-02,2024-01-02 09:30:00.123456,10,1.5,15.00,0.1,true\n").getBytes(StandardCharsets.UTF_8);
        String digest = HexFormat.of().formatHex(DataStores.sha256().digest(file));
        send(client, HttpRequest.newBuilder(URI.create(at + LegendHttpServer.FILES + digest)).PUT(HttpRequest.BodyPublishers.ofByteArray(file)), alice);
        Map<String, Object> load = Map.of("load", Map.of("ingest", "lite_grid::Trades", "files", List.of(Map.of("dataset", "TRADE", "name",
                "trades.csv", "size", file.length, "digest", digest))));
        System.out.println(send(client, HttpRequest.newBuilder(URI.create(at + LiteV1Planning.API + "deployment/run")).POST(
                HttpRequest.BodyPublishers.ofString(Json.toCompact(Map.of("model", model, "deployment", "lite_grid::Kept", "command", load)))), alice));
        long began = System.nanoTime();
        realm.change("INSERT INTO lite_grid.trade SELECT 'T' || s, (ARRAY['AAPL','MSFT','IBM','GOOG','AMZN','TSLA','NVDA','JPM','GS','MS','BAC','C'])[1 + abs(hashint8(s) % 12)],"
                + " (ARRAY['Rates','Credit','FX','Equities','Commodities','Options'])[1 + abs(hashint8(s + 7) % 6)], (ARRAY['EMEA','AMER','APAC'])[1 + abs(hashint8(s + 11) % 3)],"
                + " 'trader' || abs(hashint8(s + 13) % 200), DATE '2023-01-02' + abs(hashint8(s + 17) % 700), TIMESTAMP '2023-01-02' + abs(hashint8(s + 19)) * INTERVAL '29 milliseconds',"
                + " abs(hashint8(s + 23) % 100000), (abs(hashint8(s + 29) % 500000000) / 1000000.0)::numeric(18,6), (abs(hashint8(s + 31)) / 100.0)::numeric(20,2),"
                + " (hashint8(s + 37) % 1000000) / 7.0::float8, hashint8(s + 41) % 2 = 0, md5(s::text), 1, 999999999 FROM generate_series(1::bigint, 1000000) s",
                "CREATE TABLE lite_grid.trade_now AS SELECT id, symbol, desk, region, trader, trade_date, booked_at, qty, price, notional, pnl, hedged FROM lite_grid.trade",
                "CREATE TABLE lite_grid.desk AS SELECT DISTINCT desk AS name, 'head of ' || desk AS head FROM lite_grid.trade",
                "ALTER TABLE lite_grid.trade_now ENABLE ROW LEVEL SECURITY", "CREATE POLICY hers ON lite_grid.trade_now USING (current_user = 'alice' OR region = 'APAC')",
                "GRANT USAGE ON SCHEMA lite_grid TO bob", "GRANT SELECT ON ALL TABLES IN SCHEMA lite_grid TO alice, bob", "ANALYZE");
        System.out.println("filled in " + (System.nanoTime() - began) / 1_000_000 + " ms: " + realm.asked("postgres", "SELECT count(*) FROM lite_grid.trade"));
        Map<String, Object> said = new LinkedHashMap<>();
        said.put("lite", lite.transport().port());
        said.put("postgres", realm.port());
        said.put("library", realm.library().toString());
        said.put("alice", realm.atTheirMachine("alice"));
        said.put("bob", realm.atTheirMachine("bob"));
        CountDownLatch stop = new CountDownLatch(1);
        com.sun.net.httpserver.HttpServer door = com.sun.net.httpserver.HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 48123), 0);
        door.createContext("/said", x -> { byte[] b = Json.toCompact(said).getBytes(StandardCharsets.UTF_8); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
        door.createContext("/log", x -> { try { byte[] b = (realm.log().lines().filter(l -> l.contains("connection authorized")).count() + " " + realm.sessions()).getBytes(StandardCharsets.UTF_8); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); } catch (Exception e) { throw new java.io.IOException(e); } finally { x.close(); } });
        door.createContext("/ticket", x -> { byte[] b = EmbeddedKerberosPostgres.ticket(alice, "HTTP", true).getBytes(StandardCharsets.UTF_8); x.sendResponseHeaders(200, b.length); x.getResponseBody().write(b); x.close(); });
        door.createContext("/stop", x -> { x.sendResponseHeaders(204, -1); x.close(); stop.countDown(); });
        door.start();
        System.out.println("TRIAL IS UP");
        stop.await();
        door.stop(0);
        lite.server().stop();
        realm.close();
    }

    private static String send(HttpClient client, HttpRequest.Builder request, Subject who) throws Exception {
        HttpResponse<String> a = client.send(request.header("Authorization", EmbeddedKerberosPostgres.ticket(who, "HTTP", true)).build(), HttpResponse.BodyHandlers.ofString());
        if (a.statusCode() != 200) {
            throw new IllegalStateException(a.statusCode() + " " + a.body());
        }
        return a.body();
    }
}
