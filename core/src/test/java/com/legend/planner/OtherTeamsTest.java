// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import com.legend.error.LegendCompileException;
import com.legend.executionplan.ExecutionPlan;
import org.junit.jupiter.api.Test;

import java.util.List;

import static com.legend.planner.PublicFileTest.DESK;
import static com.legend.planner.PublicFileTest.FILE;
import static com.legend.planner.PublicFileTest.RISK;
import static com.legend.planner.PublicFileTest.SERVER;
import static com.legend.planner.PublicFileTest.beside;
import static com.legend.planner.PublicFileTest.published;
import static com.legend.planner.PublicFileTest.sql;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a team names of another's, whose file it holds beside its own text (docs/designs/2026-12-29-teams-use-each-others-models.md):
 *  its data space, asked with nowhere to run said; and what is refused, by the way through. */
class OtherTeamsTest {

    private static final String SYMBOLS = "|desk::Position.all()->project(~[s: p|$p.symbol])";

    private static final String RISKS = RISK.formatted(FILE);

    private static final String FROM_DESK = published(DESK.formatted(FILE), "desk::Positions");

    private static void refused(String own, String message) {
        assertEquals(message, said(() -> beside(own, FROM_DESK)));
    }

    /** What {@code refused} says, without the place in the text that it is said of. */
    private static String said(org.junit.jupiter.api.function.Executable refused) {
        return assertThrows(LegendCompileException.class, refused).getMessage().replaceFirst("^.*? \\[\\d+:\\d+] ", "");
    }

    @Test
    void aDataSpaceIsAskedWithNoRuntimeSaid() {
        String asked = sql(Compiler.compileModel(DESK.formatted(FILE)), SYMBOLS + "->withMapping(desk::Held)", "desk::On");
        assertTrue(asked.contains("desk__Book.positions"), asked);
        ModelContext alone = Compiler.compileModel(FROM_DESK);
        ModelContext beside = beside(RISKS, FROM_DESK);
        for (ModelContext ctx : List.of(alone, beside, Compiler.compileModel(List.of(), List.of(PublicFileTest.source("theirs",
                FROM_DESK))), Compiler.compileModel(DESK.formatted(FILE)))) {
            assertEquals(asked, sql(ctx, SYMBOLS + "->from(desk::Positions)", null));
            assertEquals("desk::On", Compiler.query(ctx, SYMBOLS + "->from(desk::Positions)").runtime(null));
        }
        // and where the asker says where
        assertEquals(asked, sql(beside, SYMBOLS + "->from(desk::Positions)", "risk::On"));
        assertEquals(asked, sql(beside, "|let rows = " + SYMBOLS.substring(1) + "; $rows->from(desk::Positions);", null));
        assertEquals("SELECT t0.SYMBOL AS SYMBOL, t0.QTY AS QTY FROM desk__Book.positions AS t0 ORDER BY t0.SYMBOL NULLS LAST",
                sql(beside, "|#P{desk::Book.positions}#", null));
    }

    @Test
    void whereADataSpaceRunsIsNeverGuessed() {
        String second = "###Lakehouse\nDeployment desk::Test { deploys: [ desk::Trades, desk::Book ]; history: desk::TestDb; }\n###Connection\n"
                + "RelationalDatabaseConnection desk::TestDb { store: desk::DB; type: DuckDB; specification: DuckDB { path: '%s'; };"
                + " auth: Test; }";
        String through = SYMBOLS + "->from(desk::Positions)";
        assertEquals("the data product desk::Book, which the query reads, is deployed in more than one database, by desk::On,"
                + " desk::Test: which one it runs on is the caller's to say", said(() -> sql(Compiler.compileModel(
                        DESK.formatted(FILE) + second.formatted("test.duckdb")), through, null)));
        // two deployments of one database are one place
        assertEquals("desk::On", Compiler.query(Compiler.compileModel(DESK.formatted(FILE) + second.formatted("shared.duckdb")),
                through).runtime(null));
        assertEquals("no deployment of the model deploys the data product desk::Book, so which one a query on it runs on is the"
                + " caller's to say", said(() -> sql(Compiler.compileModel(DESK.formatted(FILE).replace(
                        "desk::Book, desk::Unseen ]", "desk::Unseen ]")), through, null)));
    }

    /** A data space that names a runtime runs on it: signed in to by the runtime's own connection, and what lies behind the
     *  product read as it is deployed there. */
    @Test
    void aDataSpaceThatNamesARuntimeRunsOnThatRuntime() {
        String asking = "connections: [ desk::DB: [ c: desk::Asking ] ]; }\n###Connection\nRelationalDatabaseConnection desk::Asking"
                + " { store: desk::DB; " + PublicFileTest.ACCOUNT.replace("DESK", "ASKER").replace("'desk'", "'asker'") + " }";
        String desk = DESK.formatted(PublicFileTest.ACCOUNT).replace("connections: [ desk::DB: [ c: desk::Db ] ]; }", asking);
        ModelContext ctx = Compiler.compileModel(desk);
        String direct = SYMBOLS + "->from(desk::Direct)";
        assertEquals("desk::Rt", Compiler.query(ctx, direct).runtime(null));
        var plan = Compiler.query(ctx, direct).plan(null);
        assertTrue(String.valueOf(plan.sql()).contains("FROM \"DESK__BOOK\".\"POSITIONS\""), plan.sql());
        assertEquals("desk::Asking", signsInAs(plan.plan(), "asker"));
        assertEquals("desk::Db", signsInAs(Compiler.query(ctx, SYMBOLS + "->from(desk::Positions)").plan(null).plan(),
                "desk"));
        String twice = "###Lakehouse\nDeployment desk::Again { deploys: [ desk::Trades, desk::Book ]; history: desk::Db; }\n";
        String elsewhere = desk.replace("'LAKE'; account: 'a'; warehouse: 'WH'; region: 'us-east-2'; role: 'ASKER'",
                "'POND'; account: 'a'; warehouse: 'WH'; region: 'us-east-2'; role: 'ASKER'");
        for (String[] each : List.of(new String[] {desk + twice, "each of desk::On and desk::Again deploys it"}, new String[] {
                desk.replace("desk::Book, desk::Unseen ]", "desk::Unseen ]"), "no deployment of this model deploys it"},
                new String[] {elsewhere, "no deployment of this model deploys it"})) {
            assertEquals("the query reads the data product desk::Book, which reads the ingest desk::Trades, and the runtime"
                    + " desk::Rt does not bind that: the product is then read as it is deployed, and " + each[1] + " in the"
                    + " database of desk::Rt. Say where the question runs by the name of a deployment", said(() ->
                            sql(Compiler.compileModel(each[0]), direct, null)));
        }
    }

    /** The connection of {@code plan}, whose role and user are {@code who}'s, in capitals and in small letters. */
    private static String signsInAs(ExecutionPlan plan, String who) {
        var on = ((ExecutionPlan.Database.Declared) ((ExecutionPlan.TdsResult) plan.root()).sql().target().database())
                .connection();
        assertTrue(on.specification().toString().contains("role=" + who.toUpperCase(java.util.Locale.ROOT)), on.toString());
        assertTrue(on.authentication().toString().contains("publicUserName=" + who), on.toString());
        return on.qualifiedName();
    }

    /** A runtime that binds the tables behind a product works it out from them, whatever is deployed. */
    @Test
    void aRuntimeThatBindsTheTablesReadsThem() {
        String desk = DESK.formatted(FILE) + "###DataProduct\nDataProduct desk::Plain { accessPoints: [ its [ rows:"
                + " LH(|#>{desk::DB.T}#->select(~[ID])) ] ] }\n###Lakehouse\nDeployment desk::Again { deploys: [ desk::Plain ]; history:"
                + " desk::Db; }";
        assertEquals("SELECT t0.ID AS ID FROM T AS t0", sql(Compiler.compileModel(desk), "|#P{desk::Plain.rows}#", "desk::Rt"));
        for (String bound : List.of("desk::Trades: [ c: desk::Db ]", "desk::DB: [ c: desk::Db ]")) {
            assertEquals("SELECT t0.SYMBOL AS SYMBOL, SUM(t0.QTY) AS QTY FROM TRADE AS t0 WHERE t0.LAKE_OUT_ID = 999999999 GROUP BY"
                    + " t0.SYMBOL ORDER BY t0.SYMBOL NULLS LAST", sql(Compiler.compileModel(desk.replace("desk::DB: [ c: desk::Db ]",
                            bound).replace("Database desk::DB (", "Database desk::DB ( include desk::Trades")),
                            "|#P{desk::Book.positions}#", "desk::Rt"));
        }
    }

    /** The table of the page: what is refused, and the way through that each refusal names. */
    @Test
    void whatIsAnotherTeamsOwnIsRefusedByTheWayThrough() {
        String mapping = " names the mapping desk::Held of another team's, which may change as that team likes: name its data space"
                + " instead, desk::Positions: include dataspace desk::Positions in a mapping, ->from(desk::Positions) in a query";
        refused(RISKS.replace("include dataspace desk::Positions", "include mapping desk::Held"), "risk::Joined" + mapping);
        assertEquals("the query" + mapping, said(() -> Compiler.query(beside(RISKS, FROM_DESK),
                SYMBOLS + "->withMapping(desk::Held)")));
        String built = ": what you build runs on a deployment of your own, which reads another team's data product as that team"
                + " deployed it";
        refused(RISKS + "###DataSpace\nDataSpace risk::Space { executionContexts: [ { name: 'm'; mapping: risk::Joined; defaultRuntime:"
                + " desk::On; } ]; defaultExecutionContext: 'm'; }", "risk::Space names the deployment desk::On of another team's" + built);
        refused(RISKS.replace("history: risk::Db", "history: desk::Db"), "risk::On names the connection desk::Db of another team's"
                + built);
        refused(RISKS.replace("deploys: [ risk::Limits ]", "deploys: [ risk::Limits, desk::Book ]"), "risk::On deploys the data product"
                + " desk::Book of another team's, which that team deploys: leave it out of the deploys, and read it as it is");
        // who asks says where, on whichever deployment they have a right on
        assertTrue(sql(beside(RISKS, FROM_DESK), "|#P{desk::Book.positions}#", "desk::On").contains("desk__Book.positions"));
    }

    /** Handed the desk's whole project in the place of its file, a team is held to what it could name of the file. */
    @Test
    void aWholeProjectIsHeldToWhatItsFileWouldGive() {
        String whole = DESK.formatted(FILE);
        String table = ", which may change as that team likes: read its data product instead, desk::Book";
        String limits = "#I{risk::Limits.LIMIT_OF}#->latest()";
        for (String[] each : List.of(new String[] {"#I{desk::Trades.TRADE}#", "the ingest desk::Trades"}, new String[] {
                "#I{desk::Views.BUSY}#", "the ingest desk::Views"}, new String[] {"#>{desk::DB.T}#", "the store desk::DB"})) {
            assertEquals("risk::limits reads " + each[1] + " of another team's" + table, said(() ->
                    beside(RISKS.replace(limits, each[0]), whole)));
            assertEquals("the query reads " + each[1] + " of another team's" + table, said(() ->
                    Compiler.query(beside(RISKS, whole), "|" + each[0])));
        }
        assertEquals("risk::limits reads the data product desk::Unseen of another team's, which none of its data spaces publishes: ask"
                + " its owner for a data space", said(() -> beside(RISKS.replace(limits,
                        "#P{desk::Unseen.trades}#"), whole)));
    }

    /** What a query text of another language reads, the type-checker alone knows. */
    @Test
    void aQueryTextIsHeldToTheSame() {
        String whole = DESK.formatted(FILE) + "###Pure\nfunction desk::busy(): meta::pure::metamodel::relation::Relation<Any>[1] {"
                + " #SQL{ select ID from tb('desk::Trades.TRADE') }# }\n";
        String limits = "#I{risk::Limits.LIMIT_OF}#->latest()";
        for (String[] each : List.of(new String[] {"#SQL{ select ID as SYM, 1 as MOST from tb('desk::Trades.TRADE') }#",
                "the ingest desk::Trades"}, new String[] {"#SQL{ select ID as SYM, 1 as MOST from tb('desk::DB.T') }#",
                        "the store desk::DB"})) {
            ModelContext ctx = beside(RISKS.replace(limits, each[0]), whole);
            for (String asked : List.of("|" + each[0], "|risk::limits()")) {
                String why = said(() -> sql(ctx, asked, "desk::On"));
                assertTrue(why.contains("#SQL{...}# at line ") && why.contains(" reads " + each[1] + " of another team's, which may"
                        + " change as that team likes: read its data product instead, desk::Book"), why);
            }
            assertTrue(Compiler.compileAllBodies(ctx).toString().contains(each[1] + " of another team's"), each[0]);
        }
        // its product is what a text may name, one that a data space publishes
        String read = "select SYMBOL as SYM, 1 as MOST from p('desk::Book.positions')";
        assertTrue(Compiler.compileAllBodies(beside(RISKS.replace(limits, "#SQL{ " + read + " }#"), whole)).isEmpty());
        ModelContext unseen = beside(RISKS.replace(limits, "#SQL{ " + read.replace("Book.positions", "Unseen.trades") + " }#"), whole);
        assertTrue(Compiler.compileAllBodies(unseen).toString().contains(" reads the data product desk::Unseen of another team's,"
                + " which none of its data spaces publishes: ask its owner for a data space"), Compiler.compileAllBodies(unseen).toString());
        // the other team's own text is its to write
        assertTrue(sql(beside(RISKS, whole), "|desk::busy()", "desk::On").contains("FROM TRADE"));
    }

    @Test
    void anElementIsOneTeams() {
        assertEquals("desk::Book is in risk.pure and in theirs.pure, which the project depends on: it is one team's, so"
                + " keep it in one (a team publishes several data spaces in one file)", said(() ->
                        beside(RISKS + "###DataProduct\nDataProduct desk::Book { accessPoints: [ ] }", FROM_DESK)));
        assertEquals("desk::On is in dependency 1 and in dependency 2, which the project depends on: it is one team's, so keep it in one"
                + " (a team publishes several data spaces in one file)", said(() -> Compiler.compileModel(RISKS, List.of(FROM_DESK,
                        FROM_DESK))));
    }

    /** A file is planned where its team deployed it, and nowhere else. */
    @Test
    void aProductByItsColumnsIsReadWhereItIsDeployed() {
        ModelContext ctx = beside(RISK.formatted(SERVER), FROM_DESK);
        assertEquals("the query reads the data product desk::Book, which no deployment of this model deploys on the database of"
                + " risk::On: a product is read as it is deployed, so put it in the deploys of a deployment there, and deploy that",
                said(() -> sql(ctx, "|#P{desk::Book.positions}#", "risk::On")));
        said(() -> AccessPointPlanner.deploy(Compiler.compileModel(FROM_DESK), "desk::On"));
    }
}
