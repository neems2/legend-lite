// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.testing.Lean;

import com.legend.database.Databases;
import com.legend.testbackend.TestBackends;
import com.legend.testbackend.StorelessRuntime;

import com.legend.Compiler;
import com.legend.compiler.element.ClassLayouts;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.typed.TypedLambda;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.exec.Sessions;
import com.legend.sql.SqlQuery;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

/**
 * The lowerer's query scope (rebuild W0.6 push 2; review #8 was the first case). Query-level lets, plan parameters
 * and lets met in expression position share one flat map that is read ahead of every row scope, so a binder spelled
 * like one of them used to read the map instead of its own scope: {@code |let x = 10; [1, 2, 3]->map(x | $x + 1)}
 * returned {@code [11, 11, 11]}. Now every such binder is renamed before lowering ({@code Lowerer.lower(List)}), so
 * the map never meets a name it does not own. Each case's old value is in its comment.
 */
class LowererLetScopeTest {

    private static List<String> values(String query) throws Exception {
        try (Sessions.Session c = TestBackends.platform().openSession()) {
            Lean.Result r = Lean.run(StorelessRuntime.with("", Databases.PLATFORM), query, StorelessRuntime.RUNTIME, c);
            Object v = r.value();
            return v instanceof List<?> l ? l.stream().map(String::valueOf).toList() : List.of(String.valueOf(v));
        }
    }

    @Test
    void mapParameterIsNotTheQueryLet() throws Exception {
        assertEquals(List.of("2", "3", "4"), values("|[1, 2, 3]->map(x | $x + 1);"));
        assertEquals(List.of("2", "3", "4"), values("|let y = 10; [1, 2, 3]->map(x | $x + 1);"));
        // was [11, 11, 11]
        assertEquals(List.of("2", "3", "4"), values("|let x = 10; [1, 2, 3]->map(x | $x + 1);"));
    }

    @Test
    void filterParameterIsNotTheQueryLet() throws Exception {
        // was [1, 2, 3]
        assertEquals(List.of("2", "3"), values("|let x = 10; [1, 2, 3]->filter(x | $x > 1);"));
    }

    @Test
    void everyBinderKindShadowsTheQueryLet() throws Exception {
        assertEquals(List.of("true"), values("|let x = 10; [1, 2, 3]->exists(x | $x == 2);"));      // was false
        assertEquals(List.of("true"), values("|let x = 10; [1, 2, 3]->forAll(x | $x < 5);"));       // was false
        assertEquals(List.of("6"), values("|let x = 10; [1, 2, 3]->fold({x, a | $x + $a}, 0);"));    // was 30
        assertEquals(List.of("6"), values("|let a = 100; [1, 2, 3]->fold({x, a | $x + $a}, 0);"));   // was 103
        assertEquals(List.of("1", "2", "3"), values("|let x = 10; [3, 1, 2]->sortBy(x | $x);"));    // was [3, 1, 2]
        // a property read on a binder spelled like a struct-valued let; was 0
        assertEquals(List.of("5"), values("|let p = ^Pair<Integer, Integer>(first = 0, second = 0);"
                + " [^Pair<Integer, Integer>(first = 5, second = 6)]->map(p | $p.first);"));
    }

    @Test
    void nestedBindersAndLetReadsThroughLambdas() throws Exception {
        // three levels spelled x; was [202, 202]
        assertEquals(List.of("32", "32"), values("|let x = 100; [1, 2]->map(x | [10, 20]->map(x | $x + 1)->sum());"));
        // a let read at depth two still resolves
        assertEquals(List.of("232", "234"),
                values("|let y = 100; [1, 2]->map(x | [10, 20]->map(z | $x + $z + $y)->sum());"));
        assertEquals(List.of("11", "12", "13"), values("|let y = 10; [1, 2, 3]->map(x | $x + $y);"));
        // a let in expression position inside a lambda, spelled like the query let
        assertEquals(List.of("3", "5", "7"), values("|let x = 10; [1, 2, 3]->map(y | {| let x = $y * 2; $x + 1;}->eval());"));
        // several statements: the second let's value and the final expression both bind x; was [100, 100, 100]
        assertEquals(List.of("4", "9", "16"), values("|let x = 10; let z = [1, 2, 3]->map(x | $x + 1); $z->map(x | $x * $x);"));
    }

    private static final String STORELESS = StorelessRuntime.with("", Databases.PLATFORM);

    /** A relation's rows, each its cells joined by "|". */
    private static List<String> rows(Lean.Result r) {
        return r.rows().stream().map(row -> String.join("|", row.stream().map(String::valueOf).toList())).toList();
    }

    private static List<String> rows(String query) throws Exception {
        try (Sessions.Session c = TestBackends.platform().openSession()) {
            return rows(Lean.run(STORELESS, query, StorelessRuntime.RUNTIME, c));
        }
    }

    /**
     * A let's value in a reducer's or a window function's constant place is read there, as a literal is: the query's
     * lets are substituted before the lowering (G½, {@code UserCallInliner}), a Boolean one choosing the aggregate's
     * flavor as a literal does. The baseline of the parameter's case below, which was dropped there until 2026-12-19.
     * Each query written whole, so the parser equivalence corpus reads it.
     */
    @Test
    void aLetInAReducersOrAWindowsConstantPlaceIsReadThere() throws Exception {
        String joined = """
                |let s = '-';
                #TDS
                    grp, code
                    A, x
                    A, x
                    B, y
                #->groupBy(~[grp], ~[codes: x | $x.code : y | $y->joinStrings($s)])->sort(~grp->ascending());
                """;
        assertEquals(List.of("A|x-x", "B|y"), rows(joined.strip()));
        String quartile = """
                |let p = 0.25;
                #TDS
                    grp, px
                    A, 1.0
                    A, 3.0
                    B, 2.0
                #->groupBy(~[grp], ~[q: x | $x.px : y | $y->percentile($p, true, true)])->sort(~grp->ascending());
                """;
        assertEquals(List.of("A|1.5", "B|2.0"), rows(quartile.strip()));
        String lagged = """
                |let n = 2;
                #TDS
                    id, px
                    1, 1.0
                    2, 2.0
                    3, 3.0
                #->extend(over(~id->ascending()), ~prev: {p, w, r | $p->lag($r, $n).px})->sort(~id->ascending());
                """;
        assertEquals(List.of("1|1.0|null", "2|2.0|null", "3|3.0|1.0"), rows(lagged.strip()));
        String population = """
                |let b = false;
                #TDS
                    grp, px
                    A, 1.0
                    A, 3.0
                #->groupBy(~[grp], ~[v: x | $x.px : y | $y->variance($b)]);
                """;
        assertEquals(List.of("A|1.0"), rows(population.strip()));
    }

    /**
     * A query's parameter in the same places is bound there, as lite's execute route binds every parameter (2026-12-19,
     * found beside PR #337's third review round: both argument loops took every variable for the reducer's own
     * collection or the window's own p, w and r, and dropped it; joinStrings($s) answered "xx").
     */
    @Test
    void aQueryParameterInAReducersOrAWindowsConstantPlaceIsBoundThere() {
        String joined = """
                {s: String[1] | #TDS
                    grp, code
                    A, x
                    A, x
                    B, y
                #->groupBy(~[grp], ~[codes: x | $x.code : y | $y->joinStrings($s)])->sort(~grp->ascending())}
                """;
        assertEquals(List.of("A|x-x", "B|y"),
                rows(Lean.service(STORELESS, joined.strip(), StorelessRuntime.RUNTIME, java.util.Map.of("s", "-"))));
        String quartile = """
                {p: Float[1] | #TDS
                    grp, px
                    A, 1.0
                    A, 3.0
                    B, 2.0
                #->groupBy(~[grp], ~[q: x | $x.px : y | $y->percentile($p, true, true)])->sort(~grp->ascending())}
                """;
        assertEquals(List.of("A|1.5", "B|2.0"),
                rows(Lean.service(STORELESS, quartile.strip(), StorelessRuntime.RUNTIME, java.util.Map.of("p", 0.25))));
        String lagged = """
                {n: Integer[1] | #TDS
                    id, px
                    1, 1.0
                    2, 2.0
                    3, 3.0
                #->extend(over(~id->ascending()), ~prev: {p, w, r | $p->lag($r, $n).px})->sort(~id->ascending())}
                """;
        assertEquals(List.of("1|1.0|null", "2|2.0|null", "3|3.0|1.0"),
                rows(Lean.service(STORELESS, lagged.strip(), StorelessRuntime.RUNTIME, java.util.Map.of("n", 2L))));
    }

    /** A reducer's Boolean argument chooses its SQL aggregate when the query is planned (variance's bias correction,
     *  percentile's ascending and continuous), where a query parameter's value is not read: refused by name, where it
     *  was dropped and the aggregate took its default flavor. */
    @Test
    void aReducersBooleanArgumentGivenByAQueryParameterIsRefusedByName() {
        String parameter = """
                {b: Boolean[1] | #TDS
                    grp, px
                    A, 1.0
                    A, 3.0
                #->groupBy(~[grp], ~[v: x | $x.px : y | $y->variance($b)])}
                """;
        com.legend.error.ModelException refused = org.junit.jupiter.api.Assertions.assertThrows(
                com.legend.error.ModelException.class,
                () -> Compiler.query(Compiler.compileModel(STORELESS), parameter.strip()).plan(StorelessRuntime.RUNTIME));
        org.junit.jupiter.api.Assertions.assertTrue(refused.getMessage().contains(
                "'s Boolean argument $b chooses its SQL aggregate when the query is planned"), refused.getMessage());
    }

    @Test
    void planParameterIsNotTheLambdaParameter() {
        // a plan parameter x bound into the query scope, then a lambda whose binder is also x: before the fix the
        // binder read the parameter and the placeholder reached an executable dialect (a loud failure there, a wrong
        // ${x} in the plan text on the engine-text path)
        ModelContext ctx = Compiler.compileModel("");
        TypedSpec typed = Compiler.query(Compiler.compileModel(""), "|[1, 2, 3]->map(x | $x + 1)").expression();
        List<TypedSpec> body = typed instanceof TypedLambda lam ? lam.body() : List.of(typed);
        Lowerer lw = new Lowerer(t -> ClassLayouts.layoutOf(ctx, t), f -> ctx.findClass(f).isPresent(),
                ctx.implementations()).bindPlanParam(
                new com.legend.planner.QueryParameters.Declared("x", com.legend.compiler.element.type.Type.Primitive.INTEGER,
                        com.legend.compiler.element.type.Multiplicity.Bounded.ONE).slot());
        SqlQuery plan = lw.lower(body);
        String sql = TestBackends.platform().dialect().render(plan);
        assertFalse(sql.contains("${x}"), sql);
    }
}
