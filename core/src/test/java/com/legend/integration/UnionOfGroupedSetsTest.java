package com.legend.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.Lean;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/** A union whose members are {@code ~groupBy} sets: their groups, one after the other. The answers are legend-engine
 *  4.145.0's. */
class UnionOfGroupedSetsTest extends AbstractDatabaseTest {

    private static final String MODEL = """
            ###Pure
            Class t::T { k: String[0..1]; total: Integer[0..1]; }
            Class t::Mixed { k: String[0..1]; total: Integer[0..1]; }
            ###Relational
            Database t::DB ( Table A (ID INTEGER PRIMARY KEY, K VARCHAR(5), V INTEGER) Table B (ID INTEGER PRIMARY KEY, K VARCHAR(5), V INTEGER) )
            ###Mapping
            Mapping t::M
            (
              *t::T[u]: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(a, b) }
              t::T[a]: Relational { ~groupBy([t::DB]A.K) ~mainTable [t::DB]A k: [t::DB]A.K, total: sum([t::DB]A.V) }
              *t::Mixed[mu]: Operation { meta::pure::router::operations::union_OperationSetImplementation_1__SetImplementation_MANY_(ma, mb) }
              t::Mixed[ma]: Relational { ~groupBy([t::DB]A.K) ~mainTable [t::DB]A k: [t::DB]A.K, total: sum([t::DB]A.V) }
              t::Mixed[mb]: Relational { ~mainTable [t::DB]A k: [t::DB]A.K, total: [t::DB]A.V }
              t::T[b]: Relational { ~groupBy([t::DB]B.K) ~mainTable [t::DB]B k: [t::DB]B.K, total: sum([t::DB]B.V) }
            )
            ###Connection
            RelationalDatabaseConnection t::C { store: t::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime t::RT { mappings: [ t::M ]; connections: [ t::DB: [ c: t::C ] ]; }
            """;

    @BeforeEach
    void setUp() {
        connection = backend().openSession();
        try (Fixture f = Fixture.on(connection)) {
            f.seed(com.legend.Compiler.parseModel(MODEL).elements(), Map.of(
                    "A", List.of(
                            List.of("1", "x", "1"),
                            List.of("2", "x", "2"),
                            List.of("3", "y", "3"),
                            Arrays.asList("4", null, "4")),
                    "B", List.of(
                            List.of("1", "x", "10"),
                            List.of("2", "z", "20"),
                            Arrays.asList("3", "z", null))));
        }
    }

    @AfterEach
    void tearDown() {
        if (connection != null && !Sessions.closed(connection)) {
            connection.close();
        }
    }

    /** The rows {@code query} answers, in no order. */
    private String rows(String query) {
        return Lean.run(MODEL, query, "t::RT", connection).rows().stream().map(String::valueOf).sorted().toList()
                .toString();
    }

    @Test
    void ofGroupedSets() {
        assertEquals("[[null, 4], [x, 10], [x, 3], [y, 3], [z, 20]]",
                rows("t::T.all()->project(~[k: x|$x.k, t: x|$x.total])"));
        assertEquals("[[10], [20], [3], [3], [4]]",
                rows("t::T.all()->project(~[t: x|$x.total])"));
    }

    @Test
    void filtered() {
        assertEquals("[[x, 10], [x, 3]]",
                rows("t::T.all()->filter(x|$x.k == 'x')->project(~[k: x|$x.k, t: x|$x.total])"));
        assertEquals("[[x, 10], [z, 20]]",
                rows("t::T.all()->filter(x|$x.total > 5)->project(~[k: x|$x.k, t: x|$x.total])"));
    }

    @Test
    void besideASetOfTheSameTable() {
        assertEquals("[[null, 4], [null, 4], [x, 1], [x, 2], [x, 3], [y, 3], [y, 3]]",
                rows("t::Mixed.all()->project(~[k: x|$x.k, t: x|$x.total])"));
        assertEquals("[[x, 3], [y, 3], [y, 3]]",
                rows("t::Mixed.all()->filter(x|$x.total == 3)->project(~[k: x|$x.k, t: x|$x.total])"));
    }
}
