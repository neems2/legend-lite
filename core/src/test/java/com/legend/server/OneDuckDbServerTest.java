// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.exec.DuckDbExtensions;
import com.legend.exec.Polaris;
import com.legend.executionplan.DataStores;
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
import java.util.HexFormat;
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
                Ingest desk::Views Snapshot<CSV>
                [ BY_DESK( |#I{desk::Trades.TRADES}#->groupBy(~DESK, ~N: t | $t.ID : q | $q->count()) ) pk=[ DESK ]
                    writeMode=BatchMilestoned; ]
                Ingest desk::Pq Delta<Parquet> writeMode=AppendOnly datasetGroup=pq
                [ PQ( ID: BigInt, DESK: Varchar(8) ); ]
                Ingest desk::Marked Delta<JSON> deleteIndicator=DeleteIndicator(deleteField='GONE', deleteValues=['Y'])
                    writeMode=BatchMilestoned datasetGroup=marked
                [ MARKED( ID: BigInt[1], DESK: Varchar(8) ) pk=[ ID ]; ]
                Ingest desk::Wide Delta<CSV(parseHeader=true, quoteCharacter='"')> writeMode=AppendOnly datasetGroup=wide
                [ WIDE( ID: BigInt[1], 'MY\nN': BigInt ); ]
                Deployment desk::Live
                {
                  deploys: [ desk::Trades, desk::Names, desk::Views, desk::Pq, desk::Marked, desk::Wide, desk::Book ];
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
        return asked(person, query, model);
    }

    /** As {@link #asked(Subject, String)}, with {@code text} for the model. */
    private static HttpResponse<String> asked(Subject person, String query, String text) throws Exception {
        return asked(person, query, LIVE, text);
    }

    /** And with {@code place} for what names the database. */
    private static HttpResponse<String> asked(Subject person, String query, String place, String text) throws Exception {
        Map<String, Object> request = new LinkedHashMap<>();
        request.put("model", text);
        request.put("query", Json.parse(com.legend.door.Parse.lambdaJson(query, false)));
        request.put("runtime", place);
        request.put("format", "json");
        HttpRequest.Builder sent = HttpRequest.newBuilder().timeout(Duration.ofMinutes(2)).uri(URI.create("http://localhost:"
                + lite.transport().port() + LiteV1Planning.API + "query/run"))
                .POST(HttpRequest.BodyPublishers.ofString(Json.toCompact(request)));
        if (person != null) {
            sent.header("Authorization", EmbeddedKerberos.ticket(person, "HTTP", false));
        }
        return client.send(sent.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static HttpResponse<String> send(String method, String path, byte[] body, Subject person) throws Exception {
        return client.send(HttpRequest.newBuilder().timeout(Duration.ofMinutes(2)).uri(URI.create("http://localhost:"
                + lite.transport().port() + path)).method(method, HttpRequest.BodyPublishers.ofByteArray(body))
                .header("Authorization", EmbeddedKerberos.ticket(person, "HTTP", false)).build(),
                HttpResponse.BodyHandlers.ofString());
    }

    /** {@code command} on the deployment, sent by {@code person} to the call that runs one. */
    private static HttpResponse<String> run(Subject person, Object command) throws Exception {
        return send("POST", LiteV1Planning.API + "deployment/run", Json.toCompact(Map.of("model", model, "deployment", LIVE,
                "command", command)).getBytes(StandardCharsets.UTF_8), person);
    }

    /** A load of {@code ingest} of the one file {@code bytes}, sent by {@code person} with its file before it. */
    private static HttpResponse<String> loaded(Subject person, String ingest, String dataset, String name, byte[] bytes)
            throws Exception {
        return loaded(person, ingest, dataset, name, bytes, false);
    }

    /** {@link #loaded}, asked to tell which row of the file is wrong where {@code byRow}. */
    private static HttpResponse<String> loaded(Subject person, String ingest, String dataset, String name, byte[] bytes,
            boolean byRow) throws Exception {
        String digest = HexFormat.of().formatHex(DataStores.sha256().digest(bytes));
        assertEquals(200, send("PUT", LegendHttpServer.FILES + digest, bytes, person).statusCode());
        return run(person, Map.of("load", Map.of("ingest", ingest, "byRow", byRow, "files", List.of(Map.of("dataset", dataset,
                "name", name, "size", bytes.length, "digest", digest)))));
    }

    /** The statements of the list of rights that give {@code account} what whoever {@code does} so needs. */
    private static List<String> givenTo(String does, String account) throws Exception {
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(said, true, StandardCharsets.UTF_8);
        assertEquals(RightsCommand.LISTED, RightsCommand.run(new String[] { "rights", "--model", served.toString(),
            "--deployment", LIVE }, out, out), said.toString(StandardCharsets.UTF_8));
        String listed = said.toString(StandardCharsets.UTF_8);
        List<String> gives = listed.lines().filter(l -> l.startsWith("GRANT ") && l.contains(" TO <" + does + ">;"))
                .map(l -> l.substring(0, l.indexOf(';')).replace("<" + does + ">", account)).toList();
        assertTrue(!gives.isEmpty(), listed);
        return gives;
    }

    private static void refused(HttpResponse<String> answer, String words) {
        assertNotEquals(200, answer.statusCode(), answer.body());
        assertTrue(answer.body().contains(words), answer.body());
    }

    /** A right given or taken answers its statement's word, as a database does. */
    private static void done(HttpResponse<String> answer) {
        assertEquals(200, answer.statusCode(), answer.body());
        String body = answer.body().replace(" ", "");
        assertTrue(body.contains("\"rows\":[[\"GRANT\"]]") || body.contains("\"rows\":[[\"REVOKE\"]]"), answer.body());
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
        refused(asked(carol, "|#SQL{ GRANT TRUNCATE ON desk__book.ids TO bob }#"), "the rights given here are SELECT,");
        refused(asked(carol, "|#SQL{ GRANT SELECT ON ids TO bob }#"), "by its schema and its name");
        done(asked(carol, give));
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
        // a statement that writes is sent on a connection that may change the database, and is refused there all the same
        refused(asked(bob, "|#SQL{ INSERT INTO tb('desk::Trades.TRADES') (ID, DESK) VALUES (9, 'Z') }#"),
                "permission denied: bob");
        refused(asked(bob, "|#SQL{ DELETE FROM tb('desk::Trades.TRADES') }#"), "permission denied: bob");
        rows(asked(bob, PRODUCT), "[[1],[2],[3]]");
    }

    /** Given it, Alice reads it too; taken from Bob, he is refused again, at once. */
    @Test
    @Order(4)
    void givenAndTakenAwayAtOnce() throws Exception {
        done(asked(carol, "|#SQL{ grant select on desk__book.ids to alice; }#"));
        rows(asked(alice, PRODUCT_IN_SQL), "[[3]]");
        done(asked(carol, "|#SQL{ REVOKE SELECT ON desk__book.ids FROM bob }#"));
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
        done(asked(carol, "|#SQL{ GRANT SELECT ON desk__book.named TO alice }#"));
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
            done(asked(carol, "|#SQL{ " + give + " }#"));
        }
        rows(asked(bob, PAIR_IN_SQL), "[[3]]");
        rows(asked(bob, PRODUCT_IN_SQL), "[[3]]");
    }

    /** A right is given and taken however its statement is laid out: a line break or a tab after any word. */
    @Test
    @Order(8)
    void aGrantIsReadHoweverItIsLaidOut() throws Exception {
        refused(asked(alice, MINE), "permission denied: alice");
        done(asked(carol, "|#SQL{ GRANT\n SELECT ON desk__book.mine\tTO alice }#"));
        rows(asked(alice, MINE), "[[\"Hers\"]]");
        done(asked(carol, "|#SQL{\nREVOKE\nSELECT ON desk__book.mine FROM alice }#"));
        refused(asked(alice, MINE), "permission denied: alice");
    }

    /** One product, two people: each reads their own rows of it, by the product's own text and in a question's. */
    @Test
    @Order(9)
    void eachReadsTheirOwnRows() throws Exception {
        for (String who : List.of("alice", "bob")) {
            done(asked(carol, "|#SQL{ GRANT SELECT ON desk__book.mine TO " + who + " }#"));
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
        done(asked(carol, "|#SQL{ REVOKE SELECT ON desk__book.mine FROM Bob }#"));
        refused(asked(bob, MINE), "permission denied: bob");
        done(asked(carol, "|#SQL{ GRANT SELECT ON desk__book.mine TO \"Bob\" }#"));
        refused(asked(bob, MINE), "permission denied: bob");
        done(asked(carol, "|#SQL{ GRANT SELECT ON desk__book.mine TO Bob }#"));
        rows(asked(bob, MINE), "[[\"His\"]]");
    }

    /** What was given stays given in a server that starts again, and what was taken away stays taken: the record is the
     *  database's, in a file of its own beside the server's. It says who gave and took each right, and in which order;
     *  whoever runs the machine reads it with DuckDB itself. */
    @Test
    @Order(11)
    void whatWasGivenIsKeptByAServerThatStartsAgain() throws Exception {
        done(asked(carol, "|#SQL{ REVOKE SELECT ON desk__book.mine FROM alice }#"));
        // named with the server's file before it: the row keeps no file's name, so a file that is renamed keeps its rights
        done(asked(carol, "|#SQL{ GRANT SELECT ON lake.desk__book.mine TO bob }#"));
        one.close();
        com.legend.exec.Sessions.releaseKeptFiles();
        List<String> changes = new java.util.ArrayList<>();
        try (com.legend.duckdb.DuckDatabase record = com.legend.duckdb.DuckDatabase.file(lake + ".entitlements", Map.of());
                com.legend.duckdb.DuckConnection reads = record.connect();
                com.legend.duckdb.DuckStatement asks = reads.prepare("SELECT concat_ws(' ', changed_by, gives, privilege,"
                        + " account, '[' || catalog || ']', schema, name) FROM main.change ORDER BY changed_at, n");
                com.legend.duckdb.DuckResult rows = asks.execute()) {
            for (com.legend.duckdb.DuckChunk next; (next = rows.next()) != null; ) {
                try (com.legend.duckdb.DuckChunk chunk = next) {
                    for (int r = 0; r < chunk.size(); r++) {
                        changes.add(chunk.vector(0).getString(r));
                    }
                }
            }
        }
        assertEquals("carol true SELECT bob [] desk__book ids", changes.get(0), changes.toString());
        assertEquals(List.of("carol false SELECT alice [] desk__book mine", "carol true SELECT bob [] desk__book mine"),
                changes.subList(changes.size() - 2, changes.size()), changes.toString());
        assertTrue(changes.stream().allMatch(change -> change.startsWith("carol ")), changes.toString());

        one = LegendHttpServer.shared(lake.toString(), "carol", catalogs, realm.keytab(), SIGNS_IN);
        rows(asked(bob, MINE), "[[\"His\"]]");
        rows(asked(alice, PRODUCT), "[[1],[2],[3]]");
        refused(asked(alice, MINE), "permission denied: alice");
        done(asked(carol, "|#SQL{ GRANT SELECT ON desk__book.mine TO alice }#"));
        rows(asked(alice, MINE), "[[\"Hers\"]]");
    }

    /** The record is no database of a model's: a connection that names its file is refused as any other database inside
     *  the server is. And a right is given where the server keeps rights: on a connection that opens as somebody other
     *  than the person asking, the statement says whose tools give them. */
    @Test
    @Order(12)
    void aRightIsGivenOnTheServersDuckDbAlone() throws Exception {
        String give = "|#SQL{ GRANT SELECT ON desk__book.ids TO bob }#";
        String itsRecord = model.replace(lake.toString().replace('\\', '/'), lake.toString().replace('\\', '/')
                + ".entitlements");
        assertNotEquals(model, itsRecord);
        refused(asked(bob, PRODUCT, itsRecord), "that is not its own");
        refused(asked(carol, give, itsRecord), "that is not its own");
        refused(asked(carol, give, model.replace("auth: DelegatedKerberos", "auth: Test")), "the database's own tools give"
                + " and take rights");
        refused(asked(carol, give, LIVE + "::Nowhere", model), "is not defined");
    }

    private static final Map<String, Object> DEPLOY = Map.of("deploy", Map.of());
    private static final byte[] MORE = "ID,DESK\n4,B\n".getBytes(StandardCharsets.UTF_8);

    private static final Map<String, Object> REFRESH = Map.of("refresh", Map.of("ingest", "desk::Views"));
    private static final String VIEW = "|#I{desk::Views.BY_DESK}#->select(~[DESK, N])->sort(~DESK->ascending())";

    /** A refresh is sent to the server by an account that was given what the list of rights says a refresh of that
     *  view needs, and by nobody before that. */
    @Test
    @Order(13)
    void aRefreshIsSentByWhoeverWasGivenIt() throws Exception {
        refused(run(bob, REFRESH), "permission denied: bob");
        for (String give : givenTo("refreshes desk::Views", "bob")) {
            done(asked(carol, "|#SQL{ " + give + " }#"));
        }
        HttpResponse<String> refreshed = run(bob, REFRESH);
        assertEquals(200, refreshed.statusCode(), refreshed.body());
        assertTrue(refreshed.body().replace(" ", "").contains("\"dataset\":\"BY_DESK\",\"batch\":1,\"already_landed\":false"),
                refreshed.body());
        rows(asked(bob, VIEW), "[[\"A\",2],[\"B\",1]]");
        refused(run(alice, REFRESH), "permission denied: alice");
    }

    /** A deploy and a load are sent to the server, each by an account that was given what the list of rights says it
     *  needs, and by nobody before that. The load says who ran it, by the name in their ticket. */
    @Test
    @Order(14)
    void aDeployAndALoadAreSentByWhoeverWasGivenThem() throws Exception {
        refused(run(alice, DEPLOY), "permission denied: alice");
        refused(loaded(bob, "desk::Trades", "TRADES", "more.csv", MORE), "permission denied: bob");
        for (String give : givenTo("deploys desk::Live", "alice")) {
            done(asked(carol, "|#SQL{ " + give + " }#"));
        }
        for (String give : givenTo("loads desk::Trades", "bob")) {
            done(asked(carol, "|#SQL{ " + give + " }#"));
        }
        HttpResponse<String> deployed = run(alice, DEPLOY);
        assertEquals(200, deployed.statusCode(), deployed.body());
        assertTrue(deployed.body().contains("desk::Book.ids"), deployed.body());
        HttpResponse<String> landed = loaded(bob, "desk::Trades", "TRADES", "more.csv", MORE);
        assertEquals(200, landed.statusCode(), landed.body());
        assertTrue(landed.body().replace(" ", "").contains("\"inserted\":1"), landed.body());
        rows(asked(alice, PRODUCT_IN_SQL), "[[4]]");
        HttpResponse<String> said = asked(bob, "|#I{desk::Trades.TRADES|metadata}#");
        assertEquals(200, said.statusCode(), said.body());
        // the record's own JSON, as text inside the answer's
        assertTrue(said.body().contains("more.csv") && said.body().contains("\\\"loaded_by\\\":\\\"bob\\\""), said.body());
    }

    /** Every kind of file is loaded by an account that holds its ingest's list, and the second asking that tells
     *  which row of a file is wrong tells it: a Parquet file, JSON whose rows may mark one deleted, and CSV whose
     *  header takes two lines. */
    @Test
    @Order(16)
    void everyKindOfFileIsLoadedByWhoeverWasGivenIt() throws Exception {
        Path dir = Files.createTempDirectory(Path.of(System.getenv("TEST_TMPDIR")), "files");
        try (com.legend.duckdb.DuckDatabase writes = com.legend.duckdb.DuckDatabase.memory(Map.of());
                com.legend.duckdb.DuckConnection written = writes.connect()) {
            for (int id = 1; id <= 2; id++) {
                written.run("COPY (SELECT CAST(" + id + " AS BIGINT) AS ID, 'C' AS DESK, 'x' AS EXTRA) TO '"
                        + dir.resolve(id + ".parquet") + "' (FORMAT PARQUET)");
            }
        }
        byte[] parquet = Files.readAllBytes(dir.resolve("1.parquet"));
        refused(loaded(bob, "desk::Pq", "PQ", "one.parquet", parquet, false), "permission denied: bob");
        for (String ingest : List.of("desk::Pq", "desk::Marked", "desk::Wide")) {
            for (String give : givenTo("loads " + ingest, "bob")) {
                done(asked(carol, "|#SQL{ " + give + " }#"));
            }
        }
        landed(loaded(bob, "desk::Pq", "PQ", "one.parquet", parquet, false), "\"inserted\":1", "\"not_read\":\"EXTRA\"");
        landed(loaded(bob, "desk::Pq", "PQ", "two.parquet", Files.readAllBytes(dir.resolve("2.parquet")), true),
                "\"inserted\":1");
        landed(loaded(bob, "desk::Marked", "MARKED", "one.json", "{\"ID\":1,\"DESK\":\"A\"}\n{\"ID\":2,\"DESK\":\"B\"}\n"
                .getBytes(StandardCharsets.UTF_8), false), "\"inserted\":2");
        landed(loaded(bob, "desk::Marked", "MARKED", "two.json", "{\"ID\":1,\"GONE\":\"Y\"}\n".getBytes(StandardCharsets.UTF_8),
                true), "\"terminated\":1");
        landed(loaded(bob, "desk::Marked", "MARKED", "three.json", "{\"ID\":3,\"DESK\":\"C\"}\n".getBytes(StandardCharsets.UTF_8),
                false), "\"inserted\":1", "has no field GONE");
        String header = "ID,\"MY\nN\"\n";
        landed(loaded(bob, "desk::Wide", "WIDE", "one.csv", (header + "1,5\n").getBytes(StandardCharsets.UTF_8), false),
                "\"inserted\":1");
        landed(loaded(bob, "desk::Wide", "WIDE", "two.csv", (header + "2,6\n").getBytes(StandardCharsets.UTF_8), true),
                "\"inserted\":1");
        refused(loaded(bob, "desk::Wide", "WIDE", "wrong.csv", (header + "3,7\nx,8\n").getBytes(StandardCharsets.UTF_8), true),
                "line 4: its column ID is not a whole number");
        refused(loaded(bob, "desk::Trades", "TRADES", "wider.csv", "ID,DESK\n8,B\n9,B,more\n".getBytes(StandardCharsets.UTF_8),
                true), "line 3: it has more values than the header, or fewer");
    }

    private static void landed(HttpResponse<String> answer, String... says) {
        assertEquals(200, answer.statusCode(), answer.body());
        for (String said : says) {
            assertTrue(answer.body().replace(" ", "").contains(said.replace(" ", "")), answer.body());
        }
    }

    /** An account that loads makes nothing, and one that deploys adds no rows: each has its own list and no more. */
    @Test
    @Order(15)
    void anAccountDoesWhatItsListIsForAndNoMore() throws Exception {
        refused(run(bob, DEPLOY), "permission denied: bob");
        refused(loaded(alice, "desk::Trades", "TRADES", "more.csv", "ID,DESK\n5,B\n".getBytes(StandardCharsets.UTF_8)),
                "permission denied: alice");
        rows(asked(alice, PRODUCT_IN_SQL), "[[4]]");
    }
}
