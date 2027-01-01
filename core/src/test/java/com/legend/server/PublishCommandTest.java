// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.Compiler;
import com.legend.Execution;
import com.legend.base.RunControl;
import com.legend.caller.SignIn;
import com.legend.result.Output;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** The server program's {@code publish}, and what another team does with the file it prints: beside their own project it is
 *  all that they have of the first team's. What the file holds is {@code planner.PublicFileTest}'s. */
class PublishCommandTest {

    private static final String OVER = "|risk::Limit.all()->project(~[symbol: l|$l.symbol, held: l|$l.position.qty,"
            + " most: l|$l.most])->filter(r|$r.held > $r.most)";

    @TempDir
    Path dir;

    private Path desk;
    private Path risk;
    private Path published;

    private record Answer(int code, String out, String err) {
    }

    private interface Command {
        int run(String[] args, Map<String, String> environment, PrintStream out, PrintStream err);
    }

    private static Answer asked(Command command, Object... args) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        ByteArrayOutputStream err = new ByteArrayOutputStream();
        int code = command.run(Stream.of(args).map(String::valueOf).toArray(String[]::new), Map.of(), new PrintStream(out, true,
                StandardCharsets.UTF_8), new PrintStream(err, true, StandardCharsets.UTF_8));
        return new Answer(code, out.toString(StandardCharsets.UTF_8), err.toString(StandardCharsets.UTF_8));
    }

    private static String done(Command command, Object... args) {
        Answer answer = asked(command, args);
        assertEquals(0, answer.code(), answer.err());
        return answer.out();
    }

    private static Answer publish(Object... args) {
        return asked((a, environment, out, err) -> PublishCommand.run(a, out, err), args);
    }

    @BeforeEach
    void twoTeams() throws IOException {
        String file = "type: DuckDB; specification: DuckDB { path: '" + dir.resolve("shared.duckdb").toString().replace('\\', '/')
                + "'; }; auth: Test;";
        desk = Files.createDirectory(dir.resolve("desk"));
        Files.writeString(desk.resolve("trades.pure"), """
                ###Lakehouse
                Ingest desk::Trades Snapshot<CSV(parseHeader=true)> writeMode=BatchMilestoned
                [ TRADE( ID: Int, SYMBOL: Varchar(12)[1], QTY: BigInt[1] ) pk=[ ID ]; ]
                Deployment desk::On { deploys: [ desk::Trades, desk::Book ]; history: desk::Db; }

                ###DataProduct
                DataProduct desk::Book
                {
                  accessPoints: [ tables ('Its tables') [
                    positions ('What is held'): LH(|#I{desk::Trades.TRADE}#->latest()->groupBy(~[SYMBOL], ~[QTY: t|$t.QTY : y|$y->sum()]))
                  ] ]
                }

                ###Connection
                RelationalDatabaseConnection desk::Db { store: desk::DB; %s }

                ###Relational
                Database desk::DB ( )
                """.formatted(file));
        Files.writeString(desk.resolve("classes.pure"), """
                ###Pure
                Class desk::Position { symbol: String[1]; qty: Integer[1]; }
                function desk::positions(): meta::pure::metamodel::relation::Relation<Any>[1] { #P{desk::Book.positions}# }

                ###Mapping
                Mapping desk::Held ( *desk::Position: Relation { ~func desk::positions():Relation<Any>[1] symbol: SYMBOL, qty: QTY } )

                ###DataSpace
                DataSpace desk::Positions
                {
                  executionContexts: [ { name: 'model'; mapping: desk::Held; } ];
                  defaultExecutionContext: 'model';
                }
                """);
        risk = Files.createDirectory(dir.resolve("risk"));
        Files.writeString(risk.resolve("limits.pure"), """
                ###Lakehouse
                Ingest risk::Limits Snapshot<CSV(parseHeader=true)> writeMode=BatchMilestoned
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

                ###DataQualityValidation
                DataQualityRelationValidation risk::HeldIsKnown
                {
                  query: |#P{desk::Book.positions}#;
                  validations: [ { name: 'isPositive'; assertion: row|$row.QTY > 0; type: ROW_LEVEL; } ];
                }

                ###Connection
                RelationalDatabaseConnection risk::Db { %s }
                """.formatted(file));
        published = dir.resolve("positions-public.pure");
        Path trades = Files.writeString(dir.resolve("trades.csv"), "ID,SYMBOL,QTY\n1,AAPL,10\n2,AAPL,15\n3,IBM,-7\n");
        done(DeployCommand::run, "deploy", "--model", desk, "--deployment", "desk::On");
        done(LoadCommand::run, "load", "--model", desk, "--deployment", "desk::On", "--ingest", "desk::Trades", "--file",
                "TRADE=" + trades);
        Files.writeString(published, done((a, environment, out, err) -> PublishCommand.run(a, out, err), "publish", "--model",
                desk));
    }

    private List<Compiler.ModelSource> sources(Path file) throws IOException {
        ModelFiles files = new ModelFiles();
        assertTrue(files.take("--model", file.toString()));
        return files.project();
    }

    private String rows(List<Compiler.ModelSource> own, List<Compiler.ModelSource> theirs, String query, String runtime)
            throws IOException {
        StringWriter rows = new StringWriter();
        Execution.runOnProjectDatabases(Compiler.query(Compiler.compileModel(own, theirs), query), runtime, null, Map.of(),
                new SignIn.Environment(Map.of()), new Output.Csv(rows), new RunControl());
        return rows.toString();
    }

    @Test
    void anotherTeamLoadsChecksAndAsksBesideThePublishedFile() throws IOException {
        assertFalse(Files.readString(published).contains("Trades"), "the desk's ingest is its own");
        Path limits = Files.writeString(dir.resolve("limits.csv"), "SYM,MOST\nAAPL,20\nIBM,5\n");
        done(DeployCommand::run, "deploy", "--model", risk, "--dependency", published, "--deployment", "risk::On");
        done(LoadCommand::run, "load", "--model", risk, "--dependency", published, "--deployment", "risk::On", "--ingest",
                "risk::Limits", "--file", "LIMIT_OF=" + limits);
        Answer broken = asked(CheckCommand::run, "check", "--model", risk, "--dependency", published, "--rule",
                "risk::HeldIsKnown", "--deployment", "risk::On");
        assertEquals(new Answer(CheckCommand.BROKEN, "rule,breaks\r\nisPositive,1\r\n", ""), broken);

        String held = "symbol,qty\r\nAAPL,25\r\nIBM,-7\r\n";
        String positions = "|desk::Position.all()->project(~[symbol: p|$p.symbol, qty: p|$p.qty])->sort(ascending(~symbol))";
        assertEquals(held, rows(sources(published), List.of(), positions + "->from(desk::Positions)", null));
        assertEquals(held, rows(sources(risk), sources(published), positions + "->from(desk::Positions)", null));
        String over = OVER + "->from(risk::Joined, risk::On)";
        assertEquals("symbol,held,most\r\nAAPL,25,20\r\n", rows(sources(risk), sources(published), over, null));
        assertEquals("symbol,held,most\r\nAAPL,25,20\r\n", rows(Stream.concat(sources(risk).stream(), sources(desk).stream()).toList(),
                List.of(), over, null));
    }

    @Test
    void aProductWithNoClassesIsGivenItsFirst() throws IOException {
        Files.delete(desk.resolve("classes.pure"));
        assertTrue(publish("publish", "--model", desk).err().contains("no data space"));
        Path first = desk.resolve("first.pure");
        Command create = (a, environment, out, err) -> CreateDataSpaceCommand.run(a, out, err);
        String trades = Files.readString(desk.resolve("trades.pure"));
        Object[] asked = {"create-data-space", "--model", desk, "--product", "desk::Book", "--data-space", "desk::Positions",
            "--to", first};
        assertEquals("wrote " + first + "\nchanged " + desk.resolve("trades.pure") + "\nput in desk::Book, and nothing else of its text"
                + " changed: the access point group model ('Its classes') Model { mapping: desk::mapping::Model; } [ ]\n",
                done(create, asked).replace(System.lineSeparator(), "\n"));
        assertEquals(trades.replace("accessPoints: [ tables", "accessPoints: [ model ('Its classes') Model { mapping:"
                + " desk::mapping::Model; } [ ], tables"), Files.readString(desk.resolve("trades.pure")));
        assertEquals("""
                ###Pure
                function desk::function::PositionsFn(): meta::pure::metamodel::relation::Relation<(SYMBOL:String, QTY:Integer)>[1]
                {
                  #P{desk::Book.positions}#
                }

                ###Pure
                Class {meta::pure::profiles::doc.doc = 'What is held'} desk::domain::Positions
                {
                  symbol: String[1];
                  qty: Integer[1];
                }

                ###Mapping
                Mapping desk::mapping::PositionsMapping
                (
                  *desk::domain::Positions: Relation
                  {
                    ~func desk::function::PositionsFn():Relation<Any>[1]
                    symbol: SYMBOL,
                    qty: QTY
                  }
                )

                ###Mapping
                Mapping desk::mapping::Model
                (
                  include mapping desk::mapping::PositionsMapping
                )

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
                  elements:
                  [
                    desk::domain::Positions
                  ];
                }
                """, Files.readString(first));
        String file = done((a, environment, out, err) -> PublishCommand.run(a, out, err), "publish", "--model", desk);
        assertFalse(file.contains("Trades"), file);
        Files.writeString(published, file);
        assertEquals("symbol,qty\r\nAAPL,25\r\nIBM,-7\r\n", rows(List.of(), sources(published), "|desk::domain::Positions.all()"
                + "->project(~[symbol: p|$p.symbol, qty: p|$p.qty])->sort(ascending(~symbol))->from(desk::Positions)", null));
        assertEquals("ERROR: --to " + first + " is there already: name a new file" + System.lineSeparator(), asked(create, asked)
                .err());
        asked[8] = desk.resolve("second.pure");
        assertEquals("ERROR: 'desk::Positions' is already in the project: name this data space otherwise" + System.lineSeparator(),
                asked(create, asked).err());
        assertFalse(Files.exists(desk.resolve("second.pure")));
        // the product has its classes: another data space is on them
        asked[6] = "desk::Again";
        assertEquals("wrote " + asked[8] + "\ndesk::Book has the model group model already, over desk::mapping::Model: the data space is"
                + " on that, and no class is made\n", done(create, asked).replace(System.lineSeparator(), "\n"));
        assertEquals("""
                ###DataSpace
                DataSpace desk::Again
                {
                  executionContexts:
                  [
                    {
                      name: 'model';
                      mappingProvider: desk::Book.model;
                    }
                  ];
                  defaultExecutionContext: 'model';
                  elements:
                  [
                    desk::domain::Positions
                  ];
                }
                """, Files.readString(desk.resolve("second.pure")));
    }

    @Test
    void aWrongCommandLineIsToldFromAProjectThatIsRefused() throws IOException {
        assertTrue(PublishCommand.asked(new String[] {"--model", "a.pure", "publish"}));
        assertFalse(PublishCommand.asked(new String[] {"load", "--model", "publish"}));
        assertEquals(new Answer(0, PublishCommand.USAGE + System.lineSeparator(), ""), publish("publish", "--help"));
        for (String[] wrong : new String[][] {{"publish needs a --model", "publish"},
            {"publish takes no --deployment", "publish", "--deployment", "desk::On"},
            {"--data-space names nothing", "publish", "--model", desk.toString(), "--data-space"}}) {
            Answer answer = publish((Object[]) java.util.Arrays.copyOfRange(wrong, 1, wrong.length));
            assertEquals(new Answer(PublishCommand.NOT_UNDERSTOOD, "", "ERROR: " + wrong[0] + " (legend-lite publish --help)"
                    + System.lineSeparator()), answer);
        }
        Answer none = publish("publish", "--model", desk, "--data-space", "desk::Nothing");
        assertEquals(PublishCommand.REFUSED, none.code());
        assertTrue(none.err().contains("desk::Nothing"), none.err());
        assertTrue(publish("publish", "--model", risk).err().contains("desk::Position"));
        Answer lost = asked(DeployCommand::run, "deploy", "--model", risk, "--dependency", dir.resolve("lost.pure"),
                "--deployment", "risk::On");
        assertEquals("ERROR: --dependency " + dir.resolve("lost.pure") + ": no such file or folder" + System.lineSeparator(),
                lost.err());
    }
}
