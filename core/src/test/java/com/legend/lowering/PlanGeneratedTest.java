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
              Table U (UID INTEGER PRIMARY KEY, T_ID INTEGER, LABEL VARCHAR(50) NOT NULL, RANK INTEGER, AMT DOUBLE)
              Table V (VID INTEGER PRIMARY KEY, U_ID INTEGER NOT NULL, TAG VARCHAR(20), WEIGHT DOUBLE NOT NULL)
            )
            """;

    private static final List<String> COLUMNS = List.of("ID", "NAME", "NICK", "AGE", "LEVEL", "SCORE", "BONUS", "BORN",
            "GONE", "OK", "'unit price'");

    private static final int QUERIES = 3000;
    private static final int JOINS = 2000;
    private static final int ORDERS = 2000;
    private static final int UNIONS = 2000;
    private static final int STEPS = 3000;
    private static final int INSIDE = 2000;
    private static final int OF_EACH = 1000;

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

    // ------------------------------------------------------------------ joins

    /** A joined table's columns: whole numbers, texts, then every one. A join may leave any of them absent. */
    private record Side(String table, List<String> wholes, List<String> texts, List<String> all) {
        Side under(String prefix) {
            return new Side(table, wholes.stream().map(n -> prefix + n).toList(),
                    texts.stream().map(n -> prefix + n).toList(), all.stream().map(n -> prefix + n).toList());
        }
    }

    private static final Side U = new Side("#>{gen::DB.U}#", List.of("UID", "T_ID", "RANK"), List.of("LABEL"),
            List.of("UID", "T_ID", "LABEL", "RANK", "AMT"));
    private static final Side V = new Side("#>{gen::DB.V}#", List.of("VID", "U_ID"), List.of("TAG"),
            List.of("VID", "U_ID", "TAG", "WEIGHT"));

    /** A condition on a joined table's columns, read through {@code var}, that holds whether or not they are there. */
    private String sideTruth(String var, Side side) {
        String whole = "$" + var + "." + one(side.wholes());
        String text = "$" + var + "." + one(side.texts());
        return switch (random.nextInt(7)) {
            case 0 -> whole + "->isEmpty()";
            case 1 -> text + "->isNotEmpty()";
            case 2 -> "(" + whole + " == " + random.nextInt(5) + ")";
            case 3 -> "(" + text + " == 'Ann')";
            case 4 -> "if(" + whole + "->isEmpty(), |false, |" + whole + "->toOne() > " + random.nextInt(5) + ")";
            case 5 -> "if(" + text + "->isEmpty(), |true, |" + text + "->toOne()->startsWith('A'))";
            default -> "(" + sideTruth(var, side) + one(List.of(" && ", " || ")) + sideTruth(var, side) + ")";
        };
    }

    private String sideValue(Side side) {
        String whole = "$x." + one(side.wholes());
        String text = "$x." + one(side.texts());
        return switch (random.nextInt(5)) {
            case 0 -> "$x." + one(side.all());
            case 1 -> "if(" + whole + "->isEmpty(), |0, |" + whole + "->toOne() + " + whole(1) + ")";
            case 2 -> "if(" + text + "->isEmpty(), |" + text(1) + ", |" + text + "->toOne()->toUpper())";
            case 3 -> sideTruth("x", side);
            default -> "if(" + sideTruth("x", side) + ", |" + whole(1) + ", |" + whole(1) + ")";
        };
    }

    /** {@code side}'s table with its own conditions, and now and then the other table joined inside it. */
    private String sideRows(Side side, List<Side> gives) {
        StringBuilder q = new StringBuilder(side.table());
        for (int filters = random.nextInt(3); filters > 0; filters--) {
            q.append("->filter(s|").append(sideTruth("s", side)).append(")");
        }
        gives.add(side);
        if (side == U && random.nextInt(3) == 0) {
            String inner = V.table() + (random.nextBoolean() ? "->filter(s|" + sideTruth("s", V) + ")" : "");
            q.append("->join(").append(inner).append(", JoinKind.").append(one(List.of("LEFT", "INNER")))
                    .append(", {u, v|$u.UID == $v.U_ID}, 'n_')");
            gives.add(V.under("n_"));
            if (random.nextBoolean()) {
                q.append("->filter(s|").append(sideTruth("s", V.under("n_"))).append(")");
            }
        }
        return q.toString();
    }

    private String joinedQuery() {
        StringBuilder q = new StringBuilder("#>{gen::DB.T}#");
        for (int filters = random.nextInt(3); filters > 0; filters--) {
            q.append("->filter(x|").append(truth(1 + random.nextInt(2))).append(")");
        }
        // every joined table's columns under the names the query's row knows them by
        List<Side> joined = new ArrayList<>();
        List<String> keys = new ArrayList<>(List.of("ID", "AGE", "LEVEL"));
        int joins = 1 + random.nextInt(3);
        for (int i = 0; i < joins; i++) {
            String prefix = "j" + i + "_";
            Side side = random.nextBoolean() ? U : V;
            List<Side> gives = new ArrayList<>();
            String rows = sideRows(side, gives);
            String on = "$a." + one(keys) + " == $b." + one(side.wholes());
            if (random.nextInt(3) == 0) {
                on = "(" + on + ") && " + (random.nextBoolean() ? sideTruth("b", side) : "($a.AGE > " + random.nextInt(9) + ")");
            }
            q.append("->join(").append(rows).append(", JoinKind.").append(one(List.of("LEFT", "INNER")))
                    .append(", {a, b|").append(on).append("}, '").append(prefix).append("')");
            for (Side given : gives) {
                Side named = given.under(prefix);
                joined.add(named);
                keys.addAll(named.wholes());
            }
        }
        for (int filters = random.nextInt(3); filters > 0; filters--) {
            q.append("->filter(x|").append(random.nextBoolean() ? truth(1) : sideTruth("x", one(joined))).append(")");
        }
        switch (random.nextInt(5)) {
            case 0 -> {
                List<String> parts = new ArrayList<>();
                for (int i = 1 + random.nextInt(4); i > 0; i--) {
                    parts.add("c" + i + ": x|" + (random.nextBoolean() ? value() : sideValue(one(joined))));
                }
                q.append("->project(~[").append(String.join(", ", parts)).append("])");
            }
            case 1 -> q.append("->extend(~made: x|").append(sideValue(one(joined))).append(")");
            case 2 -> q.append("->extend(~[m1: x|").append(value()).append(", m2: x|").append(sideValue(one(joined)))
                    .append("])");
            case 3 -> {
                List<String> names = new ArrayList<>(COLUMNS);
                joined.forEach(side -> names.addAll(side.all()));
                if (random.nextInt(4) != 0) {
                    Collections.shuffle(names, random);
                    names.subList(1 + random.nextInt(names.size()), names.size()).clear();
                }
                q.append("->select(~[").append(String.join(", ", names)).append("])");
            }
            default -> { }
        }
        return q.toString();
    }

    @Test
    @DisplayName("two thousand made joins, in a row and inside one another, with conditions on either side: each is a "
            + "plan, and its statement is the fold rules' statement")
    void madeJoinsAreWrittenAlike() {
        assertTrue(BothRoads.COMPARED, "-Dlegend.plan.bothroads=true is every test lane's (tools/junit/defs.bzl)");
        ModelContext model = Compiler.compileModel(MODEL);
        int planned = 0;
        for (int i = 0; i < JOINS; i++) {
            String query = joinedQuery();
            TypedSpec typed;
            try {
                typed = Compiler.query(model, query).expression();
            } catch (RuntimeException e) {
                fail("join " + i + " does not compile: " + query + "\n" + e.getMessage(), e);
                return;
            }
            if (Plan.of(lowerer(), typed) != null) {
                planned++;
            } else {
                fail("join " + i + " is no plan: " + query);
            }
            try {
                lowerer().lower(List.of(typed));
            } catch (RuntimeException e) {
                fail("join " + i + ": " + query + "\n" + e.getMessage(), e);
            }
        }
        assertEquals(JOINS, planned, "every made join is a plan");
    }

    // ------------------------------------------------------------------ a select's last parts

    /** Some of {@code of}, at least one, in an order of their own. */
    private List<String> some(List<String> of) {
        List<String> names = new ArrayList<>(of);
        Collections.shuffle(names, random);
        return new ArrayList<>(names.subList(0, 1 + random.nextInt(names.size())));
    }

    /**
     * A table, now and then with another joined to it, a list of columns or none, and then a select's last parts in
     * a select's own order: each different row once, an order by columns of the tables, the rows cut.
     */
    private String orderedQuery() {
        StringBuilder q = new StringBuilder("#>{gen::DB.T}#");
        for (int filters = random.nextInt(3); filters > 0; filters--) {
            q.append("->filter(x|").append(truth(1 + random.nextInt(2))).append(")");
        }
        // the row's columns that are a table's own, by the names the row has them under
        List<String> keys = new ArrayList<>(COLUMNS);
        if (random.nextInt(3) == 0) {
            Side side = U.under("u_");
            q.append("->join(").append(U.table()).append(random.nextBoolean() ? "->filter(s|" + sideTruth("s", U) + ")" : "")
                    .append(", JoinKind.").append(one(List.of("LEFT", "INNER"))).append(", {a, b|$a.ID == $b.T_ID}, 'u_')");
            keys.addAll(side.all());
            // a condition no absent column passes, now and then: the column is there in every row left
            switch (random.nextInt(4)) {
                case 0 -> q.append("->filter(x|$x.u_RANK == ").append(random.nextInt(5)).append(")");
                case 1 -> q.append("->filter(x|").append(sideTruth("x", side)).append(")");
                default -> { }
            }
        }
        // the row's columns that a step made
        List<String> made = new ArrayList<>();
        switch (random.nextInt(5)) {
            case 0 -> {
                List<String> parts = new ArrayList<>();
                List<String> renamed = new ArrayList<>();
                for (String key : some(keys).subList(0, 1)) {
                    parts.add("k0: x|$x." + key);
                    renamed.add("k0");
                }
                for (int i = 1 + random.nextInt(3); i > 0; i--) {
                    if (random.nextBoolean()) {
                        parts.add("k" + i + ": x|$x." + one(keys));
                        renamed.add("k" + i);
                    } else {
                        parts.add("c" + i + ": x|" + value());
                        made.add("c" + i);
                    }
                }
                Collections.shuffle(parts, random);
                q.append("->project(~[").append(String.join(", ", parts)).append("])");
                keys = renamed;
            }
            case 1 -> {
                q.append("->extend(~made: x|").append(value()).append(")");
                made.add("made");
            }
            case 2 -> {
                keys = some(keys);
                q.append("->select(~[").append(String.join(", ", keys)).append("])");
            }
            default -> { }
        }
        switch (random.nextInt(4)) {
            case 0 -> q.append("->distinct()");
            case 1 -> {
                // the columns it names, made ones among them: the keys left are those it names
                List<String> all = new ArrayList<>(keys);
                all.addAll(made);
                List<String> named = some(all);
                q.append("->distinct(~[").append(String.join(", ", named)).append("])");
                keys = keys.stream().filter(named::contains).toList();
            }
            default -> { }
        }
        if (random.nextInt(4) != 0 && !keys.isEmpty()) {
            List<String> by = some(keys);
            by = by.subList(0, Math.min(by.size(), 1 + random.nextInt(3)));
            List<String> sorts = by.stream().map(k -> "~" + k + (random.nextBoolean() ? "->ascending()" : "->descending()")).toList();
            q.append("->sort(").append(sorts.size() == 1 ? sorts.get(0) : "[" + String.join(", ", sorts) + "]").append(")");
        }
        int n = random.nextInt(20);
        switch (random.nextInt(6)) {
            case 0 -> q.append("->limit(").append(n).append(")");
            case 1 -> q.append("->drop(").append(n).append(")");
            case 2 -> q.append("->drop(").append(n).append(")->limit(").append(1 + random.nextInt(9)).append(")");
            case 3 -> q.append("->slice(").append(n).append(", ").append(n + random.nextInt(9)).append(")");
            case 4 -> q.append("->slice(0, ").append(n).append(")");
            default -> { }
        }
        return q.toString();
    }

    @Test
    @DisplayName("two thousand made queries that end as a select ends, with each different row once, an order and a "
            + "cut: each is a plan, and its statement is the fold rules' statement")
    void madeOrdersAreWrittenAlike() {
        assertTrue(BothRoads.COMPARED, "-Dlegend.plan.bothroads=true is every test lane's (tools/junit/defs.bzl)");
        ModelContext model = Compiler.compileModel(MODEL);
        for (int i = 0; i < ORDERS; i++) {
            String query = orderedQuery();
            TypedSpec typed;
            try {
                typed = Compiler.query(model, query).expression();
            } catch (RuntimeException e) {
                fail("order " + i + " does not compile: " + query + "\n" + e.getMessage(), e);
                return;
            }
            if (Plan.of(lowerer(), typed) == null) {
                fail("order " + i + " is no plan: " + query);
            }
            try {
                lowerer().lower(List.of(typed));
            } catch (RuntimeException e) {
                fail("order " + i + ": " + query + "\n" + e.getMessage(), e);
            }
        }
    }

    /** One query of rows put together: T's rows as the columns {@code id}, {@code name} and {@code n}, with conditions
     *  on them, now and then with last parts of its own, a join under it, or itself rows put together. */
    private String part(int depth) {
        if (depth > 0 && random.nextInt(6) == 0) {
            String inner = "(" + parts(depth - 1) + ")";
            return switch (random.nextInt(4)) {
                case 0 -> inner + "->filter(r|$r.n > " + random.nextInt(50) + ")";
                case 1 -> inner + "->distinct()";
                case 2 -> inner + "->limit(" + (1 + random.nextInt(9)) + ")";
                default -> inner;
            };
        }
        StringBuilder q = new StringBuilder("#>{gen::DB.T}#");
        for (int filters = random.nextInt(3); filters > 0; filters--) {
            q.append("->filter(x|").append(truth(1 + random.nextInt(2))).append(")");
        }
        if (random.nextInt(5) == 0) {
            q.append("->join(").append(U.table()).append(", JoinKind.").append(one(List.of("LEFT", "INNER")))
                    .append(", {a, b|$a.ID == $b.T_ID}, 'u_')");
            if (random.nextBoolean()) {
                q.append("->filter(x|$x.u_RANK == ").append(random.nextInt(5)).append(")");
            }
        }
        q.append("->project(~[id: x|$x.ID, name: x|").append(one(List.of("$x.NAME", "$x.NAME + '!'", "'none'")))
                .append(", n: x|").append(one(List.of("$x.AGE", "$x.AGE + 1", "$x.ID * 2", "7"))).append("])");
        switch (random.nextInt(8)) {
            case 0 -> q.append("->distinct()");
            case 1 -> q.append("->sort(~id->ascending())->limit(").append(1 + random.nextInt(9)).append(")");
            case 2 -> q.append("->limit(").append(1 + random.nextInt(9)).append(")");
            default -> { }
        }
        return q.toString();
    }

    /** Two to four queries put together, in a row or one inside another. */
    private String parts(int depth) {
        StringBuilder q = new StringBuilder(part(depth));
        for (int more = 1 + random.nextInt(3); more > 0; more--) {
            if (random.nextInt(4) == 0) {
                q.append("->concatenate(").append(part(depth)).append("->concatenate(").append(part(depth)).append("))");
            } else {
                q.append("->concatenate(").append(part(depth)).append(")");
            }
        }
        return q.toString();
    }

    private String unionQuery() {
        StringBuilder q = new StringBuilder(parts(2));
        List<String> keys = List.of("id", "name", "n");
        if (random.nextInt(5) == 0) {
            // as a table's other side, or with a table beside it
            if (random.nextBoolean()) {
                return "#>{gen::DB.U}#->join(" + q + (random.nextBoolean() ? "->filter(r|$r.n > 3)" : "")
                        + ", JoinKind." + one(List.of("LEFT", "INNER")) + ", {a, b|$a.T_ID == $b.id}, 'p_')"
                        + (random.nextBoolean() ? "->filter(x|$x.RANK == 1)" : "");
            }
            q.append(random.nextBoolean() ? "->filter(r|$r.n > 3)" : "").append("->join(").append(U.table())
                    .append(", JoinKind.").append(one(List.of("LEFT", "INNER"))).append(", {a, b|$a.id == $b.T_ID}, 'u_')");
            keys = List.of("id", "name", "n", "u_UID", "u_LABEL", "u_RANK");
        }
        for (int filters = random.nextInt(3); filters > 0; filters--) {
            q.append("->filter(r|").append(one(List.of("$r.n > " + random.nextInt(60), "$r.id < " + random.nextInt(900),
                    "$r.name->startsWith('A')", "($r.n > 5) && ($r.id > 2)", "$r.name != 'none'"))).append(")");
        }
        boolean listed = true;
        switch (random.nextInt(5)) {
            case 0 -> {
                q.append("->project(~[k: r|$r.").append(one(keys)).append(", m: r|$r.n + ").append(random.nextInt(9))
                        .append(", again: r|$r.").append(one(keys)).append("])");
                keys = List.of("k", "again");
            }
            case 1 -> q.append("->extend(~made: r|$r.n * 2)");
            case 2 -> {
                keys = some(keys);
                q.append("->select(~[").append(String.join(", ", keys)).append("])");
            }
            default -> listed = false;
        }
        switch (random.nextInt(4)) {
            case 0 -> q.append("->distinct()");
            case 1 -> {
                if (!listed) {
                    keys = some(keys);
                    q.append("->distinct(~[").append(String.join(", ", keys)).append("])");
                }
            }
            default -> { }
        }
        if (random.nextInt(3) != 0) {
            List<String> by = some(keys);
            by = by.subList(0, Math.min(by.size(), 1 + random.nextInt(2)));
            List<String> sorts = by.stream().map(k -> "~" + k + (random.nextBoolean() ? "->ascending()" : "->descending()")).toList();
            q.append("->sort(").append(sorts.size() == 1 ? sorts.get(0) : "[" + String.join(", ", sorts) + "]").append(")");
        }
        switch (random.nextInt(4)) {
            case 0 -> q.append("->limit(").append(random.nextInt(20)).append(")");
            case 1 -> q.append("->drop(").append(random.nextInt(20)).append(")->limit(").append(1 + random.nextInt(9)).append(")");
            default -> { }
        }
        return q.toString();
    }

    @Test
    @DisplayName("two thousand made queries over the rows of several queries put together, in a row and one inside "
            + "another, with conditions, joins, a list, each different row, an order and a cut over them: each is a "
            + "plan, and its statement is the fold rules' statement")
    void madeUnionsAreWrittenAlike() {
        assertTrue(BothRoads.COMPARED, "-Dlegend.plan.bothroads=true is every test lane's (tools/junit/defs.bzl)");
        ModelContext model = Compiler.compileModel(MODEL);
        for (int i = 0; i < UNIONS; i++) {
            String query = unionQuery();
            TypedSpec typed;
            try {
                typed = Compiler.query(model, query).expression();
            } catch (RuntimeException e) {
                fail("union " + i + " does not compile: " + query + "\n" + e.getMessage(), e);
                return;
            }
            if (Plan.of(lowerer(), typed) == null) {
                fail("union " + i + " is no plan: " + query);
            }
            try {
                lowerer().lower(List.of(typed));
            } catch (RuntimeException e) {
                fail("union " + i + ": " + query + "\n" + e.getMessage(), e);
            }
        }
    }

    /** Three columns of the table, and the same three with two of them the other way round. */
    private static final String SOME = "#>{gen::DB.T}#->project(~[ID: x|$x.ID, AGE: x|$x.AGE, NAME: x|$x.NAME])";
    private static final String OTHERS = "#>{gen::DB.T}#->project(~[ID: x|$x.AGE, AGE: x|$x.ID, NAME: x|$x.NAME])";

    /**
     * A table, or the rows of two queries put together (each one, or each different one once), and then from two to
     * six steps in any order: conditions, lists of columns, sorts, cuts, each different row once, joins. A step reads
     * the columns the rows have by then, a table's own under the names the rows have them by and, now and then, one a
     * step worked out; a list names a column as the rows had it, or anew.
     */
    private String stepsQuery() {
        StringBuilder q = new StringBuilder("#>{gen::DB.T}#");
        // whole numbers that are never absent, a table's own columns, and the columns a step worked out
        List<String> wholes = new ArrayList<>(List.of("ID", "AGE"));
        List<String> own = new ArrayList<>(COLUMNS);
        List<String> made = new ArrayList<>();
        int begins = random.nextInt(10);
        if (begins >= 8) {
            q = new StringBuilder(SOME + "->concatenate(" + OTHERS + ")");
            own = new ArrayList<>(List.of("ID", "AGE", "NAME"));
        } else if (begins >= 6) {
            q.append("->concatenate(#>{gen::DB.T}#").append(one(List.of("", "->filter(x|$x.AGE > 3)",
                    "->sort(~ID->ascending())->limit(5)", "->concatenate(#>{gen::DB.T}#->limit(2))"))).append(")");
        }
        if (begins >= 6 && begins % 2 == 1) {
            q.append("->distinct()");
        }
        int joins = 0;
        int names = 0;
        for (int steps = 2 + random.nextInt(5); steps > 0; steps--) {
            List<String> all = new ArrayList<>(own);
            all.addAll(made);
            int kind = random.nextInt(13);
            if (kind <= 1 && !wholes.isEmpty()) {
                String read = !made.isEmpty() && random.nextInt(4) == 0 ? one(made) : one(wholes);
                q.append("->filter(x|$x.").append(read).append(" > ").append(random.nextInt(50)).append(")");
            } else if (kind == 2) {
                List<String> kept = some(all);
                q.append("->select(~[").append(String.join(", ", kept)).append("])");
                wholes.retainAll(kept);
                own.retainAll(kept);
                made.retainAll(kept);
            } else if (kind == 3 && !own.isEmpty()) {
                List<String> parts = new ArrayList<>();
                List<String> renamedWholes = new ArrayList<>();
                List<String> renamed = new ArrayList<>();
                List<String> picked = some(own);
                for (String column : picked.subList(0, Math.min(picked.size(), 1 + random.nextInt(3)))) {
                    String name = random.nextInt(3) == 0 && !column.startsWith("'") ? column : "k" + names++;
                    parts.add(name + ": x|$x." + column);
                    renamed.add(name);
                    if (wholes.contains(column)) {
                        renamedWholes.add(name);
                    }
                }
                List<String> worked = new ArrayList<>();
                if (!wholes.isEmpty() && random.nextBoolean()) {
                    String name = "c" + names++;
                    parts.add(name + ": x|$x." + one(wholes) + " + " + random.nextInt(9));
                    worked.add(name);
                }
                q.append("->project(~[").append(String.join(", ", parts)).append("])");
                wholes = renamedWholes;
                own = renamed;
                made = worked;
            } else if (kind == 4 && !wholes.isEmpty()) {
                String name = "e" + names++;
                q.append("->extend(~").append(name).append(": x|$x.").append(one(wholes)).append(" * 2)");
                made.add(name);
            } else if (kind <= 6) {
                List<String> by = some(random.nextInt(5) == 0 || own.isEmpty() ? all : own);
                by = by.subList(0, Math.min(by.size(), 1 + random.nextInt(2)));
                List<String> sorts = by.stream()
                        .map(k -> "~" + k + (random.nextBoolean() ? "->ascending()" : "->descending()")).toList();
                q.append("->sort(").append(sorts.size() == 1 ? sorts.get(0) : "[" + String.join(", ", sorts) + "]")
                        .append(")");
            } else if (kind == 7) {
                q.append("->limit(").append(1 + random.nextInt(20)).append(")");
            } else if (kind == 8) {
                q.append("->drop(").append(random.nextInt(20)).append(")");
            } else if (kind == 9) {
                int start = random.nextInt(3) == 0 ? 0 : random.nextInt(9);
                q.append("->slice(").append(start).append(", ").append(start + 1 + random.nextInt(9)).append(")");
            } else if (kind == 10) {
                if (random.nextBoolean()) {
                    q.append("->distinct()");
                } else {
                    List<String> kept = some(all);
                    q.append("->distinct(~[").append(String.join(", ", kept)).append("])");
                    wholes.retainAll(kept);
                    own.retainAll(kept);
                    made.retainAll(kept);
                }
            } else if (kind == 11 && !wholes.isEmpty() && joins < 2) {
                String prefix = "u" + joins++ + "_";
                List<Side> gives = new ArrayList<>();
                String side = random.nextInt(3) == 0 ? sideRows(U, gives) : U.table();
                q.append("->join(").append(side).append(", JoinKind.").append(one(List.of("LEFT", "INNER")))
                        .append(", {a, b|$a.").append(one(wholes)).append(" == $b.T_ID}, '").append(prefix).append("')");
                for (Side given : gives.isEmpty() ? List.of(U) : gives) {
                    own.addAll(given.under(prefix).all());
                }
            } else {
                q.append("->limit(").append(1 + random.nextInt(20)).append(")");
            }
        }
        return q.toString();
    }

    @Test
    @DisplayName("three thousand made queries of steps in any order: each compiles, most are a plan, many of those a "
            + "plan of several selects, and a plan's statement is the fold rules' statement")
    void madeStepsAreWrittenAlike() {
        assertTrue(BothRoads.COMPARED, "-Dlegend.plan.bothroads=true is every test lane's (tools/junit/defs.bzl)");
        ModelContext model = Compiler.compileModel(MODEL);
        int planned = 0;
        int several = 0;
        for (int i = 0; i < STEPS; i++) {
            String query = stepsQuery();
            TypedSpec typed;
            try {
                typed = Compiler.query(model, query).expression();
            } catch (RuntimeException e) {
                fail("steps " + i + " do not compile: " + query + "\n" + e.getMessage(), e);
                return;
            }
            Plan plan = Plan.of(lowerer(), typed);
            if (plan != null) {
                planned++;
                several += plan.steps.get(0) instanceof Plan.Rows ? 1 : 0;
            }
            try {
                lowerer().lower(List.of(typed));
            } catch (RuntimeException e) {
                fail("steps " + i + ": " + query + "\n" + e.getMessage(), e);
            }
        }
        assertTrue(planned > STEPS * 3 / 4, planned + " of " + STEPS + " are plans");
        assertTrue(several > STEPS / 2, several + " of " + STEPS + " are plans of several selects");
    }

    // ------------------------------------------------------------------ a table query inside a value

    /** U's rows that belong to the row read as {@code x}, with conditions and steps of their own; now and then with
     *  a question about V's rows inside them, which belong to the U row and may read the row read as {@code x}. */
    private String rowsInside() {
        StringBuilder on = new StringBuilder("($u.T_ID == $x.ID)");
        if (random.nextBoolean()) {
            on.append(" && ").append(sideTruth("u", U));
        }
        if (random.nextInt(3) == 0) {
            String theirs = "($v.U_ID == $u.UID)" + (random.nextBoolean() ? " && ($v.VID > $x.AGE)" : "")
                    + (random.nextBoolean() ? " && " + sideTruth("v", V) : "");
            on.append(" && ").append(random.nextBoolean() ? "!" : "").append(V.table()).append("->filter(v|")
                    .append(theirs).append(")->isEmpty()");
        }
        StringBuilder q = new StringBuilder(U.table()).append(cutOrOnce()).append("->filter(u|").append(on).append(")");
        switch (random.nextInt(8)) {
            case 0 -> q.append("->select(~[UID, LABEL])");
            case 1 -> q.append("->project(~[next: u|$u.UID + 1, label: u|$u.LABEL->toUpper()])");
            case 2 -> q.append("->distinct()");
            case 3 -> q.append("->sort(~UID->ascending())->limit(").append(1 + random.nextInt(3)).append(")");
            default -> { }
        }
        return q.toString();
    }

    /** Now and then a step after which a condition is on a table of its own: each row once, or a cut. */
    private String cutOrOnce() {
        return switch (random.nextInt(6)) {
            case 0 -> "->distinct()";
            case 1 -> "->limit(" + (1 + random.nextInt(50)) + ")";
            default -> "";
        };
    }

    /** A question about the rows inside, asked of the row read as {@code x}. */
    private String asked() {
        return switch (random.nextInt(6)) {
            case 0 -> rowsInside() + "->isNotEmpty()";
            case 1 -> rowsInside() + "->isEmpty()";
            case 2 -> "!" + rowsInside() + "->isEmpty()";
            case 3 -> "(" + rowsInside() + "->size() > " + random.nextInt(3) + ")";
            case 4 -> "$x.ID->in(" + U.table() + "->select(~[T_ID]))";
            default -> U.table() + "->exists(u|($u.T_ID == $x.ID)"
                    + (random.nextBoolean() ? " && " + sideTruth("u", U) : "") + ")";
        };
    }

    /** A table with a question about another table's rows asked of each row: in a condition, alone or beside a
     *  condition on the row, or as a column; now and then under an order and a cut. */
    private String insideQuery() {
        StringBuilder q = new StringBuilder("#>{gen::DB.T}#");
        if (random.nextBoolean()) {
            q.append("->filter(x|").append(truth(1)).append(")");
        }
        int place = random.nextInt(5);
        // an extend over rows cut, or each once, is the fold rules' still
        if (place != 3) {
            q.append(cutOrOnce());
        }
        switch (place) {
            case 0 -> q.append("->filter(x|").append(asked()).append(")");
            case 1 -> q.append("->filter(x|").append(truth(1)).append(one(List.of(" && ", " || "))).append(asked())
                    .append(")");
            case 2 -> q.append("->filter(x|").append(asked()).append(one(List.of(" && ", " || "))).append(asked())
                    .append(")");
            case 3 -> q.append("->extend(~has: x|").append(asked()).append(")");
            default -> q.append("->project(~[ID: x|$x.ID, has: x|").append(asked()).append(", count: x|")
                    .append(rowsInside()).append("->size()])");
        }
        if (random.nextInt(3) == 0) {
            q.append("->sort(~ID->ascending())->limit(").append(1 + random.nextInt(20)).append(")");
        }
        return q.toString();
    }

    @Test
    @DisplayName("two thousand made queries with a table query inside a value, in a condition or a column, one inside "
            + "another: each is a plan, and its statement is the fold rules' statement")
    void madeQueriesInsideValuesAreWrittenAlike() {
        assertTrue(BothRoads.COMPARED, "-Dlegend.plan.bothroads=true is every test lane's (tools/junit/defs.bzl)");
        ModelContext model = Compiler.compileModel(MODEL);
        for (int i = 0; i < INSIDE; i++) {
            String query = insideQuery();
            TypedSpec typed;
            try {
                typed = Compiler.query(model, query).expression();
            } catch (RuntimeException e) {
                fail("query " + i + " does not compile: " + query + "\n" + e.getMessage(), e);
                return;
            }
            Plan plan = Plan.of(lowerer(), typed);
            if (plan == null) {
                fail("query " + i + " is no plan: " + query);
            }
            try {
                lowerer().lower(List.of(typed));
            } catch (RuntimeException e) {
                fail("query " + i + ": " + query + "\n" + e.getMessage(), e);
            }
        }
    }

    /** A question asked of each of U's rows by a function inside a value, about V's rows: they belong to the U row,
     *  or read a column of it that a question about V's rows worked out, and now and then the row read as
     *  {@code x}. */
    private String askedOfEach() {
        StringBuilder rows = new StringBuilder(U.table()).append(cutOrOnce());
        String theirs = "($d.U_ID == $t.UID)";
        String each = one(List.of("->exists(t|", "->forAll(t|"));
        int made = random.nextInt(4);
        if (made < 2) {
            // forAll reads a column worked out before it as many values
            each = "->exists(t|";
        }
        switch (made) {
            case 0 -> {
                rows.append("->extend(~n: f|").append(V.table()).append("->filter(c|$c.U_ID == $f.UID)->size())");
                theirs = random.nextBoolean() ? "($d.VID > $t.n)" : theirs + " && ($d.VID > $t.n)";
            }
            case 1 -> {
                rows.append("->extend(~n: f|").append(V.table())
                        .append("->filter(c|$c.U_ID == $f.UID)->isNotEmpty())");
                theirs = (random.nextBoolean() ? "($d.VID == $x.ID)" : theirs) + " && $t.n";
            }
            case 2 -> theirs = "($d.U_ID == $x.ID)";
            default -> { }
        }
        if (random.nextBoolean()) {
            theirs += " && ($d.VID > $x.AGE)";
        }
        // asked of V's rows as rows kept, or by a function of its own inside the one that binds the U row
        String inside = random.nextInt(3) == 0 ? V.table() + "->exists(d|" + theirs + ")"
                : "(" + V.table() + "->filter(d|" + theirs + ")"
                        + one(List.of("->isNotEmpty()", "->isEmpty()", "->size() > 1")) + ")";
        return rows + each + (random.nextBoolean() ? "($t.T_ID == $x.ID) && " : "") + inside + ")";
    }

    @Test
    @DisplayName("a thousand made queries with a table query inside a function inside a value, which reads the row "
            + "the function binds or the row outside: each is written, a plan's statement as the fold rules' statement")
    void madeQueriesInsideAFunctionInsideAValueAreWritten() {
        assertTrue(BothRoads.COMPARED, "-Dlegend.plan.bothroads=true is every test lane's (tools/junit/defs.bzl)");
        ModelContext model = Compiler.compileModel(MODEL);
        int planned = 0;
        for (int i = 0; i < OF_EACH; i++) {
            String query = "#>{gen::DB.T}#" + cutOrOnce() + "->filter(x|" + askedOfEach() + ")";
            TypedSpec typed;
            try {
                typed = Compiler.query(model, query).expression();
            } catch (RuntimeException e) {
                fail("query " + i + " does not compile: " + query + "\n" + e.getMessage(), e);
                return;
            }
            if (Plan.of(lowerer(), typed) != null) {
                planned++;
            }
            try {
                lowerer().lower(List.of(typed));
            } catch (RuntimeException e) {
                fail("query " + i + ": " + query + "\n" + e.getMessage(), e);
            }
        }
        assertTrue(planned > OF_EACH / 10, "only " + planned + " of the made queries are plans");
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
