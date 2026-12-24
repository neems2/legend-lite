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

/** An {@code Otherwise} whose property has the name of a column of its set's table, whatever the case: its join's slot
 *  goes by another name, which the property reads. The answers are legend-engine 4.145.0's. */
class OtherwiseNamedLikeAColumnTest extends AbstractDatabaseTest {

    private static final String MODEL = """
            ###Pure
            Class t::Firm { id: Integer[1]; name: String[0..1]; city: String[0..1]; }
            Class t::Person { id: Integer[1]; firm: t::Firm[0..1]; }
            Class t::Worker { id: Integer[1]; }
            Association t::Works { firm: t::Firm[0..1]; workers: t::Worker[*]; }
            ###Relational
            Database t::DB
            (
              Table PERSON (ID INTEGER PRIMARY KEY, F_NAME VARCHAR(20), FIRM INTEGER)
              Table FIRM (ID INTEGER PRIMARY KEY, NAME VARCHAR(20), CITY VARCHAR(20))
              Join PF(PERSON.FIRM = FIRM.ID)
            )
            ###Mapping
            Mapping t::M
            (
              *t::Firm[f]: Relational { ~mainTable [t::DB]FIRM id: [t::DB]FIRM.ID, name: [t::DB]FIRM.NAME, city: [t::DB]FIRM.CITY }
              *t::Person[p]: Relational { ~mainTable [t::DB]PERSON id: [t::DB]PERSON.ID, firm ( name: [t::DB]PERSON.F_NAME ) Otherwise([f]: [t::DB]@PF) }
              *t::Worker[w]: Relational { ~mainTable [t::DB]PERSON id: [t::DB]PERSON.ID, firm ( name: [t::DB]PERSON.F_NAME ) Otherwise([f]: [t::DB]@PF) }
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
                    "PERSON", List.of(
                            List.of("1", "emb1", "1"),
                            List.of("2", "emb2", "2"),
                            Arrays.asList("3", "emb3", null)),
                    "FIRM", List.of(
                            List.of("1", "Acme", "London"),
                            List.of("2", "Bond", "Paris"))));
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
    void aPropertyOfTheClass() {
        assertEquals("[[1, emb1, London], [2, emb2, Paris], [3, emb3, null]]",
                rows("t::Person.all()->project(~[id: x|$x.id, name: x|$x.firm.name, city: x|$x.firm.city])"));
        assertEquals("[[1, London], [2, Paris], [3, null]]",
                rows("t::Person.all()->project(~[id: x|$x.id, city: x|$x.firm.city])"));
        assertEquals("[[2]]",
                rows("t::Person.all()->filter(x|$x.firm.name == 'emb2')->project(~[id: x|$x.id])"));
        assertEquals("[[1]]",
                rows("t::Person.all()->filter(x|$x.firm.city == 'London')->project(~[id: x|$x.id])"));
        assertEquals("[[{\"id\":1,\"firm\":{\"city\":\"London\"}}], [{\"id\":2,\"firm\":{\"city\":\"Paris\"}}], [{\"id\":3,\"firm\":null}]]",
                rows("t::Person.all()->graphFetch(#{t::Person{id,firm{city}}}#)->serialize(#{t::Person{id,firm{city}}}#)"));
    }

    @Test
    void anAssociationsProperty() {
        assertEquals("[[1, emb1, London], [2, emb2, Paris], [3, emb3, null]]",
                rows("t::Worker.all()->project(~[id: x|$x.id, name: x|$x.firm.name, city: x|$x.firm.city])"));
        assertEquals("[[1, London], [2, Paris], [3, null]]",
                rows("t::Worker.all()->project(~[id: x|$x.id, city: x|$x.firm.city])"));
        assertEquals("[[2]]",
                rows("t::Worker.all()->filter(x|$x.firm.name == 'emb2')->project(~[id: x|$x.id])"));
        assertEquals("[[1]]",
                rows("t::Worker.all()->filter(x|$x.firm.city == 'London')->project(~[id: x|$x.id])"));
        assertEquals("[[{\"id\":1,\"firm\":{\"city\":\"London\"}}], [{\"id\":2,\"firm\":{\"city\":\"Paris\"}}], [{\"id\":3,\"firm\":null}]]",
                rows("t::Worker.all()->graphFetch(#{t::Worker{id,firm{city}}}#)->serialize(#{t::Worker{id,firm{city}}}#)"));
    }
}
