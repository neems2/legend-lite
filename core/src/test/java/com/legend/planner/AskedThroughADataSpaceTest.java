// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import com.legend.error.LegendCompileException;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Objects;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A query asked through a data space, {@code ->from(space)}, and where one runs that is given no place
 *  (docs/designs/2026-12-29-teams-use-each-others-models.md, 4): whoever only asks writes nothing. */
class AskedThroughADataSpaceTest {

    private static final String MODEL = """
            ###Lakehouse
            Ingest desk::Trades Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned [ TRADE( ID: BigInt[1], QTY: BigInt ) pk=[ ID ]; ]
            Ingest risk::Limits Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned [ LIMITED( ID: BigInt[1], MOST: BigInt ) pk=[ ID ]; ]
            Deployment desk::On { deploys: [ desk::Trades, desk::Book ]; history: desk::Db; }
            Deployment risk::On { deploys: [ risk::Limits, risk::Product ]; history: risk::Db; }

            ###DataProduct
            DataProduct desk::Book { accessPoints: [ model Model { mapping: desk::Map; } [ ], its [
              trades: LH(|#I{desk::Trades.TRADE}#->latest()),
              above: LH(n: Integer[1]|#I{desk::Trades.TRADE}#->latest()->filter(t|$t.QTY > $n)) ] ] }
            DataProduct risk::Product { accessPoints: [ its [ limits: LH(|#I{risk::Limits.LIMITED}#->latest()) ] ] }
            DataProduct any::Undeployed { accessPoints: [ its [ limits: LH(|#I{risk::Limits.LIMITED}#->latest()) ] ] }

            ###DataSpace
            DataSpace desk::Space
            {
              executionContexts: [
                { name: 'product'; mappingProvider: desk::Book.model; },
                { name: 'tables'; mapping: desk::Held; defaultRuntime: desk::Rt; }
              ];
              defaultExecutionContext: 'product';
            }
            DataSpace desk::NoDefault { executionContexts: [ { name: 'product'; mappingProvider: desk::Book.model; } ]; }

            ###Pure
            Class desk::Trade { id: Integer[1]; }
            Class <<temporal.processingtemporal>> desk::Dated { id: Integer[1]; }
            function desk::rows(): meta::pure::metamodel::relation::Relation<Any>[1] { #P{desk::Book.trades}# }
            function desk::asked(): meta::pure::metamodel::relation::Relation<Any>[1]
            {
              desk::Trade.all()->project(~[ID: t|$t.id])->from(desk::Space)
            }

            ###Mapping
            Mapping desk::Map
            (
              *desk::Trade: Relation { ~func desk::rows():Relation<Any>[1] id: ID }
              *desk::Dated: Relation { ~func desk::rows():Relation<Any>[1] id: ID }
            )
            Mapping desk::Held ( *desk::Trade: Relational { id: [any::DB]HELD.ID } )

            ###Relational
            Database any::DB ( Table HELD ( ID BIGINT PRIMARY KEY ) )

            ###Runtime
            Runtime desk::Rt { mappings: [ desk::Held ]; connections: [ any::DB: [ c: desk::Db ] ]; }

            ###Connection
            RelationalDatabaseConnection desk::Db { store: any::DB; type: DuckDB; specification: DuckDB { path: 'shared.duckdb'; }; auth: Test; }
            RelationalDatabaseConnection risk::Db { store: any::DB; type: DuckDB; specification: DuckDB { path: 'shared.duckdb'; }; auth: Test; }
            """;

    private static final ModelContext CTX = Compiler.compileModel(MODEL);
    private static final String TRADES = "|desk::Trade.all()->project(~[ID: t|$t.id])";

    private static String sql(ModelContext ctx, String query, @com.legend.base.Nullable String place) {
        return Objects.requireNonNull(Compiler.query(ctx, query).plan(place).sql()).replaceAll("\\s+", " ");
    }

    private static void refused(String words, ModelContext ctx, String query) {
        assertEquals(words, assertThrows(LegendCompileException.class, () -> sql(ctx, query, null)).getMessage());
    }

    @Test
    void itsDefaultContextSaysTheMappingAndItsProductThePlace() {
        String through = sql(CTX, TRADES + "->withMapping(desk::Map)", "desk::On");
        assertEquals("SELECT t0.ID AS ID FROM desk__Book.trades AS t0", through);
        for (String each : List.of("->from(desk::Space)", "->from(desk::Space->get('product'))", "->withMapping(desk::Map)")) {
            assertEquals(through, sql(CTX, TRADES + each, null), each);
        }
        assertEquals(through, sql(CTX, "|let key = 'product'; desk::Trade.all()->project(~[ID: t|$t.id])->from(desk::Space->get($key));",
                null));
        assertEquals("desk::On", Compiler.query(CTX, "|desk::asked()").runtime(null));
        // a team that has a deployment of its own on that database asks there
        assertEquals("risk::On", Compiler.query(CTX, TRADES + "->from(desk::Space)").runtime("risk::On"));
        assertEquals(through, sql(CTX, TRADES + "->from(desk::Space)", "risk::On"));
    }

    @Test
    void aContextThatNamesARuntimeRunsThere() {
        assertEquals("desk::Rt", Compiler.query(CTX, TRADES + "->from(desk::Space->get('tables'))").runtime(null));
        assertEquals(sql(CTX, TRADES + "->from(desk::Held, desk::Rt)", null), sql(CTX, TRADES + "->from(desk::Space->get('tables'))",
                null));
    }

    @Test
    void aProductIsAskedWhereItIsDeployed() {
        assertEquals(sql(CTX, "|#P{desk::Book.trades}#", "desk::On"), sql(CTX, "|#P{desk::Book.trades}#", null));
        assertEquals(sql(CTX, "|#P{desk::Book.above(5)}#", "desk::On"), sql(CTX, "|#P{desk::Book.above(5)}#", null));
        assertEquals("risk::On", Compiler.query(CTX, "|#P{risk::Product.limits}#->select(~[ID])->join(#P{desk::Book.trades}#->rename(~ID,"
                + " ~T), JoinKind.INNER, {l, t|$l.ID == $t.T})").runtime(null));
        refused("no deployment of the model deploys the data product any::Undeployed, so which one a query on it runs on is the"
                + " caller's to say", CTX, "|#P{any::Undeployed.limits}#");
        refused(Compiler.NO_RUNTIME, CTX, TRADES + "->withMapping(desk::Held)");
    }

    /** A product's model may map its classes straight onto the team's own tables: asked through it, a query runs where the
     *  product is deployed, as one that reads its access points does. */
    @Test
    void aProductsModelOverItsOwnTablesIsAskedWhereTheProductIsDeployed() {
        String plain = MODEL.replace("deploys: [ desk::Trades, desk::Book ]", "deploys: [ desk::Trades, desk::Book, desk::Plain ]")
                .replace("DataProduct risk::Product", "DataProduct desk::Plain { accessPoints: [ model Model { mapping: desk::OnTables; } [ ] ] }\n"
                        + "DataProduct risk::Product")
                .replace("DataSpace desk::NoDefault", "DataSpace desk::Tables { executionContexts: [ { name: 'own'; mappingProvider:"
                        + " desk::Plain.model; } ]; defaultExecutionContext: 'own'; }\nDataSpace desk::NoDefault")
                .replace("Mapping desk::Held (", "Mapping desk::OnTables ( *desk::Trade: Relational { ~mainTable [desk::Loaded] TRADE"
                        + " id: [desk::Loaded] TRADE.ID } )\nMapping desk::Held (")
                .replace("Database any::DB (", "Database desk::Loaded ( include Ingest desk::Trades )\nDatabase any::DB (");
        ModelContext ctx = Compiler.compileModel(plain);
        String given = sql(ctx, TRADES + "->withMapping(desk::OnTables)", "desk::On");
        assertTrue(given.contains("FROM") && given.contains("TRADE"), given);
        for (String each : List.of("->from(desk::Tables)", "->from(desk::Tables->get('own'))", "->withMapping(desk::OnTables)")) {
            assertEquals("desk::On", Compiler.query(ctx, TRADES + each).runtime(null), each);
            assertEquals(given, sql(ctx, TRADES + each, null), each);
            assertEquals(List.of("desk::On"), PlanMaker.placesOf(Compiler.query(ctx, TRADES + each)), each);
        }
        // another product of the same model in another database: either's deployment will do, and the caller says which
        ModelContext twice = Compiler.compileModel(plain.replace("DataProduct risk::Product", "DataProduct desk::Trial { accessPoints: ["
                + " model Model { mapping: desk::OnTables; } [ ] ] }\nDataProduct risk::Product").replace("###DataProduct\n",
                        "Deployment desk::Lab { deploys: [ desk::Trades, desk::Trial ]; history: desk::LabDb; }\n\n###DataProduct\n")
                + "\n###Connection\nRelationalDatabaseConnection desk::LabDb { store: any::DB; type: DuckDB; specification: DuckDB {"
                + " path: 'lab.duckdb'; }; auth: Test; }\n");
        for (String each : List.of("->from(desk::Tables)", "->withMapping(desk::OnTables)")) {
            assertEquals(List.of("desk::On", "desk::Lab"), PlanMaker.placesOf(Compiler.query(twice, TRADES + each)), each);
            refused("the data products [desk::Plain, desk::Trial], whose model the query is asked through, are deployed in more"
                    + " than one database, by desk::On, desk::Lab: which one it runs on is the caller's to say", twice, TRADES + each);
            assertEquals(given, sql(twice, TRADES + each, "desk::On"), each);
        }
        // one that no deployment deploys places nothing, and neither does a mapping that is no product's model
        refused(Compiler.NO_RUNTIME, Compiler.compileModel(plain.replace("desk::Book, desk::Plain ]", "desk::Book ]")),
                TRADES + "->from(desk::Tables)");
        refused(Compiler.NO_RUNTIME, ctx, TRADES + "->withMapping(desk::Held)");
    }

    /** A query that reads a product runs where that one is deployed, whatever other product names the mapping it is asked
     *  through: what it reads holds its rows. */
    @Test
    void aProductThatOnlySharesTheMappingPlacesNoQueryThatReadsAnother() {
        ModelContext shared = Compiler.compileModel(MODEL.replace("DataProduct risk::Product", "DataProduct desk::Trial { accessPoints: ["
                + " model Model { mapping: desk::Map; } [ ] ] }\nDataProduct risk::Product").replace("###DataProduct\n",
                        "Deployment desk::Lab { deploys: [ desk::Trial ]; history: desk::LabDb; }\n\n###DataProduct\n")
                + "\n###Connection\nRelationalDatabaseConnection desk::LabDb { store: any::DB; type: DuckDB; specification: DuckDB {"
                + " path: 'lab.duckdb'; }; auth: Test; }\n");
        for (String each : List.of("->from(desk::Space)", "->withMapping(desk::Map)")) {
            assertEquals("desk::On", Compiler.query(shared, TRADES + each).runtime(null), each);
            assertEquals(List.of("desk::On"), PlanMaker.placesOf(Compiler.query(shared, TRADES + each)), each);
            assertEquals(sql(CTX, TRADES + each, null), sql(shared, TRADES + each, null), each);
        }
    }

    @Test
    void anAccessPointIsNamedInSqlText() {
        for (String each : List.of("desk::Book.trades", "desk::Book.above(5)")) {
            assertEquals(sql(CTX, "|#P{" + each + "}#->filter(t|$t.ID > 1)->select(~[ID])", "desk::On"), sql(CTX,
                    "|#SQL{ select \"ID\" from p('" + each + "') where \"ID\" > 1 }#", null), each);
        }
        assertEquals("risk::On", Compiler.query(CTX, "|#SQL{ select l.\"ID\" from p('risk::Product.limits') l join"
                + " p('desk::Book.trades') t on l.\"ID\" = t.\"ID\" }#").runtime(null));
        assertEquals(sql(CTX, "{n: Integer[1]|#P{desk::Book.above($n)}#->select(~[ID])}", null), sql(CTX,
                "{n: Integer[1]|#SQL{ select \"ID\" from p('desk::Book.above($n)') }#}", null));
        for (String[] each : List.of(new String[] {"desk::Book", "an access point is named 'pkg::Product.accessPoint', not 'desk::Book'"},
                new String[] {"desk::Book.none", "the data product desk::Book has no access point 'none': its access points are [trades, above]"},
                new String[] {"desk::Book.above", "the access point desk::Book.above takes 1 value (n), and it is read with no values:"
                        + " write a value for each parameter, in brackets after its name"})) {
            String why = assertThrows(LegendCompileException.class, () -> sql(CTX, "|#SQL{ select \"ID\" from p('" + each[0]
                    + "') }#", null)).getMessage();
            assertTrue(why.endsWith(each[1]), why);
        }
        // a variable of the query that an access point's value reads is one the text reads: named as the translation names
        // a row, it is refused by name where it would be hidden
        for (String each : List.of("n", "r")) {
            String asked = "{" + each + ": Integer[1]|#SQL{ select t.\"ID\" from p('desk::Book.trades') t where exists (select 1 from"
                    + " p('desk::Book.above($" + each + ")') a where a.\"ID\" = t.\"ID\") }#}";
            if (each.equals("n")) {
                assertTrue(sql(CTX, asked, null).contains("EXISTS"), asked);
            } else {
                String hidden = assertThrows(com.legend.error.NotImplementedException.class, () -> sql(CTX, asked, null)).getMessage();
                assertTrue(hidden.endsWith("the variable 'r' is named like a lambda parameter of the island's translation, which would"
                        + " hide it there: rename it"), hidden);
            }
        }
        String why = assertThrows(LegendCompileException.class, () -> sql(CTX, "|#SQL{ insert into p('desk::Book.trades') (\"ID\")"
                + " values (1) }#", "desk::On")).getMessage();
        assertTrue(why.endsWith("INSERT writes a table; a data product's access point is only read"), why);
    }

    @Test
    void whereItIsDeployedInMoreThanOnePlaceTheCallerSaysWhich() {
        String more = MODEL.replace("###DataProduct\n", "Deployment desk::Test { deploys: [ desk::Trades, desk::Book ]; history: desk::%s; }\n"
                + "\n###DataProduct\n") + "\n###Connection\nRelationalDatabaseConnection desk::TestDb { store: any::DB; type: DuckDB;"
                + " specification: DuckDB { path: 'test.duckdb'; }; auth: Test; }\n";
        ModelContext two = Compiler.compileModel(more.formatted("TestDb"));
        String which = "the data product desk::Book, which the query reads, is deployed in more than one database, by desk::On,"
                + " desk::Test: which one it runs on is the caller's to say";
        refused(which, two, TRADES + "->from(desk::Space)");
        refused(which, two, "|#P{desk::Book.trades}#");
        // who asks is told them all, of a class's objects as of rows
        for (String each : List.of("|#P{desk::Book.trades}#", TRADES + "->withMapping(desk::Map)", "|desk::Trade.all()->withMapping(desk::Map)")) {
            assertEquals(List.of("desk::On", "desk::Test"), PlanMaker.placesOf(Compiler.query(two, each)), each);
        }
        assertEquals(List.of(), PlanMaker.placesOf(Compiler.query(two, TRADES + "->withMapping(desk::Held)")));
        // risk's is on one of the two alone, so a query on both runs there
        assertEquals("desk::On", Compiler.query(two, "|#P{desk::Book.trades}#->select(~[ID])->concatenate(#P{risk::Product.limits}#"
                + "->select(~[ID]))").runtime(null));
        ModelContext apart = Compiler.compileModel(more.formatted("TestDb").replace("desk::Test { deploys: [ desk::Trades, desk::Book ]",
                "desk::Test { deploys: [ risk::Limits, risk::Product ]").replace("risk::On { deploys: [ risk::Limits, risk::Product ]",
                "risk::On { deploys: [ risk::Limits ]"));
        refused("the data products [desk::Book, risk::Product], which the query reads, are deployed in no one database", apart,
                "|#P{desk::Book.trades}#->select(~[ID])->concatenate(#P{risk::Product.limits}#->select(~[ID]))");
        // two deployments of one database are one place
        assertEquals("desk::On", Compiler.query(Compiler.compileModel(more.formatted("Db")), "|#P{desk::Book.trades}#").runtime(null));
    }

    @Test
    void itIsNamedWhereverTheClassIsStillOne() {
        for (String each : List.of("", "->filter(t|$t.id > 1)", "->limit(5)")) {
            String at = "|desk::Trade.all()%s" + each + "%s->project(~[ID: t|$t.id])%s";
            String last = sql(CTX, at.formatted("", "", "->from(desk::Space)"), "desk::On");
            assertEquals(last, sql(CTX, at.formatted("->from(desk::Space)", "", ""), null), each);
            assertEquals(last, sql(CTX, at.formatted("", "->from(desk::Space)", ""), null), each);
        }
    }

    /** Which products a query reads is asked before it has a place, and what may be asked of one is its place's to say. */
    @Test
    void aClassWithDatesIsAskedWhereItsProductIsDeployed() {
        ModelContext server = Compiler.compileModel(MODEL.replace("type: DuckDB; specification: DuckDB { path: 'shared.duckdb'; };",
                "type: Postgres; specification: Static { name: 'lake'; host: 'nowhere'; port: 1; };"));
        String rows = "->project(~[ID: t|$t.id])->from(desk::Space)";
        for (String each : List.of("|desk::Dated.all(%2026-12-01)" + rows, "|desk::Dated.allVersions()" + rows,
                "{day: Date[1]|desk::Dated.all($day)" + rows + "}", TRADES + "->from(desk::Space)->concatenate(desk::Dated.all(%2026-12-01)"
                        + rows + ")")) {
            assertEquals("desk::On", Compiler.query(CTX, each).runtime(null), each);
            assertEquals(sql(CTX, each, "desk::On"), sql(CTX, each, null), each);
            String why = assertThrows(com.legend.error.NotImplementedException.class, () -> sql(server, each,
                    null)).getMessage();
            assertTrue(why.startsWith("a class with a date is not read yet from desk::Book.trades, which desk::On deploys: "), why);
        }
        assertEquals(sql(server, "|desk::Dated.all(%latest)" + rows, "desk::On"), sql(server, "|desk::Dated.all(%latest)" + rows, null));
    }

    @Test
    void whatADataSpaceDoesNotSayIsRefusedByName() {
        refused("The data space desk::NoDefault has no default execution context: name the one to ask through,"
                + " ->from(desk::NoDefault->get('...'))", CTX, TRADES + "->from(desk::NoDefault)");
        refused("The key value provided is not present in the dataspace contexts", CTX, TRADES + "->from(desk::Space->get('none'))");
        assertEquals("desk::On", Compiler.query(CTX, TRADES + "->from(desk::NoDefault->get('product'))").runtime(null));
    }
}
