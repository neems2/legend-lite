package com.legend.integration;

import com.legend.testbackend.Fixture;
import com.legend.testbackend.TestBackend;
import com.legend.testing.LaneFloor;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** A trial of a rule on classes with dates: it prints what each answers, and is to become the feature's tests. */
class ZzDatedRuleTest {

    private static final String MODEL = """
            ###Pure
            Class <<temporal.processingtemporal>> dated::Held [ positive: $this.qty > 0 ] { id: Integer[1]; qty: Integer[1]; }
            Class <<temporal.businesstemporal>> dated::Owed [ positive: $this.qty > 0 ] { id: Integer[1]; qty: Integer[1]; held: dated::Held[0..1]; }
            Class <<temporal.bitemporal>> dated::Both [ positive: $this.qty > 0 ] { id: Integer[1]; qty: Integer[1]; }
            Class dated::Plain [ known: $this.name != '' ] { id: Integer[1]; name: String[1]; held: dated::Held[0..1]; }

            ###Relational
            Database dated::DB
            (
                Table HELD ( milestoning ( processing(PROCESSING_IN=IN_Z, PROCESSING_OUT=OUT_Z, INFINITY_DATE=%9999-12-31T00:00:00.000) ) ID INTEGER PRIMARY KEY, QTY INTEGER, IN_Z TIMESTAMP PRIMARY KEY, OUT_Z TIMESTAMP )
                Table OWED ( milestoning ( business(BUS_FROM=FROM_Z, BUS_THRU=THRU_Z, INFINITY_DATE=%9999-12-31) ) ID INTEGER PRIMARY KEY, QTY INTEGER, FROM_Z DATE PRIMARY KEY, THRU_Z DATE )
                Table BOTH_T ( milestoning ( processing(PROCESSING_IN=IN_Z, PROCESSING_OUT=OUT_Z, INFINITY_DATE=%9999-12-31T00:00:00.000), business(BUS_FROM=FROM_Z, BUS_THRU=THRU_Z, INFINITY_DATE=%9999-12-31) ) ID INTEGER PRIMARY KEY, QTY INTEGER, IN_Z TIMESTAMP PRIMARY KEY, OUT_Z TIMESTAMP, FROM_Z DATE PRIMARY KEY, THRU_Z DATE )
                Table PLAIN ( ID INTEGER PRIMARY KEY, NAME VARCHAR(20), HELD_ID INTEGER )
                Join PH (PLAIN.HELD_ID = HELD.ID)
                Join OH (OWED.ID = HELD.ID)
            )
            ###Mapping
            Mapping dated::M
            (
                dated::Held: Relational { ~mainTable [dated::DB] HELD id: [dated::DB] HELD.ID, qty: [dated::DB] HELD.QTY }
                dated::Owed: Relational { ~mainTable [dated::DB] OWED id: [dated::DB] OWED.ID, qty: [dated::DB] OWED.QTY, held: [dated::DB] @OH }
                dated::Both: Relational { ~mainTable [dated::DB] BOTH_T id: [dated::DB] BOTH_T.ID, qty: [dated::DB] BOTH_T.QTY }
                dated::Plain: Relational { ~mainTable [dated::DB] PLAIN id: [dated::DB] PLAIN.ID, name: [dated::DB] PLAIN.NAME, held: [dated::DB] @PH }
            )
            ###Connection
            RelationalDatabaseConnection dated::Conn { store: dated::DB; type: DuckDB; specification: DuckDB { path: ''; }; auth: Test; }
            ###Runtime
            Runtime dated::RT { mappings: [ dated::M ]; connections: [ dated::DB: [ environment: dated::Conn ] ]; }

            ###DataQualityValidation
            DataQualityValidation dq::Held { context: fromMappingAndRuntime(dated::M, dated::RT); validationTree: $[ dated::Held<positive>{ id, qty } ]$; }
            DataQualityValidation dq::Owed { context: fromMappingAndRuntime(dated::M, dated::RT); validationTree: $[ dated::Owed<positive>{ id, qty } ]$; }
            DataQualityValidation dq::OwedHeld { context: fromMappingAndRuntime(dated::M, dated::RT); validationTree: $[ dated::Owed<positive>{ id, held { qty } } ]$; }
            DataQualityValidation dq::Both { context: fromMappingAndRuntime(dated::M, dated::RT); validationTree: $[ dated::Both<positive>{ id, qty } ]$; }
            DataQualityValidation dq::Plain { context: fromMappingAndRuntime(dated::M, dated::RT); validationTree: $[ dated::Plain<known>{ id, held { id, qty } } ]$; }

            """;

    @Test
    void probe() {
        run(LaneFloor.backend());
    }

    static void run(TestBackend backend) {
        String end = "9999-12-31 00:00:00";
        String last = "9999-12-31";
        List<List<String>> held = List.of(Fixture.cells(1, -5, "2026-12-01 00:00:00", "2026-12-20 00:00:00"), Fixture.cells(1, 5, "2026-12-20 00:00:00", end),
                Fixture.cells(2, 7, "2026-12-01 00:00:00", end), Fixture.cells(3, 0, "2026-12-10 00:00:00", end));
        List<List<String>> owed = List.of(Fixture.cells(1, -5, "2026-12-01", "2026-12-20"), Fixture.cells(1, 5, "2026-12-20", last),
                Fixture.cells(2, 7, "2026-12-01", last), Fixture.cells(3, 0, "2026-12-10", last));
        List<List<String>> both = List.of(Fixture.cells(1, -5, "2026-12-01 00:00:00", "2026-12-20 00:00:00", "2026-01-01", last), Fixture.cells(1, 5,
                "2026-12-20 00:00:00", end, "2026-01-01", last), Fixture.cells(3, 0, "2026-12-10 00:00:00", end, "2026-01-01", last));
        DataQualityRuleRunTest.over(backend, MODEL, Map.of("HELD", held, "OWED", owed, "BOTH_T", both, "PLAIN", List.of(Fixture.cells(1, "", 1),
                Fixture.cells(2, "b", 2))), each -> {
            for (String rule : List.of("Held", "Owed", "OwedHeld", "Both", "Plain")) {
                for (int shown : new int[] {0, 10}) {
                    String said;
                    try {
                        said = each.asked("dq::" + rule, shown).rows().toString();
                    } catch (RuntimeException | AssertionError e) {
                        said = e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).lines().findFirst().orElse("");
                    }
                    System.out.println("PROBE " + rule + " rows=" + shown + " -> " + said);
                }
            }
        });
        // what lite would have to write for a dated object inside a rule's tree, whose grammar takes no date
        String model = MODEL.replace("type: DuckDB; specification: DuckDB { path: ''; }; auth: Test;", backend.connectionBody());
        try (com.legend.exec.Sessions.Session session = backend.inProcess() ? backend.openSession() : backend.openWorkspaceSession();
                Fixture tables = Fixture.on(session)) {
            tables.seed(com.legend.Compiler.parseModel(model).elements(), Map.of("HELD", held, "OWED", owed, "BOTH_T", both, "PLAIN", List.of(Fixture.cells(1,
                    "", 1), Fixture.cells(2, "b", 2))));
            for (String tree : List.of("dated::Owed{id, held(%latest){id, qty}}", "dated::Owed{id, 'held' : held(%latest){id, qty}}",
                    "dated::Plain{id, held(%latest){id, qty}}", "dated::Plain{id, 'held' : held(%latest){id, qty}}")) {
                String said;
                try {
                    said = com.legend.testing.Lean.run(model, "{|" + tree.substring(0, tree.indexOf('{')) + (tree.contains("Owed") ? ".all(%latest)" : ".all()")
                            + "->graphFetchChecked(#{" + tree + "}#)->serialize(#{" + tree + "}#)->from(dated::M, dated::RT)}", "dated::RT", session).rows().toString();
                } catch (RuntimeException | AssertionError e) {
                    said = e.getClass().getSimpleName() + ": " + String.valueOf(e.getMessage()).lines().findFirst().orElse("");
                }
                System.out.println("PROBE tree " + backend.name() + " " + tree + " -> " + said.replaceAll("\"defects\":\\[[^\\]]*\\]\\}?\\]?", "DEFECTS"));
            }
        }
    }
}
