// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.exec.DuckDbExtensions;
import com.legend.exec.Polaris;
import com.legend.json.Json;
import com.legend.testing.EmbeddedKerberos;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;

import javax.security.auth.Subject;
import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * LITE'S SERVER WITH ONE DUCKDB INSIDE IT, FOR SEVERAL PEOPLE (docs/designs/2027-01-01-one-duckdb-for-several-people.md):
 * a company's login server, a catalog of Iceberg tables that the command line deployed and loaded, and the shipped
 * server's routes and transport, started as its settings start it. Each person signs in with their own ticket. Carol is
 * the entitlements account; Bob and Alice read what she gave them, in Pure and in SQL, and nothing else.
 */
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class OneDuckDbServerTest {

    static {
        DuckDbExtensions.given();
    }

    private static final Map<String, String> SIGNS_IN = Map.of("LAKE_ID", Polaris.ID, "LAKE_SECRET", Polaris.SECRET);
    private static final String LIVE = "desk::Live";
    private static final String PRODUCT = "|#P{desk::Book.ids}#";
    private static final String PRODUCT_IN_SQL = "|#SQL{ select count(*) as n from p('desk::Book.ids') }#";
    private static final String TABLE = "|#I{desk::Trades.TRADES}#->select(~[ID])";
    private static final String MINE = "|#P{desk::Book.mine}#";
    private static final String TABLE_IN_SQL = "|#SQL{ select count(*) as n from tb('desk::Trades.TRADES') }#";
    private static final String PAIR_IN_SQL = "|#SQL{ select count(*) as n from p('desk::Book.named') }#";
    private static final String TABLES_IN_SQL = "|#SQL{ select count(*) as n from tb('desk::Trades.TRADES') t"
            + " join tb('desk::Names.DESKS') d on t.DESK = d.CODE }#";

    private static EmbeddedKerberos realm;
    private static Served.Carried lite;
    private static AutoCloseable one;
    private static Path lake;
    private static List<String> catalogs;
    private static HttpClient client;
    private static String model;
    private static Path served;
    private static Subject alice;
    private static Subject bob;
    private static Subject carol;

    private static String model(Path file, String auth, String warehouse) {
        return """
                ###Lakehouse
                Ingest desk::Trades Delta<CSV(parseHeader=true)> writeMode=AppendOnly datasetGroup=desk
                [ TRADES( ID: BigInt, DESK: Varchar(8) ); ]
                Ingest desk::Names Delta<CSV(parseHeader=true)> writeMode=AppendOnly datasetGroup=names
                [ DESKS( CODE: Varchar(8), NAME: Varchar(20) ); ]
                Deployment desk::Live
                {
                  deploys: [ desk::Trades, desk::Names, desk::Book ];
                  history: desk::Duck as Iceberg(catalog=desk::Lake, namespace='desk');
                }
                ###DataProduct
                DataProduct desk::Book
                {
                  title: 'Book'
                  accessPoints: [ tables ('Its tables') [
                    ids: LH(|#I{desk::Trades.TRADES}#->select(~[ID])),
                    named: LH(|#I{desk::Trades.TRADES}#->join(#I{desk::Names.DESKS}#, JoinKind.INNER,
                        {t, d | $t.DESK == $d.CODE})->select(~[ID, NAME])),
                    mine: LH(|#I{desk::Names.DESKS}#->filter(d | $d.CODE == currentUserId())->select(~[NAME]))
                  ] ]
                }
                ###Relational
                Database desk::DB ( )
                ###Connection
                RelationalDatabaseConnection desk::Duck
                {
                  store: desk::DB; type: DuckDB; specification: DuckDB { path: '%s'; }; auth: %s;
                }
                RelationalDatabaseConnection desk::Lake
                {
                  store: desk::DB; type: Iceberg; specification: Iceberg { uri: '%s'; warehouse: '%s'; };
                  auth: UserNamePassword { userNameVaultReference: 'LAKE_ID'; passwordVaultReference: 'LAKE_SECRET'; };
                }
                """.formatted(file.toString().replace('\\', '/'), auth, Polaris.uri(), warehouse);
    }

    /** The platform's part, by the command line; then the server starts, as its settings start it. */
    @BeforeAll
    static void aCompany() throws Exception {
        Path tmp = Path.of(System.getenv("TEST_TMPDIR"));
        realm = new EmbeddedKerberos(tmp);
        Path dir = Files.createTempDirectory(tmp, "lake");
        Path file = dir.resolve("lake.duckdb");
        String warehouse = Polaris.warehouse(dir.resolve("warehouse"));
        Path text = Files.writeString(dir.resolve("model.pure"), model(file, "Test", warehouse));
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(said, true, StandardCharsets.UTF_8);
        assertEquals(DeployCommand.DEPLOYED, DeployCommand.run(new String[] { "deploy", "--model", text.toString(),
            "--deployment", LIVE }, SIGNS_IN, out, out), said.toString(StandardCharsets.UTF_8));
        assertEquals(LoadCommand.LANDED, LoadCommand.run(new String[] { "load", "--model", text.toString(), "--deployment",
            LIVE, "--ingest", "desk::Trades", "--file", "TRADES=" + Files.writeString(dir.resolve("trades.csv"),
                    "ID,DESK\n1,A\n2,A\n3,B\n") }, SIGNS_IN, out, out), said.toString(StandardCharsets.UTF_8));
        assertEquals(LoadCommand.LANDED, LoadCommand.run(new String[] { "load", "--model", text.toString(), "--deployment",
            LIVE, "--ingest", "desk::Names", "--file", "DESKS=" + Files.writeString(dir.resolve("desks.csv"),
                    "CODE,NAME\nA,Alpha\nB,Beta\nalice,Hers\nbob,His\n") }, SIGNS_IN, out, out),
                said.toString(StandardCharsets.UTF_8));
        model = model(file, "DelegatedKerberos", warehouse);
        served = Files.writeString(dir.resolve("served.pure"), model);

        lite = Served.on(LegendHttpServer.LITE, LegendHttpServer.NO_SOURCES, Transport.Listen.DEFAULT_STALL,
                Transport.Listen.DEFAULT_KEEP_ALIVE, Transport.Limits.named(null, null, null, null, null),
                LegendHttpServer.BUSY_WAIT, realm.keytab());
        lake = file;
        catalogs = List.of("uri=" + Polaris.uri() + " warehouse=" + warehouse);
        one = LegendHttpServer.shared(file.toString(), "carol", catalogs, realm.keytab(), SIGNS_IN);
        lite.server().start();
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();
        alice = EmbeddedKerberos.signIn("alice");
        bob = EmbeddedKerberos.signIn("bob");
        carol = EmbeddedKerberos.signIn("carol");
    }

    @AfterAll
    static void closed() throws Exception {
        if (lite != null) {
            lite.server().stop();
        }
        if (one != null) {
            one.close();
        }
        if (realm != null) {
            realm.close();
        }
    }

    /** What the server answers {@code person}, who sends {@code query} with their own ticket, handed on to nobody; with
     *  no ticket for null. */
    private static HttpResponse<String> asked(Subject person, String query) throws Exception {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", model);
        request.put("query", Json.parse(com.legend.door.Parse.lambdaJson(query, false)));
        request.put("runtime", LIVE);
        request.put("format", "json");
        HttpRequest.Builder sent = HttpRequest.newBuilder().timeout(Duration.ofMinutes(2)).uri(URI.create("http://localhost:"
                + lite.transport().port() + LiteV1Planning.API + "query/run"))
                .POST(HttpRequest.BodyPublishers.ofString(Json.toCompact(request)));
        if (person != null) {
            sent.header("Authorization", EmbeddedKerberos.ticket(person, "HTTP", false));
        }
        return client.send(sent.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static void refused(HttpResponse<String> answer, String words) {
        assertNotEquals(200, answer.statusCode(), answer.body());
        assertTrue(answer.body().contains(words), answer.body());
    }

    private static void rows(HttpResponse<String> answer, String rows) {
        assertEquals(200, answer.statusCode(), answer.body());
        assertTrue(answer.body().replace(" ", "").contains("\"rows\":" + rows), answer.body());
    }

    /** Nobody was given anything yet: the desk's product and its tables are refused, in Pure and in SQL. */
    @Test
    @Order(1)
    void nothingIsReadBeforeItIsGiven() throws Exception {
        refused(asked(bob, PRODUCT), "permission denied: bob");
        refused(asked(bob, PRODUCT_IN_SQL), "permission denied: bob");
        refused(asked(bob, TABLE), "permission denied: bob");
        refused(asked(bob, TABLE_IN_SQL), "permission denied: bob");
    }

    /** Only the entitlements account gives a right, in the SQL a database takes, on the call a query is sent to. */
    @Test
    @Order(2)
    void theEntitlementsAccountGivesARight() throws Exception {
        String give = "|#SQL{ GRANT SELECT ON desk__book.ids TO bob }#";
        refused(asked(bob, give), "permission denied: bob gives and takes no rights");
        refused(asked(null, give), "no Kerberos ticket");
        refused(asked(carol, "|#SQL{ GRANT INSERT ON desk__book.ids TO bob }#"), "SELECT");
        refused(asked(carol, "|#SQL{ GRANT SELECT ON ids TO bob }#"), "by its schema and its name");
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, give).body());
    }

    /** Bob reads the product he was given, in Pure and in SQL, and is still refused the desk's own tables, in both.
     *  Alice, given nothing, is refused the product. */
    @Test
    @Order(3)
    void eachReadsWhatTheyWereGiven() throws Exception {
        rows(asked(bob, PRODUCT), "[[1],[2],[3]]");
        rows(asked(bob, PRODUCT_IN_SQL), "[[3]]");
        refused(asked(bob, TABLE), "permission denied: bob");
        refused(asked(bob, TABLE_IN_SQL), "permission denied: bob");
        refused(asked(alice, PRODUCT_IN_SQL), "permission denied: alice");
        refused(asked(null, PRODUCT), "no Kerberos ticket");
        assertNotEquals(200, asked(bob, "|#SQL{ select * from read_csv('" + served + "') }#").statusCode());
    }

    /** Given it, Alice reads it too; taken from Bob, he is refused again, at once. */
    @Test
    @Order(4)
    void givenAndTakenAwayAtOnce() throws Exception {
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ grant select on desk__book.ids to alice; }#").body());
        rows(asked(alice, PRODUCT_IN_SQL), "[[3]]");
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ REVOKE SELECT ON desk__book.ids FROM bob }#").body());
        refused(asked(bob, PRODUCT), "permission denied: bob");
        rows(asked(alice, PRODUCT), "[[1],[2],[3]]");
    }

    /** A GRANT that is part of a query is no query, and says where it goes. */
    @Test
    @Order(5)
    void aGrantIsSentAlone() throws Exception {
        refused(asked(carol, "|#SQL{ GRANT SELECT ON desk__book.ids TO bob }#->limit(1)"), "it is sent alone");
    }

    /** A product over two tables reads each as of its ingest's last batch in its own text: whoever was given the product
     *  reads it, and was given nothing else. The two tables themselves stay refused. */
    @Test
    @Order(6)
    void aProductOverTwoTablesIsReadByItsNameAlone() throws Exception {
        refused(asked(alice, PAIR_IN_SQL), "permission denied: alice");
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ GRANT SELECT ON desk__book.named TO alice }#").body());
        rows(asked(alice, PAIR_IN_SQL), "[[3]]");
        refused(asked(alice, TABLES_IN_SQL), "permission denied: alice");
    }

    /** What {@code rights} lists for whoever reads the desk's product is what the entitlements account sends: each
     *  statement of that list, an account's name in its place, and the account reads the product. */
    @Test
    @Order(7)
    void theListOfRightsIsWhatTheEntitlementsAccountSends() throws Exception {
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(said, true, StandardCharsets.UTF_8);
        assertEquals(RightsCommand.LISTED, RightsCommand.run(new String[] { "rights", "--model", served.toString(),
            "--deployment", LIVE }, out, out), said.toString(StandardCharsets.UTF_8));
        String listed = said.toString(StandardCharsets.UTF_8);
        assertTrue(listed.contains("need on the DuckDB of lite's server"), listed);
        List<String> gives = listed.lines().filter(l -> l.startsWith("GRANT ") && l.contains(" TO <reads desk::Book>;"))
                .map(l -> l.substring(0, l.indexOf(';')).replace("<reads desk::Book>", "bob")).toList();
        assertTrue(gives.contains("GRANT SELECT ON desk__Book.ids TO bob")
                && gives.contains("GRANT SELECT ON desk__Book.named TO bob"), listed);
        refused(asked(bob, PAIR_IN_SQL), "permission denied: bob");
        refused(asked(bob, PRODUCT_IN_SQL), "permission denied: bob");
        for (String give : gives) {
            assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ " + give + " }#").body(), give);
        }
        rows(asked(bob, PAIR_IN_SQL), "[[3]]");
        rows(asked(bob, PRODUCT_IN_SQL), "[[3]]");
    }

    /** A right is given and taken however its statement is laid out: a line break or a tab after any word. */
    @Test
    @Order(8)
    void aGrantIsReadHoweverItIsLaidOut() throws Exception {
        refused(asked(alice, MINE), "permission denied: alice");
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ GRANT\n SELECT ON desk__book.mine\tTO alice }#").body());
        rows(asked(alice, MINE), "[[\"Hers\"]]");
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{\nREVOKE\nSELECT ON desk__book.mine FROM alice }#").body());
        refused(asked(alice, MINE), "permission denied: alice");
    }

    /** One product, two people: each reads their own rows of it, by the product's own text and in a question's. */
    @Test
    @Order(9)
    void eachReadsTheirOwnRows() throws Exception {
        for (String who : List.of("alice", "bob")) {
            assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ GRANT SELECT ON desk__book.mine TO " + who + " }#")
                    .body());
        }
        rows(asked(alice, MINE), "[[\"Hers\"]]");
        rows(asked(bob, MINE), "[[\"His\"]]");
        rows(asked(bob, MINE + "->extend(~WHO: x | currentUserId())"), "[[\"His\",\"bob\"]]");
        assertNotEquals(200, asked(bob, "|#SQL{ SET VARIABLE lite_who_asks = 'alice' }#").statusCode());
        assertNotEquals(200, asked(bob, "|#SQL{ CREATE OR REPLACE TEMPORARY MACRO current_user() AS 'alice' }#")
                .statusCode());
        rows(asked(bob, MINE), "[[\"His\"]]");
    }

    /** An account is one by its exact name: a name that is not quoted is in lower case, as SQL reads it, and one that
     *  is quoted is as it is written, which is nobody here. */
    @Test
    @Order(10)
    void anAccountIsOneByItsExactName() throws Exception {
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ REVOKE SELECT ON desk__book.mine FROM Bob }#").body());
        refused(asked(bob, MINE), "permission denied: bob");
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ GRANT SELECT ON desk__book.mine TO \"Bob\" }#").body());
        refused(asked(bob, MINE), "permission denied: bob");
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ GRANT SELECT ON desk__book.mine TO Bob }#").body());
        rows(asked(bob, MINE), "[[\"His\"]]");
    }

    /** What was given stays given in a server that starts again, what was taken away stays taken, and a right given
     *  twice is one: the record holds no more than what it leaves given, however many changes made it. A record whose
     *  last line was cut short starts no server, and says which file to mend. */
    @Test
    @Order(11)
    void whatWasGivenIsKeptByAServerThatStartsAgain() throws Exception {
        Path record = Path.of(lake + ".entitlements");
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ REVOKE SELECT ON desk__book.mine FROM alice }#").body());
        assertEquals(LiteV1Planning.NO_ROWS, asked(carol, "|#SQL{ GRANT SELECT ON desk__book.mine TO bob }#").body());
        List<String> changes = Files.readAllLines(record);
        assertTrue(changes.stream().anyMatch(line -> line.startsWith("-\t")), changes.toString());
        one.close();
        one = LegendHttpServer.shared(lake.toString(), "carol", catalogs, realm.keytab(), SIGNS_IN);
        List<String> given = Files.readAllLines(record);
        assertTrue(given.size() < changes.size(), given.toString());
        assertEquals(given.stream().distinct().filter(line -> line.startsWith("+\t")).toList(), given);
        rows(asked(bob, MINE), "[[\"His\"]]");
        rows(asked(alice, PRODUCT), "[[1],[2],[3]]");
        refused(asked(alice, MINE), "permission denied: alice");

        one.close();
        byte[] whole = Files.readAllBytes(record);
        Files.writeString(record, "+\tread\t\tdesk__book\tids\tbo", java.nio.file.StandardOpenOption.APPEND);
        try {
            IllegalStateException cut = org.junit.jupiter.api.Assertions.assertThrows(IllegalStateException.class,
                    () -> LegendHttpServer.shared(lake.toString(), "carol", catalogs, realm.keytab(), SIGNS_IN));
            assertTrue(cut.getMessage().contains("cut short") && cut.getMessage().contains(record.toString()),
                    cut.getMessage());
        } finally {
            Files.write(record, whole);
            one = LegendHttpServer.shared(lake.toString(), "carol", catalogs, realm.keytab(), SIGNS_IN);
        }
        refused(asked(alice, MINE), "permission denied: alice");
        rows(asked(bob, MINE), "[[\"His\"]]");
    }
}
