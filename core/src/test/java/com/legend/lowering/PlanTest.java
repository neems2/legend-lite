// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.Compiler;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlSelect;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Which queries are written from a {@link Plan}, and that a planned statement is the one the fold rules write
 * ({@link BothRoads}, on in every test lane).
 */
class PlanTest {

    private static final String MODEL = """
            ###Relational
            Database test::DB
            (
              Table T_PERSON (NAME VARCHAR(100) NOT NULL, AGE INTEGER NOT NULL, FIRM VARCHAR(50))
              Table T_FIRM (F_NAME VARCHAR(50) NOT NULL, CITY VARCHAR(50) NOT NULL)
            )
            """;

    private static final String PERSON = "#>{test::DB.T_PERSON}#";

    private static TypedSpec typed(String query) {
        return Compiler.query(Compiler.compileModel(MODEL), query).expression();
    }

    private static Lowerer lowerer() {
        return new Lowerer(PlatformRegistrations.catalogTable());
    }

    private static @com.legend.base.Nullable Plan planOf(String query) {
        return Plan.of(lowerer(), typed(query));
    }

    @Test
    @DisplayName("the test lanes write a planned statement both ways")
    void theLanesCompare() {
        assertTrue(BothRoads.COMPARED, "-Dlegend.plan.bothroads=true is every test lane's (tools/junit/defs.bzl)");
    }

    @ParameterizedTest
    @DisplayName("a table, the conditions on its rows and one list of columns over them are a plan")
    @ValueSource(strings = {
        PERSON,
        PERSON + "->filter(x|$x.AGE > 30)",
        PERSON + "->filter(x|$x.AGE > 30)->filter(x|$x.FIRM->isNotEmpty() && $x.NAME->startsWith('A'))",
        PERSON + "->filter(x|$x.AGE > 30)->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])",
        PERSON + "->project(~[name: x|$x.NAME->toUpper(), firm: x|if($x.FIRM->isEmpty(), |'none', |$x.FIRM->toOne())])",
        PERSON + "->filter(x|$x.AGE > 30)->extend(~older: x|$x.AGE + 1)",
        PERSON + "->filter(x|$x.NAME->in(['Ann', 'Bob']))->select(~[NAME, FIRM])",
        PERSON + "->select(~[AGE])",
        PERSON + "->select(~[NAME, AGE, FIRM])",
        PERSON + "->project(~[NAME: x|$x.NAME, AGE: x|$x.AGE])",
        // a value with a row of its own inside it
        PERSON + "->filter(x|[30, 40]->exists(y|$y == $x.AGE))",
    })
    void planned(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertInstanceOf(Plan.Read.class, plan.steps.get(0));
        // the statement written from the plan is the fold rules' statement, or this throws (BothRoads)
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("a plan's steps are the query's, in order, and its columns are numbered where they are born")
    void stepsAndColumns() {
        Plan plan = planOf(PERSON + "->filter(x|$x.AGE > 30)->filter(x|$x.AGE < 60)"
                + "->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])");
        assertNotNull(plan);
        assertEquals(List.of(Plan.Read.class, Plan.Filter.class, Plan.Filter.class, Plan.Compute.class),
                plan.steps.stream().map(Object::getClass).toList());
        // AGE and NAME of the table, each once however often it is read, then the two made
        assertEquals(4, plan.columns());
        assertEquals(List.of("AGE", "NAME", "name", "older"),
                List.of(plan.nameOf(0), plan.nameOf(1), plan.nameOf(2), plan.nameOf(3)));
        assertTrue(plan.ofTheTable(0) && plan.ofTheTable(1) && !plan.ofTheTable(2) && !plan.ofTheTable(3));
        assertEquals(List.of(2, 3), List.of(plan.answer()[0], plan.answer()[1]));
        Plan.Filter second = (Plan.Filter) plan.steps.get(2);
        assertEquals(1, second.condition.reads.length);
        assertEquals(0, second.condition.reads[0], "the second condition reads the column the first numbered");
    }

    private static SqlSelect written(String query) {
        return assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(typed(query))));
    }

    @Test
    @DisplayName("a project's columns are written under their names, a table's own column under its own name too")
    void aProjectNamesEveryColumn() {
        SqlSelect made = written(PERSON + "->project(~[NAME: x|$x.NAME, older: x|$x.AGE + 1])");
        assertEquals(List.of("NAME", "older"), made.projections().stream().map(SqlSelect.Projection::alias).toList());
    }

    @Test
    @DisplayName("a select lists its columns as themselves, the whole row in the table's order too; the star is the "
            + "table's row that no step listed")
    void aSelectListsItsColumns() {
        SqlSelect listed = written(PERSON + "->select(~[NAME, AGE, FIRM])");
        assertEquals(3, listed.projections().size());
        assertTrue(listed.projections().stream().allMatch(p -> p.alias() == null && p.expr() instanceof SqlExpr.Column));
        SqlSelect extended = written(PERSON + "->extend(~older: x|$x.AGE + 1)");
        assertEquals(2, extended.projections().size());
        assertInstanceOf(SqlExpr.Star.class, extended.projections().get(0).expr());
        assertEquals("older", extended.projections().get(1).alias());
        assertTrue(written(PERSON + "->filter(x|$x.AGE > 30)").projections().isEmpty());
    }

    @Test
    @DisplayName("a value reads the query's own lets, which are not its row's")
    void aLetIsTheQuerys() {
        List<TypedSpec> body = Compiler.query(Compiler.compileModel(MODEL),
                "{|let floor = 30; " + PERSON + "->filter(x|$x.AGE > $floor)->project(~[name: x|$x.NAME]);}").body();
        assertEquals(2, body.size());
        Lowerer lowerer = lowerer();
        SqlQuery written = assertDoesNotThrow(() -> lowerer.lower(body));
        assertNotNull(Plan.of(lowerer, body.get(1)), "planned, once the let is the query's");
        assertNotNull(written);
    }

    @ParameterizedTest
    @DisplayName("a query with a step the plan does not have yet is left to the fold rules")
    @ValueSource(strings = {
        // a step over a list of columns
        PERSON + "->project(~[name: x|$x.NAME])->filter(x|$x.name == 'Ann')",
        PERSON + "->extend(~older: x|$x.AGE + 1)->extend(~oldest: x|$x.older + 1)",
        PERSON + "->select(~[NAME, AGE])->select(~[NAME])",
        // steps of other kinds
        PERSON + "->sort(~AGE->ascending())",
        PERSON + "->limit(2)",
        PERSON + "->distinct()",
        PERSON + "->groupBy(~FIRM, ~n: x|$x.AGE: y|$y->sum())",
        PERSON + "->join(#>{test::DB.T_FIRM}#, JoinKind.INNER, {p, f|$p.FIRM == $f.F_NAME})",
        // a table query inside a value
        PERSON + "->filter(x|#>{test::DB.T_FIRM}#->filter(f|$f.F_NAME == $x.FIRM)->isNotEmpty())",
    })
    void leftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("a statement the plan and the fold rules write differently is refused, and so are different names after")
    void theComparisonRefusesADifference() {
        SqlQuery older = lowerer().lower(List.of(typed(PERSON + "->filter(x|$x.AGE > 30)")));
        SqlQuery younger = lowerer().lower(List.of(typed(PERSON + "->filter(x|$x.AGE < 30)")));
        assertDoesNotThrow(() -> BothRoads.same(older, older, true));
        IllegalStateException differs =
                assertThrows(IllegalStateException.class, () -> BothRoads.same(older, younger, true));
        assertTrue(differs.getMessage().contains("from the plan") && differs.getMessage().contains("by the folds"),
                differs.getMessage());
        assertThrows(IllegalStateException.class, () -> BothRoads.same(older, older, false));
    }
}
