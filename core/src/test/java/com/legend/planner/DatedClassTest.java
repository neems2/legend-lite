// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** A class over an ingest's datasets asked with its dates (register: lakehouse-dated-classes): how a processing date's
 *  batch is looked up, and what is refused by name. What each answers is {@code exec.HistoryDates}'s. */
class DatedClassTest {

    private static final String TEXT = """
            ###Lakehouse
            Ingest t::Feed Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned
            [ POSITION( ID: Varchar(8)[1], QTY: Int ) pk=[ ID ]; TRADE( ID: Varchar(8)[1], POS: Varchar(8), BOOKED: Timestamp ) pk=[ ID ]; ]
            Ingest t::Views [ OPEN( |#I{t::Feed.POSITION}#->latest()->select(~[ID, QTY]) ) pk=[ ID ] writeMode=BatchMilestoned; ]
            Deployment t::OnDuckDb { deploys: [ t::Feed, t::Views ]; history: t::Duck keep [ milestoned: versions ]; }
            Deployment t::OnBigQuery { deploys: [ t::Feed ]; history: t::Big keep [ milestoned: versions ]; }
            Deployment t::Live { deploys: [ t::Feed ]; sources: [ t::World: [ t::Feed ] ]; live: t::Tab keep [ milestoned: current ]; }

            ###Relational
            Database t::DB ( include Ingest t::Feed Join TradePosition(TRADE.POS = POSITION.ID) )

            ###Connection
            RelationalDatabaseConnection t::Duck { store: t::DB; type: DuckDB; specification: DuckDB { path: '/t.duckdb'; }; auth: Test; }
            RelationalDatabaseConnection t::Tab { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            RelationalDatabaseConnection t::World { store: t::Feed; type: Simulated; specification: Simulated { world: 'market'; }; auth: Test; }
            RelationalDatabaseConnection t::Big
            { store: t::DB; type: BigQuery; specification: BigQuery { projectId: 'p'; defaultDataset: 'd'; };
              auth: GCPApplicationDefaultCredentials; }

            ###Pure
            Class <<temporal.processingtemporal>> t::Position { id: String[1]; qty: Integer[0..1]; }
            Class <<temporal.processingtemporal>> t::AtABatch { id: String[1]; }
            Class <<temporal.processingtemporal>> t::OfAView { id: String[0..1]; }
            Class <<temporal.businesstemporal>> t::True { id: String[1]; }
            Class <<temporal.bitemporal>> t::Both { id: String[1]; }
            Class t::Undated { id: String[1]; }
            Class t::Trade { id: String[1]; booked: DateTime[1]; }
            Association t::TradePosition { position: t::Position[0..1]; trades: t::Trade[*]; }
            Association t::TradeTrue { fact: t::True[0..1]; its: t::Trade[*]; }
            function t::open(): meta::pure::metamodel::relation::Relation<Any>[1] { #I{t::Views.OPEN}# }
            function t::first(): meta::pure::metamodel::relation::Relation<Any>[1]
            { #I{t::Feed.POSITION}#->forVectorJSON('{"t__Feed": {"batchId": 1}}') }

            ###Mapping
            Mapping t::M
            (
              t::Position: Relational { ~mainTable [t::DB]POSITION id: [t::DB]POSITION.ID, qty: [t::DB]POSITION.QTY }
              *t::AtABatch: Relation { ~func t::first():Relation<Any>[1] id: ID }
              *t::OfAView: Relation { ~func t::open():Relation<Any>[1] id: ID }
              t::True: Relational { ~mainTable [t::DB]POSITION id: [t::DB]POSITION.ID }
              t::Both: Relational { ~mainTable [t::DB]POSITION id: [t::DB]POSITION.ID }
              t::Undated: Relational { ~mainTable [t::DB]POSITION id: [t::DB]POSITION.ID }
              t::Trade: Relational { ~mainTable [t::DB]TRADE id: [t::DB]TRADE.ID, booked: [t::DB]TRADE.BOOKED }
              t::TradePosition: Relational { AssociationMapping ( position: [t::DB]@TradePosition, trades: [t::DB]@TradePosition ) }
              t::TradeTrue: Relational { AssociationMapping ( fact: [t::DB]@TradePosition, its: [t::DB]@TradePosition ) }
            )

            ###Runtime
            Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::Duck ] ]; }
            """;

    private static final ModelContext MODEL = Compiler.compileModel(TEXT);

    private static String planned(String query, String where) {
        return Compiler.query(MODEL, "|" + query + "->from(t::M, t::RT)").plan(where).sql();
    }

    private static void refused(String query, String where, String why) {
        String said = String.valueOf(assertThrows(RuntimeException.class, () -> planned(query, where), query)
                .getMessage());
        assertTrue(said.contains(why), query + ": " + said);
    }

    private static final String ID = "->project(~[id: x|$x.id])";

    /** Snowflake passes over the files of a table that a batch leaves out where the lookup is a value by itself, and
     *  reads every one where something is worked out around it. */
    @Test
    void theBatchIsLookedUpOnceAndStandsByItself() {
        String sql = planned("t::Position.all(%2026-12-01)" + ID, "t::OnDuckDb");
        assertEquals(1, sql.split("FROM batch_metadata", -1).length - 1, sql);
        assertTrue(sql.contains("LAKE_IN_ID <= (SELECT * FROM __let0") && sql.contains("LAKE_OUT_ID >= (SELECT * FROM __let0"),
                sql);
        String latest = planned("t::Position.all(%latest)" + ID, "t::OnDuckDb");
        assertFalse(latest.contains("batch_metadata"), latest);
        assertTrue(latest.contains("LAKE_OUT_ID = 999999999"), latest);
        for (String every : new String[]{"t::Undated.all()", "t::Position.allVersions()"}) {
            assertFalse(planned(every + ID, "t::OnDuckDb").contains("WHERE"), every);
            assertFalse(planned(every + ID, "t::Live").contains("WHERE"), every);
        }
    }

    /** A function's own join is of the rows its class is mapped to, whatever is made of them after it: each dataset is
     *  read at the date, once. */
    @Test
    void aFunctionsJoinIsReadAtTheDate() {
        String join = "#I{t::Feed.POSITION}#->select(~[ID, QTY])->join(#I{t::Feed.TRADE}#->latest()->select(~[POS]),"
                + " JoinKind.INNER, {a, b|$a.ID == $b.POS})";
        for (String after : new String[]{"", "->extend(~N: r|$r.QTY->toOne() + 1)", "->rename(~QTY, ~N)", "->sort(~ID->ascending())",
                "->limit(3)", "->extend(over(~ID), ~N: {p, w, r|$p->rowNumber($r)})"}) {
            ModelContext model = Compiler.compileModel(TEXT.replace("#I{t::Views.OPEN}# }", join + after + " }"));
            for (String date : new String[]{"%2026-12-01", "%latest", "%2026-12-01, %2026-12-02"}) {
                String sql = Compiler.query(model, "|t::OfAView.all(" + date + ")" + ID + "->from(t::M, t::RT)").plan(
                        "t::OnDuckDb").sql();
                assertTrue(sql.split("LAKE_OUT_ID (>=|=) ", -1).length > 2, after + ", " + date + ": " + sql);
            }
        }
    }

    private static ModelContext ofAProduct(String function) {
        return Compiler.compileModel("""
                ###Lakehouse
                Ingest t::Feed Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned
                [ POSITION( ID: Varchar(8)[1], QTY: Int ) pk=[ ID ]; TRADE( ID: Varchar(8)[1], POS: Varchar(8) ) pk=[ ID ]; ]
                Ingest t::Log Delta<CSV(parseHeader=true, quoteCharacter='"')> writeMode=AppendOnly [ NOTE( ID: Varchar(8) ); ]
                Ingest t::Views [ OPEN( |#I{t::Feed.POSITION}#->latest()->select(~[ID, QTY]) ) pk=[ ID ] writeMode=BatchMilestoned; ]
                Deployment t::On { deploys: [ t::Feed, t::Log, t::Views, t::Desk ]; history: t::Server keep [ appended: all, milestoned: versions ]; }

                ###DataProduct
                DataProduct t::Desk { accessPoints: [ g [ first: LH(|#I{t::Feed.POSITION}#->latest()), all: LH(|#I{t::Feed.POSITION}#), rows: LH(|%s) ] ] }

                ###Relational
                Database t::DB ( )

                ###Connection
                RelationalDatabaseConnection t::Server { store: t::DB; type: Postgres;
                  specification: Static { name: 'lake'; host: 'localhost'; port: 5432; }; auth: DelegatedKerberos; }

                ###Pure
                Class <<temporal.processingtemporal>> t::Row { id: String[0..1]; }
                Class <<temporal.businesstemporal>> t::True { id: String[0..1]; }
                Class <<temporal.bitemporal>> t::Both { id: String[0..1]; }
                function t::rows(): meta::pure::metamodel::relation::Relation<Any>[1] { #P{t::Desk.rows}# }

                ###Mapping
                Mapping t::M
                (
                  *t::Row: Relation { ~func t::rows():Relation<Any>[1] id: ID }
                  *t::True: Relation { ~func t::rows():Relation<Any>[1] id: ID }
                  *t::Both: Relation { ~func t::rows():Relation<Any>[1] id: ID }
                )
                """.formatted(function));
    }

    private static String ofTheProduct(ModelContext model, String query) {
        return Compiler.query(model, "|" + query + ID + "->withMapping(t::M)").plan("t::On").sql();
    }

    /** A class over a data product that is read as it is deployed is answered at {@code %latest} by what is deployed as the
     *  access point where its function reads every dataset as it is known now, and by its second form far ahead where one is
     *  read otherwise, or where that is not seen; at a past date by its second form. */
    @Test
    void aProductIsReadByItsSecondFormWhereItDoesNotGiveWhatIsAsked() {
        String feed = "#I{t::Feed.POSITION}#";
        String joined = "->select(~[ID])->join(#I{t::Feed.TRADE}#%s->select(~[POS]), JoinKind.INNER, {a, b|$a.ID == $b.POS})";
        String form = "SELECT \"t0\".id AS \"id\" FROM t__desk.rows_as_of(CAST(DATE '%s' AS TIMESTAMP)) AS \"t0\"";
        for (String now : new String[]{feed + "->latest()", feed + "->filter(r|$r.QTY > 1)->latest()", feed + "->select(~[ID, LAKE_OUT_ID])->latest()",
                feed + "->latest()->filter(r|$r.QTY > 1)->extend(~N: r|$r.QTY->toOne() + 1)->select(~[ID, N])->limit(3)",
                feed + "->latest()" + joined.formatted("->latest()"), "#I{t::Views.OPEN}#->latest()", "#P{t::Desk.first}#->select(~[ID])",
                feed + "->latest()->extend(over(~ID), ~N: {p, w, r|$p->rowNumber($r)})"}) {
            ModelContext model = ofAProduct(now);
            for (String asked : new String[]{"t::Row.all(%latest)", "t::Row.allVersions()"}) {
                assertEquals("SELECT \"t0\".id AS \"id\" FROM t__desk.rows AS \"t0\"", ofTheProduct(model, asked).replaceAll("\\s+", " "), now);
            }
            assertEquals(form.formatted("2026-12-01"), ofTheProduct(model, "t::Row.all(%2026-12-01)").replaceAll("\\s+", " "), now);
            refusedOfTheProduct(model, "t::Row.all(%2026-12-01, %2026-12-02)", "t::Desk.rows is read as it was known at one time, and not"
                    + " between two");
            refusedOfTheProduct(model, "t::True.all(%latest)", "'t::True' is asked with a business date, and t::Desk.rows keeps none");
            refusedOfTheProduct(model, "t::Both.all(%latest, %latest)", "'t::Both' is asked with a business date, and t::Desk.rows keeps none");
        }
        ModelContext latest = ofAProduct(feed + "->latest()");
        for (String times : new String[]{"->project(~[a: x|$x.milestoning.in])", "->filter(x|$x.milestoning.out == %2026-01-01)" + ID}) {
            String said = String.valueOf(assertThrows(com.legend.error.NotImplementedException.class, () -> Compiler.query(latest,
                    "|t::Row.all(%latest)" + times + "->withMapping(t::M)").plan("t::On"), times).getMessage());
            assertTrue(said.contains("which keeps the numbers of the batches a row came in with and stood until"), said);
        }
        for (String not : new String[]{feed, feed + "->select(~[ID])->limit(3)", feed + "->filter(r|$r.LAKE_OUT_ID > 3)", "#I{t::Views.OPEN}#",
                feed + "->latest()" + joined.formatted(""), feed + joined.formatted("->latest()"), "#P{t::Desk.all}#->select(~[ID])", "#I{t::Log.NOTE}#",
                feed + "->limit(3)->latest()", feed + "->forVectorJSON('{\"t__Feed\": {\"batchId\": 1}}')"}) {
            ModelContext model = ofAProduct(not);
            assertEquals(form.formatted("9999-12-31"), ofTheProduct(model, "t::Row.all(%latest)").replaceAll("\\s+", " "), not);
            assertEquals(form.formatted("2026-12-01"), ofTheProduct(model, "t::Row.all(%2026-12-01)").replaceAll("\\s+", " "), not);
        }
    }

    private static void refusedOfTheProduct(ModelContext model, String query, String why) {
        String said = String.valueOf(assertThrows(com.legend.error.NotImplementedException.class, () -> ofTheProduct(model, query), query).getMessage());
        assertTrue(said.startsWith(why), query + ": " + said);
    }

    /** What a table's columns hold is what it declares, whatever they are called. */
    @Test
    void aTableOfTimesKeepsThemUnderTheBatchesNames() {
        ModelContext model = Compiler.compileModel("""
                ###Relational
                Database t::DB ( Table OWN ( milestoning( processing(PROCESSING_IN = LAKE_IN_ID, PROCESSING_OUT = LAKE_OUT_ID) )
                  ID VARCHAR(8) PRIMARY KEY, LAKE_IN_ID TIMESTAMP, LAKE_OUT_ID TIMESTAMP ) )
                ###Connection
                RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { path: '/t.duckdb'; }; auth: Test; }
                ###Pure
                Class <<temporal.processingtemporal>> t::Own { id: String[1]; }
                ###Mapping
                Mapping t::M ( t::Own: Relational { ~mainTable [t::DB]OWN id: [t::DB]OWN.ID } )
                ###Runtime
                Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ] ]; }
                """);
        for (String asked : new String[]{"t::Own.all(%2026-12-01)->project(~[i: x|$x.milestoning.in])",
                "t::Own.allVersions()->project(~[i: x|$x.processingDate])"}) {
            String sql = Compiler.query(model, "|" + asked + "->from(t::M, t::RT)").plan("t::RT").sql();
            assertTrue(sql.contains("LAKE_IN_ID AS i"), sql);
        }
    }

    /** Along a link as at the class itself, {@code %latest} of a table that does not say what it writes for no end is
     *  refused, whichever of the two dates it is and whatever the other. */
    @Test
    void latestOfATableThatDeclaresNoEndIsRefused() {
        ModelContext model = Compiler.compileModel("""
                ###Relational
                Database t::DB ( Table OWN ( milestoning( processing(PROCESSING_IN = I, PROCESSING_OUT = O), business(BUS_FROM = F, BUS_THRU = T) )
                  ID VARCHAR(8) PRIMARY KEY, I TIMESTAMP, O TIMESTAMP, F TIMESTAMP, T TIMESTAMP )
                  Table TRADE ( ID VARCHAR(8) PRIMARY KEY, OWN VARCHAR(8), DAY DATE ) Join Its(TRADE.OWN = OWN.ID) )
                ###Connection
                RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { path: '/t.duckdb'; }; auth: Test; }
                ###Pure
                Class <<temporal.bitemporal>> t::Own { id: String[1]; }
                Class t::Trade { id: String[1]; day: StrictDate[1]; }
                Association t::Its { own: t::Own[0..1]; trades: t::Trade[*]; }
                ###Mapping
                Mapping t::M ( t::Own: Relational { ~mainTable [t::DB]OWN id: [t::DB]OWN.ID }
                  t::Trade: Relational { ~mainTable [t::DB]TRADE id: [t::DB]TRADE.ID, day: [t::DB]TRADE.DAY }
                  t::Its: Relational { AssociationMapping ( own: [t::DB]@Its, trades: [t::DB]@Its ) } )
                ###Runtime
                Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ] ]; }
                """);
        for (String asked : new String[]{"t::Trade.all()->project(~[i: x|$x.own(%latest, $x.day).id])",
                "t::Trade.all()->project(~[i: x|$x.own($x.day, %latest).id])", "t::Own.all(%latest, %2026-12-01)" + ID}) {
            String said = String.valueOf(assertThrows(RuntimeException.class, () -> Compiler.query(model, "|" + asked
                    + "->from(t::M, t::RT)").plan("t::RT"), asked).getMessage());
            assertTrue(said.contains("requires table 'OWN' to specify a milestoning 'INFINITY_DATE'"), asked + ": " + said);
        }
    }

    @Test
    void aViewIsReadAtItsOwnIngestsBatch() {
        String sql = planned("t::OfAView.all(%2026-12-01)" + ID, "t::OnDuckDb");
        assertTrue(sql.contains("= 't::Views'") && sql.contains("LAKE_IN_ID <= "), sql);
        refused("t::OfAView.all(%2026-12-01)->project(~[id: x|$x.milestoning.in])", "t::OnDuckDb", "'in' of ");
    }

    @Test
    void aBusinessDateIsRefused() {
        String why = "is asked with a business date, and the dataset POSITION of t::DB keeps none";
        refused("t::True.all(%2026-12-01)" + ID, "t::OnDuckDb", why);
        refused("t::True.all(%latest)" + ID, "t::OnDuckDb", why);
        refused("t::True.all(%2026-12-01, %2026-12-02)" + ID, "t::OnDuckDb", why);
        refused("t::Both.all(%2026-12-01, %2026-12-02)" + ID, "t::OnDuckDb", why);
        refused("t::Trade.all()->project(~[id: x|$x.fact(%2026-12-01).id])", "t::OnDuckDb", why);
        refused("t::Trade.all()->project(~[id: x|$x.fact($x.booked).id])", "t::OnDuckDb", "keeps none");
    }

    @Test
    void aDateOfEachRowsOwnIsRefused() {
        String why = "a processing date that is each row's own is not read yet from the dataset POSITION of t::DB";
        refused("t::Trade.all()->project(~[id: x|$x.position($x.booked).id])", "t::OnDuckDb", why);
        refused("t::Trade.all()->filter(x|$x.position($x.booked).qty > 1)->project(~[id: x|$x.id])", "t::OnDuckDb", why);
        refused("t::Trade.all()->project(~[id: x|$x.position($x.booked->adjust(1, DurationUnit.DAYS)).id])", "t::OnDuckDb", why);
    }

    /** A business date that each row gives is asked where the rows that are linked to say the days they hold on. Rows that are
     *  joined, ranked or read for one day are refused: they would be of other days too. */
    @Test
    void aBusinessDateOfEachRowsOwnIsAskedOfRowsThatSayTheirDays() {
        String held = "#I{t::Feed.HELD}#", now = held + "->latest()->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])";
        String join = "->join(#I{t::Feed.PRICE}#->latest()->select(~[ID, PX, LAKE_FROM, LAKE_THRU])->rename(~ID, ~I2)->rename(~LAKE_FROM, ~F2)"
                + "->rename(~LAKE_THRU, ~T2), JoinKind.INNER, {a, b|($a.ID == $b.I2)%s})";
        for (String function : new String[]{now, now + "->filter(r|$r.QTY > 1)", now + "->extend(over(~ID, ~LAKE_FROM->ascending()),"
                + " ~WAS: {p, w, r|$p->lag($r).QTY})"}) {
            assertTrue(linked(function).contains("LAKE_FROM"), function);
        }
        String oneDay = "'t::Held' is asked between two business dates, or with one that is each row's own, and what it is mapped to gives"
                + " the rows of one day (it asks asOf(%latest))";
        String ofOthers = "'t::Held' is asked with a business date that is each row's own, and what it is mapped to does not show"
                + " LAKE_FROM and LAKE_THRU of all that it reads";
        java.util.Map.of(held + "->asOf(%latest)->select(~[ID, QTY])", oneDay, now + join.formatted(""), ofOthers,
                now + "->extend(over(~QTY->descending()), ~PLACE: {p, w, r|$p->rank($w, $r)})", ofOthers, now + "->select(~[ID, QTY])",
                ofOthers).forEach((function, why) -> {
                    String said = String.valueOf(assertThrows(com.legend.error.NotImplementedException.class, () -> linked(function),
                            function).getMessage());
                    assertTrue(said.startsWith(why), function + ": " + said);
                });
    }

    /** Rows that have no days, joined by the days of others, are asked for a day by those; a row that is kept with none beside it
     *  has none to be asked by. */
    @Test
    void rowsJoinedByTheirDaysToRowsThatHaveNoneAreOfNoDay() {
        String join = "#I{t::Deals.DEAL}#->latest()->rename(~ID, ~ITS)->join(#I{t::Feed.HELD}#->latest()->select(~[ID, QTY, LAKE_FROM,"
                + " LAKE_THRU]), JoinKind.%s, {a, b|($a.ITS == $b.ID) && ($b.LAKE_FROM->datePart() <= $a.DAY)"
                + " && ($b.LAKE_THRU->datePart() > $a.DAY)})->select(~[ID, QTY, LAKE_FROM, LAKE_THRU])";
        String asked = "|t::Held.all(%2026-11-25)->project(~[id: h|$h.id, qty: h|$h.qty])->withMapping(t::M)";
        assertTrue(over(join.formatted("INNER"), asked).contains("LAKE_FROM"));
        String said = String.valueOf(assertThrows(com.legend.error.NotImplementedException.class, () -> over(join.formatted(
                "LEFT"), asked)).getMessage());
        assertTrue(said.startsWith("'t::Held' is asked with a business date, and what it is mapped to shows LAKE_FROM and LAKE_THRU of"
                + " rows that a join may leave out, and picks those by their days"), said);
    }

    /** The statement of a trade beside what was held on its own day, by a class that {@code function} is mapped to. */
    private static String linked(String function) {
        return over(function, "|t::Deal.all()->project(~[no: d|$d.no, qty: d|$d.held($d.day).qty])->withMapping(t::M)");
    }

    private static String over(String function, String query) {
        return Compiler.query(Compiler.compileModel("""
                ###Lakehouse
                Ingest t::Feed Delta<CSV(parseHeader=true, quoteCharacter='"')> businessTemporalField=AS_OF writeMode=BatchMilestonedBusinessTemporal
                [ HELD( ID: Varchar(8)[1], AS_OF: StrictDate[1], QTY: Int ) pk=[ ID ]; PRICE( ID: Varchar(8)[1], AS_OF: StrictDate[1], PX: Int ) pk=[ ID ]; ]
                Ingest t::Deals Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned
                [ DEAL( NO: Varchar(8)[1], ID: Varchar(8)[1], DAY: StrictDate[1] ) pk=[ NO ]; ]
                Deployment t::On { deploys: [ t::Feed, t::Deals ]; history: t::Duck keep [ milestoned: versions ]; }
                ###Relational
                Database t::DB ( )
                ###Connection
                RelationalDatabaseConnection t::Duck { store: t::DB; type: DuckDB; specification: DuckDB { path: '/t.duckdb'; }; auth: Test; }
                ###Pure
                Class t::Deal { no: String[1]; id: String[1]; day: StrictDate[1]; }
                Class <<temporal.businesstemporal>> t::Held { id: String[1]; qty: Integer[0..1]; }
                Association t::Its { deals: t::Deal[*]; held: t::Held[0..1]; }
                function t::deals(): meta::pure::metamodel::relation::Relation<Any>[1] { #I{t::Deals.DEAL}#->latest() }
                function t::held(): meta::pure::metamodel::relation::Relation<Any>[1] { %s }
                ###Mapping
                Mapping t::M
                (
                  *t::Deal: Relation { ~func t::deals():Relation<Any>[1] no: NO, id: ID, day: DAY }
                  *t::Held: Relation { ~func t::held():Relation<Any>[1] id: ID, qty: QTY }
                  t::Its: XStore { held[t_Deal, t_Held]: $this.id == $that.id }
                )
                """.formatted(function)), query).plan("t::On").sql();
    }

    @Test
    void theTimesARowWasKnownAreRefused() {
        refused("t::Position.all(%2026-12-01)->project(~[id: x|$x.milestoning.in])", "t::OnDuckDb", "'in' of ");
        refused("t::Position.allVersions()->project(~[id: x|$x.milestoning.out])", "t::OnDuckDb", "'out' of ");
        refused("t::Position.allVersions()->project(~[id: x|$x.processingDate])", "t::OnDuckDb", "'processingDate' of ");
        refused("t::Trade.all()->project(~[id: x|$x.position(%latest).milestoning.in])", "t::OnDuckDb", "'in' of ");
        assertTrue(planned("t::Position.all(%2026-12-01)->project(~[id: x|$x.processingDate])", "t::OnDuckDb").contains(
                "2026-12-01"), "the date asked is the object's");
    }

    @Test
    void whatIsNotReadAtADateIsRefused() {
        refused("t::Position.all(%2026-12)" + ID, "t::OnDuckDb", "names no day");
        refused("t::Position.all(%2026-12-01, %latest)" + ID, "t::OnDuckDb", "%latest");
        refused("t::AtABatch.all(%2026-12-01)" + ID, "t::OnDuckDb", "reads the dataset POSITION of t::Feed as of a batch");
    }

    /** Only a history target holds a dataset's batches; and nothing of it is tried on BigQuery. */
    @Test
    void onlyAHistoryTargetAnswers() {
        for (String date : new String[]{"%2026-12-01", "%latest"}) {
            String asked = "t::Position.all(" + date + ")" + ID;
            refused(asked, "t::Live", "which keeps the current rows alone");
            refused(asked, "t::RT", "'t::RT' is no deployment");
            refused(asked, "t::OnBigQuery", "which lite does not do on BigQuery yet");
        }
    }
}
