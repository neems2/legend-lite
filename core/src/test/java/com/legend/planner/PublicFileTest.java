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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** What a team hands to others (docs/designs/2026-12-29-teams-use-each-others-models.md): its data space and what that reaches,
 *  its product by its columns, and nothing of how those are made. Beside another team's own text it answers as the whole model
 *  does. */
class PublicFileTest {

    static final String FILE = "type: DuckDB; specification: DuckDB { path: 'shared.duckdb'; }; auth: Test;";
    static final String SERVER = "type: Postgres; specification: Static { name: 'lake'; host: 'db'; port: 5432; }; auth: Test;";
    static final String ACCOUNT = "type: Snowflake; specification: Snowflake { name: 'LAKE'; account: 'a'; warehouse: 'WH';"
            + " region: 'us-east-2'; role: 'DESK'; }; auth: SnowflakePublic { publicUserName: 'desk'; privateKeyVaultReference:"
            + " 'desk_key'; passPhraseVaultReference: 'desk_phrase'; };";

    /** The desk's whole project: its connection's body at {@code %s}. */
    static final String DESK = """
            ###Lakehouse
            Ingest desk::Trades Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned
            [ TRADE( ID: Varchar(20)[1], SYMBOL: Varchar(12)[1], QTY: BigInt[1], PX: Decimal(18,4)[1] ) pk=[ ID ]; ]
            Ingest desk::Views
            [ BUSY( |#P{desk::Book.positions}#->select(~[SYMBOL]) ) pk=[ SYMBOL ] writeMode=BatchMilestoned; ]
            Deployment desk::On { deploys: [ desk::Trades, desk::Views, desk::Book, desk::Unseen ]; history: desk::Db; }

            ###DataProduct
            DataProduct desk::Book
            {
              title: 'Book'
              accessPoints: [
                model ('Its classes') Model { mapping: desk::Held; } [ ],
                inside ('For the desk') Model { mapping: desk::Loaded; } [ ],
                tables ('Its tables') [
                  positions ('What is held'): LH(|#I{desk::Trades.TRADE}#->latest()->groupBy(~[SYMBOL], ~[QTY: t|$t.QTY : y|$y->sum()])
                    ->sort(ascending(~SYMBOL))),
                  trades_of ('The trades of a symbol'): LH(symbol: String[1]|#I{desk::Trades.TRADE}#->latest()
                    ->filter(t|$t.SYMBOL == $symbol)->select(~[ID, PX])),
                  mine: LH(|#I{desk::Trades.TRADE}#->latest()->filter(t|$t.ID == currentUserId())->select(~[ID])),
                  since: LH(|#I{desk::Trades.TRADE}#->latest()->extend(~[AT: t|today(), WORTH: t|$t.PX * $t.QTY])
                    ->select(~[ID, PX, AT, WORTH]))
                ]
              ]
            }
            DataProduct desk::Unseen { accessPoints: [ its [ trades: LH(|#I{desk::Trades.TRADE}#->latest()) ] ] }

            ###DataSpace
            DataSpace desk::Positions
            {
              executionContexts: [ { name: 'model'; mappingProvider: desk::Book.model; } ];
              defaultExecutionContext: 'model';
            }
            DataSpace desk::Direct
            {
              executionContexts: [ { name: 'model'; mapping: desk::Held; defaultRuntime: desk::Rt; } ];
              defaultExecutionContext: 'model';
            }

            ###Pure
            import desk::*;
            Enum desk::Side { BUY, SELL }
            Class desk::Position { symbol: String[1]; qty: Integer[1]; side: Side[1]; }
            Class desk::Trade { id: String[1]; }
            Association desk::Position_Trade { position: Position[1]; trades: Trade[*]; }
            function desk::positions(): meta::pure::metamodel::relation::Relation<Any>[1] { #P{desk::Book.positions}# }
            function desk::loaded(): meta::pure::metamodel::relation::Relation<Any>[1] { #I{desk::Trades.TRADE}# }
            function desk::secret(n: Integer[1]): Integer[1] { $n * 7 }

            ###Mapping
            Mapping desk::Held ( *desk::Position: Relation { ~func desk::positions():Relation<Any>[1]
              symbol: SYMBOL, qty: QTY, side: if($src.QTY > 0, |desk::Side.BUY, |desk::Side.SELL) } )
            Mapping desk::Loaded ( *desk::Trade: Relation { ~func desk::loaded():Relation<Any>[1] id: ID } )

            ###Relational
            Database desk::DB ( Table T ( ID INTEGER ) )

            ###Runtime
            Runtime desk::Rt { mappings: [ desk::Held ]; connections: [ desk::DB: [ c: desk::Db ] ]; }

            ###Connection
            RelationalDatabaseConnection desk::Db { store: desk::DB; %s }
            """;

    /** Another team's own text, which names the desk's data space, class and product, and holds nothing of the desk's. */
    static final String RISK = """
            ###Lakehouse
            Ingest risk::Limits Snapshot<CSV(parseHeader=true, quoteCharacter='"')> writeMode=BatchMilestoned
            [ LIMIT_OF( SYM: Varchar(12)[1], MOST: BigInt[1] ) pk=[ SYM ]; ]
            Deployment risk::On { deploys: [ risk::Limits ]; history: risk::Db; }

            ###Pure
            Class risk::Limit { symbol: String[1]; most: Integer[1]; }
            Association risk::Position_Limit { position: desk::Position[0..1]; limit: risk::Limit[0..1]; }
            function risk::limits(): meta::pure::metamodel::relation::Relation<Any>[1] { #I{risk::Limits.LIMIT_OF}#->latest() }

            ###Mapping
            Mapping risk::Limited ( *risk::Limit: Relation { ~func risk::limits():Relation<Any>[1] symbol: SYM, most: MOST } )
            Mapping risk::Joined
            (
              include dataspace desk::Positions
              include mapping risk::Limited
              risk::Position_Limit: ModelJoin
              { {position: desk::Position[1], limit: risk::Limit[1]|$position.symbol == $limit.symbol} }
            )

            ###Connection
            RelationalDatabaseConnection risk::Db { %s }
            """;

    static Compiler.ModelSource source(String name, String text) {
        return new Compiler.ModelSource(name, text);
    }

    static String published(String project, String... dataSpaces) {
        return PublicFile.of(List.of(source("desk.pure", project)), List.of(), List.of(dataSpaces));
    }

    static ModelContext beside(String own, String... files) {
        return Compiler.compileModel(List.of(source("risk.pure", own)), java.util.Arrays.stream(files).map(f ->
                source("theirs.pure", f)).toList());
    }

    static String sql(ModelContext ctx, String query, String on) {
        return Objects.requireNonNull(Compiler.query(ctx, query).plan(on).sql()).replaceAll("\\s+", " ");
    }

    @Test
    void itHoldsWhatItsDataSpaceReachesAndNoMore() {
        assertEquals("""
                // What desk::Positions gives to other teams, as legend-lite wrote it from this team's project. Do not edit it: have it written again.
                // Hand it over as a dependency, a file beside your own text: --dependency FILE in a command, dependencies=[TEXT] in Python.

                ###Lakehouse
                Deployment desk::On
                {
                  deploys: [ desk::Book ];
                  history: desk::Db;
                }


                ###DataProduct
                DataProduct desk::Book
                {
                  title: 'Book'
                  accessPoints: [
                    model ('Its classes') Model { mapping: desk::Held; } [

                    ],
                    tables ('Its tables') [
                      positions <<desk::BookPublished.sameForEveryReader, desk::BookPublished.sameAtEveryTime, desk::BookPublished.sameEachRead, desk::BookPublished.latestRows>> ('What is held'): LH(|[]->cast(@meta::pure::metamodel::relation::Relation<(SYMBOL:String[1], QTY:Integer[1])>)->toOne()->sort([~SYMBOL->ascending(NullOrder.LAST)])),
                      trades_of <<desk::BookPublished.sameForEveryReader, desk::BookPublished.sameAtEveryTime, desk::BookPublished.sameEachRead, desk::BookPublished.latestRows>> ('The trades of a symbol'): LH(symbol: meta::pure::metamodel::type::String[1]|[]->cast(@meta::pure::metamodel::relation::Relation<(ID:String[1], PX:Numeric(18,4)[1])>)->toOne()),
                      mine <<desk::BookPublished.differsByReader, desk::BookPublished.sameAtEveryTime, desk::BookPublished.sameEachRead, desk::BookPublished.latestRows>>: LH(|[]->cast(@meta::pure::metamodel::relation::Relation<(ID:String[1])>)->toOne()),
                      since <<desk::BookPublished.sameForEveryReader, desk::BookPublished.differsByTime, desk::BookPublished.sameEachRead, desk::BookPublished.latestRows>>: LH(|[]->cast(@meta::pure::metamodel::relation::Relation<(ID:String[1], PX:Numeric(18,4)[1], AT:StrictDate[1], WORTH:Numeric(37,4)[1])>)->toOne()->cast(@meta::pure::metamodel::relation::Relation<(ID:String[1], PX:Numeric(18,4)[1], AT:StrictDate[1], WORTH:Decimal[1])>))
                    ]
                  ]
                }


                ###DataSpace
                DataSpace desk::Positions
                {
                  executionContexts:
                  [
                    {
                      name: 'model';
                      mappingProvider: desk::Book.model;
                    }
                  ];
                  defaultExecutionContext: 'model';
                }


                ###Pure
                import desk::*;
                Enum desk::Side
                {
                  BUY,
                  SELL
                }

                Class desk::Position
                {
                  symbol: String[1];
                  qty: Integer[1];
                  side: Side[1];
                }

                function desk::positions(): meta::pure::metamodel::relation::Relation<Any>[1]
                {
                  #P{desk::Book.positions}#
                }


                ###Mapping
                Mapping desk::Held
                (
                  *desk::Position: Relation
                  {
                    ~func desk::positions():Relation<Any>[1]
                    symbol: SYMBOL,
                    qty: QTY,
                    side: if($src.QTY > 0, |desk::Side.BUY, |desk::Side.SELL)
                  }
                )


                ###Connection
                RelationalDatabaseConnection desk::Db
                {
                  type: DuckDB;
                  specification: DuckDB
                  {
                    path: 'shared.duckdb';
                  };
                  auth: Test;
                }


                ###Pure
                Profile desk::BookPublished
                {
                  stereotypes: [sameForEveryReader, differsByReader, sameAtEveryTime, differsByTime, sameEachRead, differsEachRead, latestRows, notOnlyLatestRows];
                }

                """, published(DESK.formatted(FILE), "desk::Positions"));
    }

    @Test
    void besideAnothersTextItAnswersAsTheWholeModelDoes() {
        for (String on : List.of(FILE, SERVER, ACCOUNT)) {
            String desk = DESK.formatted(on);
            String risk = RISK.formatted(on);
            ModelContext whole = Compiler.compileModel(desk + risk);
            ModelContext beside = beside(risk, published(desk, "desk::Positions"));
            for (String query : List.of("|#P{desk::Book.positions}#", "|#P{desk::Book.trades_of('a')}#->sort(ascending(~ID))",
                    "|#P{desk::Book.mine}#",
                    "|#P{desk::Book.since}#->extend(~[A: r|$r.PX->toString(), B: r|$r.WORTH->toString(), C: r|$r.AT->year()])",
                    "|desk::Position.all()->project(~[s: p|$p.symbol, q: p|$p.qty, side: p|$p.side, most: p|$p.limit.most])"
                            + "->withMapping(risk::Joined)",
                    "|risk::Limit.all()->project(~[s: l|$l.symbol, q: l|$l.position.qty])->withMapping(risk::Joined)")) {
                String asked = sql(whole, query, "risk::On");
                assertTrue(asked.toLowerCase(java.util.Locale.ROOT).contains("desk__book"), asked);
                assertEquals(asked, sql(beside, query, "risk::On"), query);
                assertEquals(Compiler.query(whole, query).resultType(), Compiler.query(beside, query).resultType(), query);
            }
        }
    }

    /** A sum over no value is one to Pure and none to its database: the file says both, and is read by each where it counts. */
    @Test
    void whatADatabaseMayLeaveEmptyIsReadAsTheWholeModelReadsIt() {
        String risk = RISK.formatted(FILE);
        String desk = DESK.formatted(FILE).replace("QTY: BigInt[1]", "QTY: BigInt[1], MAYBE: BigInt[0..1]")
                .replace("~[QTY: t|$t.QTY : y|", "~[QTY: t|$t.MAYBE : y|");
        String file = published(desk, "desk::Positions");
        assertTrue(file.contains("Relation<(SYMBOL:String[1], QTY:Integer)>)->toOne()->cast(@meta::pure::metamodel::relation::Relation<"
                + "(SYMBOL:String[1], QTY:Integer[1])>)"), file);
        ModelContext whole = Compiler.compileModel(desk + risk);
        ModelContext beside = beside(risk, file);
        for (String query : List.of("|#P{desk::Book.positions}#", "|#P{desk::Book.positions}#->filter(r|!($r.QTY > 5))",
                "|#P{desk::Book.positions}#->extend(~[Z: r|$r.QTY + 1])",
                "|desk::Position.all()->project(~[s: p|$p.symbol, q: p|$p.qty + 1])->withMapping(desk::Held)")) {
            String through = query.replace("->withMapping(desk::Held)", "->from(desk::Positions)");
            assertEquals(sql(whole, query, "risk::On"), sql(beside, through, "risk::On"), query);
            assertEquals(Compiler.query(whole, query).resultType(), Compiler.query(beside, through).resultType(), query);
        }
    }

    /** What decorates it is given with it, what another team wrote under the same name leaves this team's in, and rows that
     *  are those known now stay so through a second team's product. */
    @Test
    void whatIsGivenIsWhole() {
        String marks = "###Pure\nProfile desk::marks::%s { stereotypes: [ s ]; tags: [ t ]; }\n";
        String desk = DESK.formatted(FILE).replace("DataProduct desk::Book\n", "DataProduct <<A.s>> {B.t = 'x'} desk::Book\n")
                .replace("###DataProduct\n", "###DataProduct\nimport desk::marks::*;\n")
                .replace("DataSpace desk::Positions\n", "DataSpace <<desk::marks::C.s>> {desk::marks::D.t = 'x'} desk::Positions\n")
                + marks.formatted("A") + marks.formatted("B") + marks.formatted("C") + marks.formatted("D") + marks.formatted("E");
        String file = published(desk, "desk::Positions");
        for (String its : List.of("A", "B", "C", "D")) {
            assertTrue(file.contains("Profile desk::marks::" + its), its + " in " + file);
        }
        assertFalse(file.contains("desk::marks::E"), file);
        String risk = RISK.formatted(FILE).replace("deploys: [ risk::Limits ]", "deploys: [ risk::Limits, risk::Out ]")
                .replace("{ #I{risk::Limits.LIMIT_OF}#->latest() }", "{ #P{risk::Out.limits}# }")
                .replace("desk::Position[1], limit: risk::Limit[1]|$position.symbol == $limit.symbol",
                        "desk::Position[1], limit: risk::Limit[1]|$position.symbol->desk::help() == $limit.symbol")
                + "###Pure\nfunction desk::help(s: String[1]): String[1] { $s->toUpper() }\n###DataProduct\nDataProduct risk::Out {"
                + " accessPoints: [ model ('m') Model { mapping: risk::Joined; } [ ], its [ limits:"
                + " LH(|#I{risk::Limits.LIMIT_OF}#->latest()), held: LH(|#P{desk::Book.positions}#->select(~[SYMBOL, QTY])) ] ] }\n###DataSpace\nDataSpace risk::Space {"
                + " executionContexts: [ { name: 'm'; mappingProvider: risk::Out.model; } ]; defaultExecutionContext: 'm'; }";
        String helped = file + "###Pure\nfunction desk::help(n: Integer[1]): Integer[1] { $n + 1 }\n";
        String both = PublicFile.of(List.of(source("risk.pure", risk)), List.of(source("desk.pure", helped)), List.of("risk::Space"));
        assertTrue(both.contains("function desk::help(s: String[1])") && both.contains("held <<risk::OutPublished.sameForEveryReader, risk::OutPublished.sameAtEveryTime,"
                + " risk::OutPublished.sameEachRead, risk::OutPublished.latestRows>>"), both);
    }

    /** A query text beside the team's own product reaches no more than the text reads: what the product is made of stays out. */
    @Test
    void aQueryTextBesideAProductIsGiven() {
        String read = "{ #P{desk::Book.positions}# }";
        String desk = DESK.formatted(FILE);
        assertEquals(1, desk.split(java.util.regex.Pattern.quote(read), -1).length - 1);
        desk = desk.replace(read, "{ #P{desk::Book.positions}#->join(#SQL{ select 1 as ONE }#, meta::pure::functions::relation::JoinKind.INNER,"
                + " {x, y|$x.QTY > $y.ONE})->select(~[SYMBOL, QTY]) }");
        String file = published(desk, "desk::Positions");
        assertFalse(file.contains("desk::Trades"), file);
        String asked = "|desk::Position.all()->project(~[s: p|$p.symbol])->from(desk::Positions)";
        assertEquals(sql(beside(RISK.formatted(FILE), desk), asked, null), sql(beside(RISK.formatted(FILE), file), asked, null));
        // the product named in the text itself
        String inSql = DESK.formatted(FILE).replace(read, "{ #SQL{ select \"SYMBOL\", \"QTY\" from p('desk::Book.positions') }# }");
        String named = published(inSql, "desk::Positions");
        assertFalse(named.contains("desk::Trades"), named);
        assertEquals(sql(beside(RISK.formatted(FILE), inSql), asked, null), sql(beside(RISK.formatted(FILE), named), asked, null));
    }

    /** The warehouse is in it, and neither who the desk signs in as nor by which role. */
    @Test
    void itSaysWhereAndNotAsWhom() {
        String file = published(DESK.formatted(ACCOUNT), "desk::Positions");
        assertTrue(file.contains("name: 'LAKE'") && file.contains("account: 'a'") && file.contains("auth: DelegatedKerberos"), file);
        for (String own : List.of("role", "desk_key", "publicUserName", "I{", "secret", "TRADE", "desk::DB")) {
            assertFalse(file.contains(own), own + " in " + file);
        }
    }

    @Test
    void oneFileHoldsSeveralDataSpaces() {
        String both = published(DESK.formatted(FILE), "desk::Positions", "desk::Direct");
        assertTrue(both.contains("DataSpace desk::Positions") && both.contains("DataSpace desk::Direct") && !both.contains(
                "desk::Rt"), both);
        ModelContext ctx = beside(RISK.formatted(FILE), both);
        String asked = "|desk::Position.all()->project(~[s: p|$p.symbol])->from(%s)";
        assertEquals(sql(ctx, asked.formatted("desk::Positions"), null), sql(ctx, asked.formatted("desk::Direct"), null));
    }

    /** What the data space reaches on its way to the product is named, with how it is reached and where it belongs. */
    @Test
    void whatIsTheTeamsOwnIsRefusedByName() {
        String desk = DESK.formatted(FILE);
        String positions = "function desk::positions(): meta::pure::metamodel::relation::Relation<Any>[1] { #P{desk::Book.positions}# }";
        String product = " put what is read of it there in an access point of the data product desk::Book or desk::Unseen, and read"
                + " that, as in #P{desk::Book.positions}#";
        assertTrue(desk.contains(positions));
        refused(desk.replace(positions, positions.replace("#P{desk::Book.positions}#", "#I{desk::Trades.TRADE}#->select(~[SYMBOL, QTY])")),
                "desk::Positions is not published: it reaches, by desk::Book and desk::Held and desk::positions, the ingest"
                        + " desk::Trades, which is this team's own:" + product);
        refused(desk.replace(positions, positions.replace("#P{desk::Book.positions}#", "#I{desk::Views.BUSY}#->extend(~[QTY: r|1])")),
                "desk::Positions is not published: it reaches, by desk::Book and desk::Held and desk::positions, the ingest"
                        + " desk::Views, which is this team's own:" + product);
        refused(desk.replace(positions, positions.replace("#P{desk::Book.positions}#", "#SQL{ select ID as SYMBOL, 1 as QTY from"
                + " tb('desk::DB.T') }#")),
                "desk::Positions is not published: it reaches, by desk::Book and desk::Held and desk::positions, the store desk::DB,"
                        + " which is this team's own:" + product);
        refused(desk.replace("Mapping desk::Held (", "Mapping desk::Held ( desk::Position[old]: Relational { ~mainTable [desk::DB]T"
                + " symbol: [desk::DB]T.ID }"),
                "desk::Positions is not published: it reaches, by desk::Book and desk::Held, the store desk::DB, which is this"
                        + " team's own:" + product);
    }

    @Test
    void aProductIsPublishedAsItIsDeployed() {
        String desk = DESK.formatted(FILE);
        refused(desk.replace("desk::Book, desk::Unseen ]", "desk::Unseen ]"), "the data product desk::Book is not published: others"
                + " read it as it is deployed, and no deployment of this project that keeps a history deploys it: name it in the"
                + " deploys of one, and deploy that");
        refused(desk + "###Pure\nProfile desk::BookPublished { stereotypes: [ a ]; }", "the data product desk::Book is not"
                + " published: its public file says what its columns do not in a profile of the name desk::BookPublished, which this"
                + " project has already: name that otherwise");
        String number = "trades_of ('The trades of a symbol')";
        refused(DESK.formatted(ACCOUNT).replace(number, "half: LH(|#I{desk::Trades.TRADE}#->latest()->groupBy(~[SYMBOL], ~[H: t|"
                + "$t.QTY * 0.5 : y|$y->sum()])->extend(~[B: r|$r.H > 1])), " + number), "the access point desk::Book.half is not published: its column H is of Float, which"
                        + " Snowflake holds as DECIMAL(38,1), and no column's type says both. Make it a Float there in its function,"
                        + " by ->toFloat()");
        String month = "month: LH(|#I{desk::Trades.TRADE}#->latest()->extend(~[M: t|today()->firstDayOfMonth()%s])->select(~[M])), ";
        refused(desk.replace(number, month.formatted("") + number), "the access point desk::Book.month is not published: its"
                + " column M is of Date, which DuckDB holds as DATE, and no column's type says both. Say that it is a day in its"
                + " function, by ->cast(@StrictDate)");
        assertTrue(published(desk.replace(number, month.formatted("->cast(@StrictDate)") + number), "desk::Positions").contains(
                "(M:StrictDate[1])"));
    }

    /** An access point that is a function which says of its rows only that they are a relation is published with the columns
     *  it is deployed with. */
    @Test
    void anAccessPointWhoseFunctionSaysNoColumnsIsPublishedWithThoseItIsDeployedWith() {
        String number = "trades_of ('The trades of a symbol')";
        String desk = DESK.formatted(FILE).replace(number, "whole: LH(|desk::loaded()), " + number);
        String file = published(desk, "desk::Positions");
        assertTrue(file.contains(">>: LH(|[]->cast(@meta::pure::metamodel::relation::Relation<(ID:String[1], SYMBOL:String[1],"
                + " QTY:BigInt[1], PX:Numeric(18,4)[1], LAKE_DIGEST:String[1], LAKE_IN_ID:BigInt[1], LAKE_OUT_ID:BigInt[1])>)->toOne()),"),
                file);
        String asked = "|#P{desk::Book.whole}#";
        assertEquals(sql(beside(RISK.formatted(FILE), desk), asked, null), sql(beside(RISK.formatted(FILE), file), asked, null));
    }

    private static void refused(String project, String message) {
        assertEquals(message, assertThrows(LegendCompileException.class, () -> published(project, "desk::Positions")).getMessage());
    }

    @Test
    void theDataSpaceIsNamedWhereThereAreSeveral() {
        assertEquals("the project has several data spaces (desk::Positions, desk::Direct): name those to publish", assertThrows(
                IllegalArgumentException.class, () -> published(DESK.formatted(FILE))).getMessage());
        assertEquals("the project has no data space desk::Nope (it has desk::Positions, desk::Direct)", assertThrows(
                IllegalArgumentException.class, () -> published(DESK.formatted(FILE), "desk::Nope")).getMessage());
    }
}
