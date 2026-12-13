package com.legend.integration;

import com.legend.testing.LaneFloor;

import com.legend.testing.Lean;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Map;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * THE MAPPING-SEAM WINDOW RULE (ClassSources.sealExtentWindows /
 * Lowerer.extentBoundary): a window inside a Relation {@code ~func} class
 * mapping computes over the mapped relation's OWN rows; a query filter on
 * the mapped class only drops rows afterwards. The engine treats the
 * mapped relation as a non-mergeable view (corpus
 * meta::relational::tests::mapping::relation::testMappingWithWindowColumn
 * expects John ranked 2nd in Group A although the 1st-ranked Peter is
 * filtered out by {@code age > 25}).
 *
 * <p>Plain relation composition computes the window first too (the user, 2026-12-13: each edition follows its
 * upstream; legend-pure's interpreter and legend-engine both rank John 2nd here, legend-engine wrapping this extend
 * and filtering outside, run on H2 and DuckDB): the second test pins it, the seam's boundary and the composition's
 * QUALIFY reaching one answer. (Until 2026-12-13 the composition folded the filter under the window, John 1st,
 * citing legend-engine; legend-engine does that for one extend alone, one aggregate column over a window, and its
 * edition keeps it: {@code FilterAfterAWindowTest}.)
 */
@DisplayName("Relation ~func mapping: windows are extent boundaries")
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class RelationMappingWindowSeamTest {

    private Connection conn;

    @BeforeEach
    void setUp() throws SQLException {
        conn = LaneFloor.backend().open();
        try (Statement s = conn.createStatement()) {
            s.execute("CREATE TABLE PERSON (ID INT, NAME VARCHAR(100), AGE INT, GRP VARCHAR(20), SAL INT)");
            // Group A: Peter (23, sal 10) ranks 1st, John (30, sal 20) 2nd;
            // Group C: Oliver (26, 30) 1st, Fabrice (45, 40) 2nd.
            s.execute("INSERT INTO PERSON VALUES (1, 'Peter', 23, 'A', 10), (2, 'John', 30, 'A', 20),"
                    + " (3, 'Oliver', 26, 'C', 30), (4, 'Fabrice', 45, 'C', 40)");
        }
    }

    @AfterEach
    void tearDown() throws SQLException {
        if (conn != null && !conn.isClosed()) {
            conn.close();
        }
    }

    private static final String MODEL = """
            ###Pure
            Class test::Person
            {
              name: String[1];
              age: Integer[1];
              grp: String[1];
              rank: Integer[1];
            }

            function test::personWithRank(): meta::pure::metamodel::relation::Relation<Any>[1]
            {
              #>{store::DB.PERSON}#->extend(over(~GRP, ~SAL->ascending()), ~[RANK:{p,w,r|$p->rank($w, $r)}])
            }

            ###Relational
            Database store::DB
            (
              Table PERSON (ID INTEGER, NAME VARCHAR(100), AGE INTEGER, GRP VARCHAR(20), SAL INTEGER)
            )

            ###Mapping
            Mapping test::M
            (
              *test::Person[person]: Relation
              {
                ~func test::personWithRank():Relation<Any>[1]
                name: NAME,
                age: AGE,
                grp: GRP,
                rank: RANK
              }
            )

            ###Connection
            RelationalDatabaseConnection store::Conn { type: DuckDB; specification: DuckDB { }; auth: Test; }

            ###Runtime
            Runtime test::RT { mappings: [ test::M ]; connections: [ store::DB: [ environment: store::Conn ] ]; }
            """;

    private Lean.Result exec(String query) throws SQLException {
        return Lean.run(MODEL, query, "test::RT", conn);
    }

    private static Map<String, Integer> rankByName(Lean.Result r) {
        Map<String, Integer> out = new TreeMap<>();
        for (var row : r.rows()) {
            out.put(String.valueOf(row.get(0)), ((Number) row.get(1)).intValue());
        }
        return out;
    }

    @Test
    @DisplayName("class filter drops rows AFTER the ~func window ranked all of them")
    void classFilterDoesNotEnterTheExtentWindow() throws SQLException {
        var r = exec("test::Person.all()->filter(x|$x.age > 25)"
                + "->project(~[name:x|$x.name, rank:x|$x.rank])");
        // Peter (rank 1, age 23) is filtered out; John keeps rank 2 — the
        // window computed over the whole group before the class filter.
        assertEquals(Map.of("John", 2, "Oliver", 1, "Fabrice", 2), rankByName(r));
    }

    @Test
    @DisplayName("plain relation composition ranks every row, then filters")
    void relationCompositionRanksEveryRowThenFilters() throws SQLException {
        var r = exec("#>{store::DB.PERSON}#"
                + "->extend(over(~GRP, ~SAL->ascending()), ~[RANK:{p,w,r|$p->rank($w, $r)}])"
                + "->filter(x|$x.AGE > 25)->select(~[NAME, RANK])");
        // the window reads every row of Group A, Peter included, so John
        // keeps rank 2 -- as the class filter over the mapping does
        assertEquals(Map.of("John", 2, "Oliver", 1, "Fabrice", 2), rankByName(r));
    }

    @Test
    @DisplayName("the boundary is a subquery around the window, filter outside")
    void lowersToAnIsolatedWindowSelect() {
        String sql = com.legend.Compiler.query(com.legend.Compiler.compileModel(MODEL), "test::Person.all()->filter(x|$x.age > 25)->project(~[name:x|$x.name, rank:x|$x.rank])").plan("test::RT").sql();
        int over = sql.indexOf("OVER (");
        int where = sql.indexOf("WHERE");
        assertTrue(over >= 0, sql);
        assertTrue(where > over, "the class filter must sit OUTSIDE the window select:\n" + sql);
    }
}
