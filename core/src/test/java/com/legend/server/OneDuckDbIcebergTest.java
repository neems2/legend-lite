// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.Compiler;
import com.legend.Execution;
import com.legend.base.RunControl;
import com.legend.caller.Caller;
import com.legend.caller.Shared;
import com.legend.caller.SignIn;
import com.legend.compiler.element.ModelContext;
import com.legend.error.DataError;
import com.legend.error.NotSignedIn;
import com.legend.exec.DuckDbExtensions;
import com.legend.exec.Polaris;
import com.legend.result.Output;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A server's one DuckDB, its tables Iceberg tables of a catalog, which the command line deployed and loaded: several
 *  people ask it, each as themselves, and each is answered what they were given and nothing else. */
class OneDuckDbIcebergTest {

    static {
        DuckDbExtensions.given();
    }

    private static final Map<String, String> SIGNS_IN = Map.of("LAKE_ID", Polaris.ID, "LAKE_SECRET", Polaris.SECRET,
            "OTHER_ID", "of-somebody-else");
    private static final String LIVE = "desk::Live";
    private static final String PRODUCT = "|#P{desk::Book.ids}#";
    private static final String OWN = "|#P{desk::Book.own}#";
    private static final String TABLE = "|#I{desk::Trades.TRADES}#->select(~[ID])";

    @TempDir
    Path dir;

    private String warehouse;
    private Path file;
    private Shared one;

    /** The desk's model, its DuckDB opened as {@code auth} says, its tables in {@code warehouse} at {@code uri}. */
    private String model(String auth, String uri, String warehouse) {
        return """
                ###Lakehouse
                Ingest desk::Trades Delta<CSV(parseHeader=true)> writeMode=AppendOnly datasetGroup=desk
                [ TRADES( ID: BigInt, DESK: Varchar(8) ); ]
                Deployment desk::Live
                {
                  deploys: [ desk::Trades, desk::Book ]; history: desk::Duck as Iceberg(catalog=desk::Lake, namespace='desk');
                }
                ###DataProduct
                DataProduct desk::Book
                {
                  title: 'Book'
                  accessPoints: [ tables ('Its tables') [
                    ids: LH(|#I{desk::Trades.TRADES}#->select(~[ID])),
                    own: LH(|#I{desk::Trades.TRADES}#->filter(t | $t.DESK == currentUserId())->select(~[ID]))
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
                """.formatted(file.toString().replace('\\', '/'), auth, uri, warehouse);
    }

    private String model(String auth) {
        return model(auth, Polaris.uri(), warehouse);
    }

    /** The platform's part, by the command line: the desk's tables and its product made, and three trades loaded. Then
     *  the server starts, with that file and that catalog. */
    @BeforeEach
    void deployedLoadedAndStarted() throws Exception {
        file = dir.resolve("lake.duckdb");
        warehouse = Polaris.warehouse(dir.resolve("lake"));
        Path text = Files.writeString(dir.resolve("model.pure"), model("Test"));
        ByteArrayOutputStream said = new ByteArrayOutputStream();
        PrintStream out = new PrintStream(said, true, StandardCharsets.UTF_8);
        assertEquals(DeployCommand.DEPLOYED, DeployCommand.run(new String[] { "deploy", "--model", text.toString(),
            "--deployment", LIVE }, SIGNS_IN, out, out), said.toString(StandardCharsets.UTF_8));
        assertEquals(LoadCommand.LANDED, LoadCommand.run(new String[] { "load", "--model", text.toString(), "--deployment",
            LIVE, "--ingest", "desk::Trades", "--file", "TRADES=" + Files.writeString(dir.resolve("trades.csv"),
                    "ID,DESK\n1,risk_bob\n2,risk_bob\n3,fin_cat\n") }, SIGNS_IN, out, out),
                said.toString(StandardCharsets.UTF_8));
        one = Shared.start(file, List.of(java.util.Map.entry(Polaris.uri(), warehouse)), "LITE.TEST", "security",
                SIGNS_IN);
    }

    @AfterEach
    void stopped() {
        if (one != null) {
            one.close();
        }
    }

    private static SignIn as(String principal) {
        return new SignIn.Asking(Caller.unproven(principal, "the ticket of " + principal + " was not handed on"));
    }

    /** What {@code query} of {@code model} answers {@code signIn} on the desk's deployment: its lines. */
    private static List<String> asked(String model, String query, SignIn signIn) throws Exception {
        ModelContext ctx = Compiler.compileModel(model);
        StringWriter answer = new StringWriter();
        Execution.runOnProjectDatabases(Compiler.query(ctx, query), LIVE, null, Map.of(), signIn, new Output.Csv(answer),
                new RunControl());
        return answer.toString().lines().toList();
    }

    private List<String> asked(String query, String principal) throws Exception {
        return asked(model("DelegatedKerberos"), query, as(principal));
    }

    /** The entitlements account gives or takes a right, in the SQL a database takes: {@code statement} answers its
     *  first word. */
    private void security(String statement) throws Exception {
        List<String> said = asked("|#SQL{ " + statement + " }#", "security@LITE.TEST");
        assertEquals(statement.substring(0, statement.indexOf(' ')), said.get(said.size() - 1), said.toString());
    }

    /** A person reads the product they were given and is refused the one they were not, and the desk's own tables
     *  until those are given too. Taken away, it is refused again. */
    @Test
    void eachPersonReadsWhatTheyWereGiven() throws Exception {
        DataError nothingYet = assertThrows(DataError.class, () -> asked(PRODUCT, "risk_bob@LITE.TEST"));
        assertTrue(nothingYet.getMessage().contains("permission denied: risk_bob"), nothingYet.getMessage());

        security("GRANT SELECT ON desk__book.ids TO risk_bob");
        assertEquals(List.of("ID", "1", "2", "3"), asked(PRODUCT, "risk_bob@LITE.TEST"));

        DataError notTheirs = assertThrows(DataError.class, () -> asked(PRODUCT, "fin_cat@LITE.TEST"));
        assertTrue(notTheirs.getMessage().contains("permission denied: fin_cat"), notTheirs.getMessage());
        DataError anotherByCase = assertThrows(DataError.class, () -> asked(PRODUCT, "RISK_BOB@LITE.TEST"));
        assertTrue(anotherByCase.getMessage().contains("permission denied: RISK_BOB"), anotherByCase.getMessage());
        DataError notTheTable = assertThrows(DataError.class, () -> asked(TABLE, "risk_bob@LITE.TEST"));
        assertTrue(notTheTable.getMessage().contains("permission denied: risk_bob"), notTheTable.getMessage());

        security("REVOKE SELECT ON desk__book.ids FROM risk_bob");
        assertThrows(DataError.class, () -> asked(PRODUCT, "risk_bob@LITE.TEST"));
    }

    /** One product, two people: each reads their own rows of it, by the product's own text and in a question's. */
    @Test
    void eachPersonReadsTheirOwnRows() throws Exception {
        security("GRANT SELECT ON desk__book.own TO risk_bob");
        security("GRANT SELECT ON desk__book.own TO fin_cat");
        assertEquals(List.of("1", "2", "ID"), asked(OWN, "risk_bob@LITE.TEST").stream().sorted().toList());
        assertEquals(List.of("3", "ID"), asked(OWN, "fin_cat@LITE.TEST").stream().sorted().toList());
        assertEquals(List.of("ID,WHO", "3,fin_cat"), asked(OWN + "->extend(~WHO: x | currentUserId())", "fin_cat@LITE.TEST"));
    }

    /** The server opens its file by its own spelling of it and signs in to its catalog once. A model that spells the
     *  path another way and names another value of the server's environment as the catalog's key is refused, and the
     *  next question is answered as before. */
    @Test
    void oneEngineAndOneSignInHoweverAModelSpellsThem() throws Exception {
        security("GRANT SELECT ON desk__book.ids TO risk_bob");
        assertEquals(List.of("ID", "1", "2", "3"), asked(PRODUCT, "risk_bob@LITE.TEST"));
        String spelled = model("DelegatedKerberos").replace("/lake.duckdb", "/./lake.duckdb").replace("'LAKE_ID'",
                "'OTHER_ID'");
        RuntimeException another = assertThrows(RuntimeException.class,
                () -> asked(spelled, PRODUCT, as("risk_bob@LITE.TEST")));
        assertTrue(String.valueOf(another.getMessage()).contains("sign-in"), String.valueOf(another.getMessage()));
        assertEquals(List.of("ID", "1", "2", "3"), asked(PRODUCT, "risk_bob@LITE.TEST"));
    }

    /** Nobody is answered who did not show who they are: no ticket, one this server does not take, a name of another
     *  realm. */
    @Test
    void nobodyIsAnsweredWhoDidNotSignIn() throws Exception {
        String model = model("DelegatedKerberos");
        security("GRANT SELECT ON desk__book.ids TO risk_bob");
        assertThrows(NotSignedIn.class, () -> asked(model, PRODUCT, null));
        assertThrows(NotSignedIn.class, () -> asked(model, PRODUCT, new SignIn.Asking(Caller.unproven("", "forged"))));
        NotSignedIn elsewhere = assertThrows(NotSignedIn.class, () -> asked(PRODUCT, "risk_bob@OTHER.TEST"));
        assertTrue(elsewhere.getMessage().contains("another realm"), elsewhere.getMessage());
    }

    /** A model names no database inside the server but its one, as the person who asks, and no catalog but the
     *  server's. */
    @Test
    void noOtherDatabaseInsideTheServer() {
        IllegalArgumentException asSomebodyElse = assertThrows(IllegalArgumentException.class,
                () -> asked(model("Test"), PRODUCT, as("risk_bob@LITE.TEST")));
        assertTrue(asSomebodyElse.getMessage().contains("auth: DelegatedKerberos"), asSomebodyElse.getMessage());

        String elsewhere = model("DelegatedKerberos").replace(file.toString().replace('\\', '/'),
                dir.resolve("another.duckdb").toString().replace('\\', '/'));
        IllegalArgumentException anotherFile = assertThrows(IllegalArgumentException.class,
                () -> asked(elsewhere, PRODUCT, as("risk_bob@LITE.TEST")));
        assertTrue(anotherFile.getMessage().contains("that is not its own"), anotherFile.getMessage());

        String anotherCatalog = model("DelegatedKerberos", "http://127.0.0.1:9/catalog", warehouse);
        IllegalArgumentException itsKeyStays = assertThrows(IllegalArgumentException.class,
                () -> asked(anotherCatalog, PRODUCT, as("risk_bob@LITE.TEST")));
        assertTrue(itsKeyStays.getMessage().contains("was not started with"), itsKeyStays.getMessage());
    }
}
