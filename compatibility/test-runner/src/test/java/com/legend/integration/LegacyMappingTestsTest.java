// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.legend.Compiler;
import com.legend.compat.ServiceTestRunner;
import com.legend.testing.LaneFloor;
import com.legend.testing.Own;
import java.util.List;
import org.junit.jupiter.api.Test;

/** A mapping's legacy test ({@code MappingTests [ name ( query; data; assert ) ]}) runs its query over the mapping and
 *  its one input, and compares the answer's values, in order, with the JSON it expects. */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class LegacyMappingTestsTest {

    private static final String MODEL = """
            ###Pure
            Class local::P { id: Integer[1]; name: String[0..1]; }
            Class local::S { first: String[1]; }
            Class local::U { full: String[1]; }
            ###Relational
            Database local::DB ( Table T (ID INTEGER PRIMARY KEY, NAME VARCHAR(32)) )
            ###Mapping
            Mapping local::M
            (
                *local::P: Relational { ~mainTable [local::DB] T id: [local::DB] T.ID, name: [local::DB] T.NAME }
                MappingTests
                [
                    rows
                    (
                        query: |local::P.all()->project([x|$x.name, x|$x.id], ['name', 'id']);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,a\\n2,b\\n\\n\\n'> ];
                        assert: '[{"values":["a",1]},{"values":["b",2]}]';
                    ),
                    otherOrder
                    (
                        query: |local::P.all()->project([x|$x.name, x|$x.id], ['name', 'id']);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,a\\n2,b\\n'> ];
                        assert: '[{"values":["b",2]},{"values":["a",1]}]';
                    ),
                    absent
                    (
                        query: |local::P.all()->project([x|$x.id, x|$x.name], ['id', 'name']);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,\\n'> ];
                        assert: '{"values":[1.0,null]}';
                    ),
                    brokenLines
                    (
                        query: |local::P.all()->project([x|$x.id], ['id']);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,a\\n2,b\\n'> ];
                        assert: '[{"values":[1]},\\n {"values":[2]}]';
                    ),
                    aBreakInAText
                    (
                        query: |local::P.all()->project([x|$x.name], ['name']);
                        data: [ <Relational, CSV, local::DB, 'default\nT\nID,NAME\n1,a\n'> ];
                        assert: '[{"values":["a\nb"]}]';
                    ),
                    objects
                    (
                        query: |local::P.all()->graphFetch(#{ local::P { name } }#)->serialize(#{ local::P { name } }#);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,a\\n2,b\\n'> ];
                        assert: '[{"name":"a"},{"name":"b"}]';
                    ),
                    oneObject
                    (
                        query: |local::P.all()->graphFetch(#{ local::P { name } }#)->serialize(#{ local::P { name } }#);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,a\\n'> ];
                        assert: '{"name":"a"}';
                    ),
                    twoInputs
                    (
                        query: |local::P.all()->project([x|$x.id], ['id']);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,a\\n'>,
                                <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n2,b\\n'> ];
                        assert: '[]';
                    ),
                    statements
                    (
                        query: |local::P.all()->project([x|$x.id], ['id']);
                        data: [ <Relational, SQL, local::DB, 'Create Table T (ID INT, NAME VARCHAR(32));'> ];
                        assert: '[]';
                    ),
                    quoted
                    (
                        query: |local::P.all()->project([x|$x.id], ['id']);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,"a,b"\\n'> ];
                        assert: '[{"values":[1]}]';
                    )
                ]
            )
            Mapping local::MM
            (
                *local::U: Pure { ~src local::S full: $src.first + '!' }
                MappingTests
                [
                    transformed
                    (
                        query: |local::U.all()->graphFetch(#{ local::U { full } }#)->serialize(#{ local::U { full } }#);
                        data: [ <Object, JSON, local::S, '[{"first":"Ada"},{"first":"Bo"}]'> ];
                        assert: '[{"full":"Ada!"},{"full":"Bo!"}]';
                    )
                ]
            )
            """;

    /** The first character of a text is at index 0 where no flag says otherwise, and legend-engine's legacy runner plans
     *  with none, whatever the query answers: a Relation's substring is the database's too. */
    private static final String A_RELATION = """
            ###Pure
            Class local::P { name: String[0..1]; }
            ###Relational
            Database local::DB ( Table T (ID INTEGER PRIMARY KEY, NAME VARCHAR(32)) )
            ###Mapping
            Mapping local::M
            (
                *local::P: Relational { ~mainTable [local::DB] T name: [local::DB] T.NAME }
                MappingTests
                [
                    aRelation
                    (
                        query: |local::P.all()->project(~[n: x|$x.name->toOne()->substring(1, 2)]);
                        data: [ <Relational, CSV, local::DB, 'default\\nT\\nID,NAME\\n1,abcd\\n'> ];
                        assert: '[{"values":["ab"]}]';
                    )
                ]
            )
            """;

    private static List<String> verdicts(String model) {
        try (ServiceTestRunner runner = new ServiceTestRunner(Compiler.compileModel(model),
                () -> ServiceSessions.of(LaneFloor.backend()), ServiceTestRunner.Sessions.FRESH_PER_TEST,
                LaneFloor.backend().type())) {
            return Own.model(model).elements().stream().flatMap(e -> runner.run(e).stream())
                    .map(r -> r.testable() + "." + r.suiteId() + "." + r.testId() + (r.pass() ? "" : ": " + r.reason()))
                    .toList();
        }
    }

    @Test
    void aRelationQueryIsPlannedWithNoFlag() {
        assertEquals(List.of("local::M.legacy.aRelation"), verdicts(A_RELATION));
    }

    @Test
    void eachTestRunsOnItsOwnInput() {
        List<String> verdicts = verdicts(MODEL);
        assertEquals(List.of("local::M.legacy.rows",
                "local::M.legacy.otherOrder: assert: $[0].values[0] expected 'b', got 'a'",
                "local::M.legacy.absent", "local::M.legacy.brokenLines",
                "local::M.legacy.aBreakInAText: refused by name: the legacy test's expected output holds a line break"
                        + " inside a text, which legend-engine's legacy reader refuses",
                "local::M.legacy.objects",
                "local::M.legacy.oneObject",
                "local::M.legacy.twoInputs: refused by name: Only tests with one input data set are currently"
                        + " supported; 2 supplied",
                "local::M.legacy.statements: refused by name: the legacy test's input is Relational SQL, and this"
                        + " runner reads Relational CSV and Object JSON",
                "local::M.legacy.quoted: refused by name: the legacy test's data holds a quoted cell, which this"
                        + " runner does not read",
                "local::MM.legacy.transformed"), verdicts);
    }
}
