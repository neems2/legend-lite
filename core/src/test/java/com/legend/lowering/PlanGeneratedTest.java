// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.typed.TypedSpec;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.fail;

/**
 * Queries by the thousand of the kinds a {@link Plan} takes, each written from its plan and by the fold rules: the
 * two statements are one, or {@link BothRoads} refuses the query. The queries are made from a fixed seed, so a
 * failure names the same query on every run.
 */
class PlanGeneratedTest {

    private static final String MODEL = """
            ###Relational
            Database gen::DB
            (
              Table T (ID INTEGER PRIMARY KEY, NAME VARCHAR(100) NOT NULL, NICK VARCHAR(50), AGE INTEGER NOT NULL,
                       LEVEL INTEGER, SCORE DOUBLE NOT NULL, BONUS DOUBLE, BORN DATE NOT NULL, GONE DATE,
                       OK BIT NOT NULL, "unit price" DOUBLE NOT NULL)
            )
            """;

    private static final List<String> COLUMNS = List.of("ID", "NAME", "NICK", "AGE", "LEVEL", "SCORE", "BONUS", "BORN",
            "GONE", "OK", "'unit price'");

    private static final int QUERIES = 3000;

    private final Random random = new Random(20261230L);

    private static Lowerer lowerer() {
        return new Lowerer(PlatformRegistrations.catalogTable())
                .withTarget(() -> com.legend.testbackend.TestBackends.platform().dialect().facts());
    }

    private <T> T one(List<T> of) {
        return of.get(random.nextInt(of.size()));
    }

    private String whole(int depth) {
        if (depth <= 0 || random.nextInt(3) == 0) {
            return one(List.of("$x.ID", "$x.AGE", "7", "0", "(0 - 3)", "$x.NAME->length()"));
        }
        return switch (random.nextInt(5)) {
            case 0 -> "(" + whole(depth - 1) + " + " + whole(depth - 1) + ")";
            case 1 -> "(" + whole(depth - 1) + " - " + whole(depth - 1) + ")";
            case 2 -> "(" + whole(depth - 1) + " * " + whole(depth - 1) + ")";
            case 3 -> whole(depth - 1) + "->abs()";
            default -> "if(" + truth(depth - 1) + ", |" + whole(depth - 1) + ", |" + whole(depth - 1) + ")";
        };
    }

    private String real(int depth) {
        if (depth <= 0 || random.nextInt(3) == 0) {
            return one(List.of("$x.SCORE", "$x.'unit price'", "1.5", "0.0"));
        }
        return switch (random.nextInt(3)) {
            case 0 -> "(" + real(depth - 1) + " + " + real(depth - 1) + ")";
            case 1 -> "(" + real(depth - 1) + " * " + real(depth - 1) + ")";
            default -> "if($x.BONUS->isEmpty(), |" + real(depth - 1) + ", |$x.BONUS->toOne())";
        };
    }

    private String text(int depth) {
        if (depth <= 0 || random.nextInt(3) == 0) {
            return one(List.of("$x.NAME", "'Ann'", "''", "$x.AGE->toString()"));
        }
        return switch (random.nextInt(5)) {
            case 0 -> text(depth - 1) + "->toUpper()";
            case 1 -> text(depth - 1) + "->toLower()";
            case 2 -> "(" + text(depth - 1) + " + " + text(depth - 1) + ")";
            case 3 -> text(depth - 1) + "->trim()";
            default -> "if($x.NICK->isEmpty(), |" + text(depth - 1) + ", |$x.NICK->toOne())";
        };
    }

    private String truth(int depth) {
        if (depth <= 0 || random.nextInt(4) == 0) {
            return one(List.of("$x.OK", "$x.NICK->isEmpty()", "$x.NICK->isNotEmpty()", "$x.LEVEL->isEmpty()",
                    "$x.BONUS->isNotEmpty()", "$x.GONE->isEmpty()", "($x.NICK == 'Bo')", "($x.LEVEL == 3)",
                    "($x.BORN > %2020-01-01)", "($x.BORN == %1999-12-31)", "$x.AGE->in([1, 2, 3])",
                    "$x.NAME->in(['Ann', 'Bob'])", "$x.NAME->startsWith('A')", "$x.NAME->endsWith('n')",
                    "$x.NAME->contains('nn')"));
        }
        String compare = one(List.of(" > ", " < ", " >= ", " <= ", " == ", " != "));
        return switch (random.nextInt(6)) {
            case 0 -> "(" + whole(depth - 1) + compare + whole(depth - 1) + ")";
            case 1 -> "(" + real(depth - 1) + compare + real(depth - 1) + ")";
            case 2 -> "(" + text(depth - 1) + one(List.of(" == ", " != ")) + text(depth - 1) + ")";
            case 3 -> "!(" + truth(depth - 1) + ")";
            case 4 -> "(" + truth(depth - 1) + " && " + truth(depth - 1) + ")";
            default -> "(" + truth(depth - 1) + " || " + truth(depth - 1) + ")";
        };
    }

    private String value() {
        int depth = random.nextInt(3);
        return switch (random.nextInt(5)) {
            case 0 -> whole(depth);
            case 1 -> real(depth);
            case 2 -> text(depth);
            case 3 -> truth(depth);
            default -> "$x." + one(COLUMNS);
        };
    }

    private String made(int columns, boolean ownNames) {
        List<String> parts = new ArrayList<>();
        for (int i = 0; i < columns; i++) {
            // a table's column under its own name, now and then: the fold rules write that one as itself
            if (ownNames && random.nextInt(4) == 0) {
                String own = one(List.of("ID", "NAME", "AGE", "SCORE"));
                if (parts.stream().noneMatch(p -> p.startsWith(own + ":"))) {
                    parts.add(own + ": x|$x." + own);
                    continue;
                }
            }
            parts.add("c" + i + ": x|" + value());
        }
        return "~[" + String.join(", ", parts) + "]";
    }

    private String query() {
        StringBuilder q = new StringBuilder("#>{gen::DB.T}#");
        for (int filters = random.nextInt(4); filters > 0; filters--) {
            q.append("->filter(x|").append(truth(1 + random.nextInt(3))).append(")");
        }
        switch (random.nextInt(5)) {
            case 0 -> q.append("->project(").append(made(1 + random.nextInt(4), true)).append(")");
            case 1 -> q.append("->extend(").append(made(1 + random.nextInt(2), false)).append(")");
            case 2 -> q.append("->extend(~made: x|").append(value()).append(")");
            case 3 -> {
                List<String> names = new ArrayList<>(COLUMNS);
                // the whole row in the table's order, now and then: the fold rules list its columns all the same
                if (random.nextInt(4) != 0) {
                    Collections.shuffle(names, random);
                    names = names.subList(0, 1 + random.nextInt(names.size()));
                }
                q.append("->select(~[").append(String.join(", ", names)).append("])");
            }
            default -> { }
        }
        return q.toString();
    }

    @Test
    @DisplayName("three thousand made queries: each is a plan, and its statement is the fold rules' statement")
    void madeQueriesAreWrittenAlike() {
        assertTrue(BothRoads.COMPARED, "-Dlegend.plan.bothroads=true is every test lane's (tools/junit/defs.bzl)");
        ModelContext model = Compiler.compileModel(MODEL);
        int planned = 0;
        for (int i = 0; i < QUERIES; i++) {
            String query = query();
            TypedSpec typed = Compiler.query(model, query).expression();
            if (Plan.of(lowerer(), typed) != null) {
                planned++;
            }
            try {
                lowerer().lower(List.of(typed));
            } catch (RuntimeException e) {
                fail("query " + i + ": " + query + "\n" + e.getMessage(), e);
            }
        }
        assertEquals(QUERIES, planned, "every made query is a plan");
    }
}
