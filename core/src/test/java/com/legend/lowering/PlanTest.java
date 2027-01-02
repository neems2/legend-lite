// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.Compiler;
import com.legend.compiler.spec.typed.TypedDeployedRead;
import com.legend.compiler.spec.typed.TypedHeldTable;
import com.legend.compiler.spec.typed.TypedPropertyAccess;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.compiler.spec.typed.TypedVariable;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlQuery;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.sql.SqlUnion;
import com.legend.sql.TypeFact;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
              Table T_CITY (C_NAME VARCHAR(50) NOT NULL, COUNTRY VARCHAR(50))
              View V_NAMED (NAME: T_PERSON.NAME PRIMARY KEY, AGE: T_PERSON.AGE)
              View V_OLDEST (~groupBy(T_PERSON.FIRM) FIRM: T_PERSON.FIRM PRIMARY KEY, AGE: max(T_PERSON.AGE))
            )
            ###Connection
            RelationalDatabaseConnection test::C { store: test::DB; type: DuckDB; specification: DuckDB { }; auth: Test; }
            ###Runtime
            Runtime test::RT { mappings: [ ]; connections: [ test::DB: [ c: test::C ] ]; }
            """;

    private static final String PERSON = "#>{test::DB.T_PERSON}#";
    private static final String FIRM = "#>{test::DB.T_FIRM}#";
    /** The firms that the person read as {@code x} works at. */
    private static final String THEIR_FIRMS = FIRM + "->filter(f|$f.F_NAME == $x.FIRM)";
    private static final String CITY = "#>{test::DB.T_CITY}#";
    /** The cities that the firm read as {@code t} is in. */
    private static final String THEIR_CITIES = CITY + "->filter(d|$d.C_NAME == $t.CITY)";
    /** A person's firm beside them, its columns under {@code f_}. */
    private static final String EMPLOYED = "->join(" + FIRM + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')";
    /** A person with their firm beside them, the firm's columns under their own names. */
    private static final String BESIDE = "->join(" + FIRM + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME})";
    /** A firm with its city beside it, the city's columns under {@code c_}. */
    private static final String PLACED = FIRM + "->join(" + CITY + ", JoinKind.LEFT, {f, c|$f.CITY == $c.C_NAME}, 'c_')";

    /** Firms and cities as names and places, and the two put together. */
    private static final String FIRMS = FIRM + "->project(~[name: f|$f.F_NAME, place: f|$f.CITY])";
    private static final String CITIES = CITY + "->project(~[name: c|$c.C_NAME, place: c|$c.COUNTRY])";
    private static final String PLACES = FIRMS + "->concatenate(" + CITIES + ")";

    private static TypedSpec typed(String query) {
        return Compiler.query(Compiler.compileModel(MODEL), query).expression();
    }

    private static Lowerer lowerer() {
        return new Lowerer(PlatformRegistrations.catalogTable());
    }

    private static @com.legend.base.Nullable Plan planOf(String query) {
        return Plan.of(lowerer(), typed(query));
    }

    /** A query that binds lets, as the lowering is handed it: each let's value in place of its name. */
    private static List<TypedSpec> lets(String query) {
        com.legend.TypedQuery typed = Compiler.query(Compiler.compileModel(MODEL), query);
        return List.copyOf(new com.legend.compiler.spec.UserCallInliner(typed.specs())
                .inlineBody(new ArrayList<>(typed.body())));
    }

    private static @com.legend.base.Nullable Plan planOfLets(String query) {
        Lowerer lowerer = lowerer();
        Lowerer.Begun begun = lowerer.begin(lets(query));
        assertFalse(begun.shared().isEmpty(), query);
        return Plan.of(lowerer, begun.root(), begun.shared());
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
        assertTrue(plan.ofATable(0) && plan.ofATable(1) && !plan.ofATable(2) && !plan.ofATable(3));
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

    // ------------------------------------------------------------------ joins

    @ParameterizedTest
    @DisplayName("tables joined one after another or inside one another, with conditions on either side, are a plan")
    @ValueSource(strings = {
        PERSON + EMPLOYED,
        PERSON + EMPLOYED + "->filter(x|$x.f_CITY == 'Oslo')->project(~[name: x|$x.NAME, city: x|$x.f_CITY])",
        PERSON + "->filter(x|$x.AGE > 30)" + EMPLOYED + "->select(~[NAME, f_CITY])",
        PERSON + "->join(" + FIRM + "->filter(f|$f.CITY == 'Oslo'), JoinKind.INNER, {p, f|$p.FIRM == $f.F_NAME}, 'f_')"
                + "->extend(~older: x|$x.AGE + 1)",
        // two in a row: the second reads a column the first joined
        PERSON + EMPLOYED + "->join(" + CITY + ", JoinKind.LEFT, {x, c|$x.f_CITY == $c.C_NAME}, 'c_')"
                + "->project(~[name: x|$x.NAME, country: x|$x.c_COUNTRY])",
        // one inside another
        PERSON + "->join(" + PLACED + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')"
                + "->filter(x|$x.f_c_COUNTRY->isNotEmpty())",
        // an empty prefix is an underscore by the time the join is typed
        PERSON + "->join(" + FIRM + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, '')->select(~[NAME, _CITY])",
        PERSON + "->join(" + PLACED + "->filter(f|$f.c_COUNTRY == 'NO'), JoinKind.INNER, "
                + "{p, f|$p.FIRM == $f.F_NAME && $f.c_COUNTRY->isNotEmpty()}, 'f_')->select(~[f_c_COUNTRY, NAME])",
    })
    void joined(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertTrue(plan.steps.stream().anyMatch(Plan.Join.class::isInstance), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("a join is one step: its side has steps of its own, and a column of the side has its number once, "
            + "whichever name it is read by")
    void aJoinIsAStep() {
        Plan plan = planOf(PERSON + "->join(" + FIRM + "->filter(f|$f.CITY == 'Oslo'), JoinKind.LEFT, "
                + "{p, f|$p.FIRM == $f.F_NAME}, 'f_')->filter(x|$x.f_CITY != 'Rome')->project(~[city: x|$x.f_CITY])");
        assertNotNull(plan);
        assertEquals(List.of(Plan.Read.class, Plan.Join.class, Plan.Filter.class, Plan.Compute.class),
                plan.steps.stream().map(Object::getClass).toList());
        assertEquals(2, plan.reads());
        Plan.Join join = (Plan.Join) plan.steps.get(1);
        assertEquals(List.of(Plan.Read.class, Plan.Filter.class), join.side.stream().map(Object::getClass).toList());
        assertNull(join.whole, "one table's rows are not listed");
        // the side's own condition, the query's condition and its column all read the one CITY
        int city = ((Plan.Filter) join.side.get(1)).condition.reads[0];
        assertEquals("CITY", plan.nameOf(city));
        assertEquals(1, plan.readOf(city));
        assertEquals(city, ((Plan.Filter) plan.steps.get(2)).condition.reads[0]);
        assertEquals(city, ((Plan.Compute) plan.steps.get(3)).values.get(0).reads[0]);
        // the join's condition reads a column of each side
        assertEquals(List.of(0, 1), List.of(plan.readOf(join.condition.reads[0]), plan.readOf(join.condition.reads[1])));
    }

    private static SqlSource.Join joinOf(String query) {
        return assertInstanceOf(SqlSource.Join.class, written(query).from());
    }

    @Test
    @DisplayName("a joined table is joined as itself; rows with conditions on them, on either side, are a table of "
            + "their own first")
    void rowsWithConditionsAreATableOfTheirOwn() {
        SqlSource.Join plain = joinOf(PERSON + EMPLOYED);
        assertInstanceOf(SqlSource.Table.class, plain.left());
        assertInstanceOf(SqlSource.Table.class, plain.right());
        SqlSource.Join held = joinOf(PERSON + "->filter(x|$x.AGE > 30)->join(" + FIRM
                + "->filter(f|$f.CITY == 'Oslo'), JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')");
        SqlSelect left = assertInstanceOf(SqlSelect.class, assertInstanceOf(SqlSource.Subselect.class, held.left()).inner());
        SqlSelect right = assertInstanceOf(SqlSelect.class, assertInstanceOf(SqlSource.Subselect.class, held.right()).inner());
        assertNotNull(left.where());
        assertNotNull(right.where());
        assertTrue(left.projections().isEmpty() && right.projections().isEmpty(), "each is its table's whole row");
        // a condition over the join is the statement's own
        assertNotNull(written(PERSON + EMPLOYED + "->filter(x|$x.f_CITY == 'Oslo')").where());
    }

    @Test
    @DisplayName("a joined row is its first table's star and each joined column under its prefixed name; a side of two "
            + "tables lists its row so, and is read by those names")
    void aJoinedRowIsListed() {
        SqlSelect one = written(PERSON + EMPLOYED);
        assertEquals(3, one.projections().size());
        assertInstanceOf(SqlExpr.Star.class, one.projections().get(0).expr());
        assertEquals(List.of("f_F_NAME", "f_CITY"),
                one.projections().stream().skip(1).map(SqlSelect.Projection::alias).toList());
        Plan plan = planOf(PERSON + "->join(" + PLACED + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')");
        assertNotNull(plan);
        Plan.Whole whole = ((Plan.Join) plan.steps.get(1)).whole;
        assertNotNull(whole);
        assertEquals(List.of("F_NAME", "CITY", "c_C_NAME", "c_COUNTRY"), List.of(whole.names));
        assertEquals(2, whole.first);
        SqlSource.Join outer = joinOf(PERSON + "->join(" + PLACED + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')");
        SqlSelect side = assertInstanceOf(SqlSelect.class, assertInstanceOf(SqlSource.Subselect.class, outer.right()).inner());
        // the statement's tidy passes then write the side's star as its columns
        assertEquals(List.of("F_NAME", "CITY", "c_C_NAME", "c_COUNTRY"),
                side.projections().stream().map(SqlSelect.Projection::outputName).toList());
        SqlSelect all = written(PERSON + "->join(" + PLACED + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')");
        assertEquals(Arrays.asList(null, "f_F_NAME", "f_CITY", "f_c_C_NAME", "f_c_COUNTRY"),
                all.projections().stream().map(SqlSelect.Projection::alias).toList());
        SqlExpr.Column country = assertInstanceOf(SqlExpr.Column.class, all.projections().get(4).expr());
        assertEquals("c_COUNTRY", country.name(), "read of the side by the name the side lists it under");
        assertEquals(outer.right().alias(), country.table());
    }

    private static boolean mayBeAbsent(SqlExpr column) {
        return assertInstanceOf(TypeFact.Typed.class, assertInstanceOf(SqlExpr.Column.class, column).type()).nullable();
    }

    @Test
    @DisplayName("a column of the joined side may be absent after a join that keeps unmatched rows, and is its own in "
            + "the join's condition and after a join that keeps none")
    void aKeptRowsJoinedColumnsMayBeAbsent() {
        String project = "->project(~[firm: x|$x.f_F_NAME])";
        SqlSelect kept = written(PERSON + EMPLOYED + project);
        assertTrue(mayBeAbsent(kept.projections().get(0).expr()));
        SqlExpr.Call on = assertInstanceOf(SqlExpr.Call.class, ((SqlSource.Join) kept.from()).on());
        assertTrue(on.args().stream().filter(SqlExpr.Column.class::isInstance)
                .map(SqlExpr.Column.class::cast).filter(c -> c.name().equals("F_NAME"))
                .noneMatch(PlanTest::mayBeAbsent), "F_NAME is declared NOT NULL, and the condition reads it so");
        SqlSelect matched = written(PERSON
                + "->join(" + FIRM + ", JoinKind.INNER, {p, f|$p.FIRM == $f.F_NAME}, 'f_')" + project);
        assertTrue(!mayBeAbsent(matched.projections().get(0).expr()));
    }

    @ParameterizedTest
    @DisplayName("a join the plan does not have yet is left to the fold rules")
    @ValueSource(strings = {
        // a join under a prefix over tables joined under none, which lists each of their columns
        PERSON + BESIDE + "->join(" + CITY + ", JoinKind.LEFT, {f, c|$f.CITY == $c.C_NAME}, 'c_')",
        // a join that keeps the right side's unmatched rows
        PERSON + "->join(" + FIRM + ", JoinKind.RIGHT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')",
        PERSON + "->join(" + FIRM + ", JoinKind.FULL, {p, f|$p.FIRM == $f.F_NAME}, 'f_')",
        // a join over a list that only names its table's columns, which carries the list on: a column worked out
        // before the list and dropped by it is none of the list's
        PERSON + "->select(~[NAME, FIRM])" + EMPLOYED,
        PERSON + "->extend(~older: x|$x.AGE + 1)->select(~[NAME, FIRM])" + EMPLOYED,
        PERSON + "->extend(~drawn: x|generateGuid())->select(~[NAME, FIRM])" + EMPLOYED + "->distinct()",
        // a join over a list alone that works a value out: the list carries on where each value is written as a
        // column, and is a table of its own where one is not, which only the writing of the values tells
        PERSON + "->extend(~older: x|$x.AGE + 1)" + EMPLOYED,
        PERSON + "->project(~[name: x|$x.NAME->toUpper(), FIRM: x|$x.FIRM])" + EMPLOYED,
        PERSON + "->extend(~firm: x|$x.FIRM->toOne())"
                + "->join(" + FIRM + ", JoinKind.LEFT, {p, f|$p.firm == $f.F_NAME}, 'f_')",
        PERSON + "->extend(~firm: x|$x.FIRM->cast(@String))"
                + "->join(" + FIRM + ", JoinKind.LEFT, {p, f|$p.firm == $f.F_NAME}, 'f_')",
        PERSON + "->project(~[name: x|$x.NAME, firm: x|$x.FIRM->toOne()])"
                + "->join(" + FIRM + ", JoinKind.LEFT, {p, f|$p.firm == $f.F_NAME}, 'f_')",
        // a join under a prefix over tables joined under none, inside a side
        PERSON + "->join(" + FIRM + "->join(" + CITY + ", JoinKind.LEFT, {f, c|$f.CITY == $c.C_NAME})"
                + "->join(" + PERSON + ", JoinKind.LEFT, {f, q|$f.F_NAME == $q.FIRM}, 'q_')"
                + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')",
    })
    void joinsLeftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    /** A firm with its city beside it, the city's columns under their own names. */
    private static final String LOCATED = FIRM + "->join(" + CITY + ", JoinKind.LEFT, {f, c|$f.CITY == $c.C_NAME})";

    @ParameterizedTest
    @DisplayName("a side that joins tables under no prefix is a plan of its own, written as its select stands: the "
            + "star of its tables, under a prefix or none")
    @ValueSource(strings = {
        PERSON + "->join(" + LOCATED + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')",
        PERSON + "->join(" + LOCATED + ", JoinKind.INNER, {p, f|$p.FIRM == $f.F_NAME}, 'f_')",
        PERSON + "->join(" + LOCATED + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME})",
        PERSON + "->join(" + LOCATED + "->filter(f|$f.COUNTRY->isNotEmpty()), JoinKind.LEFT, "
                + "{p, f|$p.FIRM == $f.F_NAME}, 'f_')",
        PERSON + "->join(" + FIRM + "->filter(f|$f.CITY == 'Oslo')->join(" + CITY
                + ", JoinKind.INNER, {f, c|$f.CITY == $c.C_NAME}), JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')",
        PERSON + "->join(" + LOCATED + ", JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')"
                + "->filter(x|$x.f_COUNTRY->isNotEmpty())->select(~[NAME, f_C_NAME])",
    })
    void aSideJoinedUnderNoPrefixIsAPlanOfItsOwn(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        Plan.Join join = assertInstanceOf(Plan.Join.class, plan.steps.get(1), query);
        assertEquals(1, join.side.size(), query);
        assertInstanceOf(Plan.Rows.class, join.side.get(0), query);
        SqlSource.Join from = assertInstanceOf(SqlSource.Join.class, written(query).from(), query);
        SqlSource.Subselect side = assertInstanceOf(SqlSource.Subselect.class, from.right(), query);
        SqlSelect its = assertInstanceOf(SqlSelect.class, side.inner(), query);
        assertTrue(its.projections().isEmpty(), query);
        assertInstanceOf(SqlSource.Join.class, its.from(), query);
    }

    @ParameterizedTest
    @DisplayName("a join under no prefix gives both sides' columns under their own names: the whole row is a star of "
            + "no one table, and a step after it reads either side's columns")
    @ValueSource(strings = {
        PERSON + BESIDE,
        PERSON + "->join(" + FIRM + ", JoinKind.INNER, {p, f|$p.FIRM == $f.F_NAME})",
        PERSON + BESIDE + "->filter(x|$x.CITY == 'Oslo')",
        PERSON + BESIDE + "->extend(~where: x|$x.NAME + ' of ' + $x.CITY)",
        PERSON + BESIDE + "->extend(~older: x|$x.AGE + 1)->extend(~where: x|$x.CITY->toUpper())",
        PERSON + BESIDE + "->select(~[NAME, CITY])",
        PERSON + BESIDE + "->project(~[n: x|$x.NAME, c: x|$x.CITY->toUpper()])",
        PERSON + BESIDE + "->groupBy(~CITY, ~people: x|$x.NAME: y|$y->count())",
        PERSON + BESIDE + "->sort(~CITY->ascending())->limit(5)",
        PERSON + BESIDE + "->distinct()",
        PERSON + BESIDE + "->join(" + CITY + ", JoinKind.LEFT, {f, c|$f.CITY == $c.C_NAME})",
        PERSON + "->filter(x|$x.AGE > 30)" + BESIDE,
    })
    void aJoinUnderNoPrefixGivesBothSidesColumns(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        SqlSelect written = written(query);
        assertInstanceOf(SqlSource.Join.class, written.from(), query);
        for (SqlSelect.Projection column : written.projections()) {
            assertFalse(column.expr() instanceof SqlExpr.Star star && star.table() != null, query);
        }
    }

    @ParameterizedTest
    @DisplayName("rows listed, or joined under a prefix, are a table of their own under a join under no prefix")
    @ValueSource(strings = {
        PERSON + "->extend(~older: x|$x.AGE + 1)" + BESIDE,
        PERSON + "->select(~[NAME, FIRM])" + BESIDE,
        PERSON + "->join(" + CITY + ", JoinKind.LEFT, {p, c|$p.NAME == $c.C_NAME}, 'c_')" + BESIDE,
    })
    void rowsListedAreATableOfTheirOwnUnderAJoinUnderNoPrefix(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(List.of(Plan.Rows.class, Plan.Join.class), steps(plan), query);
        SqlSelect written = written(query);
        assertTrue(written.projections().isEmpty(), query);
        SqlSource.Join from = assertInstanceOf(SqlSource.Join.class, written.from(), query);
        assertInstanceOf(SqlSource.Subselect.class, from.left(), query);
    }

    @ParameterizedTest
    @DisplayName("a join's side that other steps made is a table of its own beside the rows it is joined to")
    @ValueSource(strings = {
        PERSON + "->join(" + FIRM + "->select(~[F_NAME]), JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')",
        PERSON + "->join(" + FIRM + "->distinct(), JoinKind.LEFT, {p, f|$p.FIRM == $f.F_NAME}, 'f_')",
        PERSON + "->join(" + FIRM + "->groupBy(~CITY, ~firms: f|$f: y|$y->count()), JoinKind.INNER, "
                + "{p, f|$p.FIRM == $f.CITY}, 'f_')",
        PERSON + "->join(" + FIRM + "->project(~[name: f|$f.F_NAME->toUpper()]), JoinKind.LEFT, "
                + "{p, f|$p.FIRM == $f.name}, 'f_')->filter(x|$x.f_name == 'ACME')",
        PERSON + "->join(" + FIRM + "->sort(~F_NAME->ascending())->limit(3), JoinKind.LEFT, "
                + "{p, f|$p.FIRM == $f.F_NAME}, 'f_')->project(~[n: x|$x.NAME, f: x|$x.f_F_NAME])",
    })
    void aSideOtherStepsMadeIsATableOfItsOwn(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        Plan.Join join = plan.steps.stream().filter(Plan.Join.class::isInstance).map(Plan.Join.class::cast)
                .findFirst().orElseThrow();
        assertEquals(1, join.side.size(), query);
        assertInstanceOf(Plan.Rows.class, join.side.get(0), query);
        SqlSource.Join from = assertInstanceOf(SqlSource.Join.class, written(query).from(), query);
        assertInstanceOf(SqlSource.Subselect.class, from.right(), query);
    }

    @ParameterizedTest
    @DisplayName("a side joined under no prefix, where a condition leaves no row it did not match, gives its "
            + "columns as its own; one a list or an order read before the condition stays as it was read")
    @ValueSource(strings = {
        PERSON + BESIDE + "->filter(x|$x.CITY->length() > 3)->distinct()" + "|false",
        PERSON + BESIDE + "->filter(x|$x.CITY == 'a')->select(~[NAME, F_NAME])" + "|false",
        PERSON + BESIDE + "->filter(x|$x.AGE > 3)->select(~[NAME, F_NAME])" + "|true",
        PERSON + BESIDE + "->filter(x|$x.CITY->isEmpty())->select(~[NAME, F_NAME])" + "|true",
        PERSON + BESIDE + "->select(~[NAME, F_NAME])->filter(x|$x.F_NAME->length() > 3)" + "|true",
    })
    void aSideNoConditionLeavesUnmatchedGivesItsColumnsAsItsOwn(String given) {
        String query = given.substring(0, given.lastIndexOf('|'));
        assertNotNull(planOf(query), query);
        SqlSelect written = written(query);
        SqlSelect.Projection firm = written.projections().stream().filter(p -> "F_NAME".equals(p.outputName()))
                .findFirst().orElseThrow();
        assertEquals(Boolean.parseBoolean(given.substring(given.lastIndexOf('|') + 1)), mayBeAbsent(firm.expr()),
                query);
    }

    @Test
    @DisplayName("a sort key read before a condition stays as it was read")
    void aSortKeyReadBeforeAConditionStaysAsItWasRead() {
        String query = PERSON + BESIDE + "->sort(~F_NAME->ascending())->filter(x|$x.CITY->length() > 3)";
        assertNotNull(planOf(query), query);
        assertTrue(mayBeAbsent(written(query).orderBy().get(0).expr()), query);
    }

    @ParameterizedTest
    @DisplayName("a join over listed rows whose select says more of them than the list, a condition or groups, is "
            + "over those rows as a table of their own")
    @ValueSource(strings = {
        PERSON + "->filter(x|$x.AGE > 30)->select(~[NAME, FIRM])" + EMPLOYED,
        PERSON + "->filter(x|$x.AGE > 30)->extend(~older: x|$x.AGE + 1)" + EMPLOYED,
        PERSON + "->filter(x|$x.AGE > 30)->extend(~firm: x|$x.FIRM->toOne())"
                + "->join(" + FIRM + ", JoinKind.LEFT, {p, f|$p.firm == $f.F_NAME}, 'f_')",
        PERSON + "->concatenate(" + PERSON + ")->distinct()" + EMPLOYED,
        // groups, and groups in an order
        PERSON + "->groupBy(~FIRM, ~people: x|$x: y|$y->count())" + EMPLOYED,
        PERSON + "->groupBy(~FIRM, ~people: x|$x: y|$y->count())->sort(~people->descending())" + EMPLOYED,
        PERSON + "->groupBy(~FIRM, ~people: x|$x: y|$y->count())" + EMPLOYED + "->filter(x|$x.people > 1)",
    })
    void aJoinOverAListIsOverATableOfItsOwn(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(List.of(Plan.Rows.class, Plan.Join.class), steps(plan).subList(0, 2), query);
        SqlSource.Join from = assertInstanceOf(SqlSource.Join.class, written(query).from(), query);
        assertInstanceOf(SqlSource.Subselect.class, from.left(), query);
    }

    @ParameterizedTest
    @DisplayName("a select's last parts are steps: each different row once, the rows in an order, the rows cut")
    @ValueSource(strings = {
        PERSON + "->sort(~AGE->ascending())",
        PERSON + "->filter(x|$x.AGE > 30)->sort([~FIRM->ascending(), ~AGE->descending()])->limit(2)",
        PERSON + "->project(~[name: x|$x.NAME, age: x|$x.AGE])->sort(~age->descending())",
        PERSON + "->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])->sort(~name->ascending())->drop(1)->limit(2)",
        PERSON + "->select(~[NAME, AGE])->slice(1, 3)",
        PERSON + "->limit(2)",
        PERSON + "->drop(2)",
        PERSON + "->slice(0, 2)",
        PERSON + "->distinct()",
        PERSON + "->distinct(~[FIRM])",
        PERSON + "->distinct(~[FIRM, NAME])->sort(~NAME->ascending())",
        PERSON + "->project(~[firm: x|$x.FIRM])->distinct()->sort(~firm->ascending())->limit(3)",
        PERSON + "->project(~[FIRM: x|$x.FIRM, older: x|$x.AGE + 1])->distinct()",
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~AGE->ascending())",
        PERSON + "->extend(~older: x|$x.AGE + 1)->distinct()",
        // a distinct that names columns of a list, made ones among them
        PERSON + "->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])->distinct(~[older])",
        PERSON + "->project(~[name: x|$x.NAME, firm: x|$x.FIRM, older: x|$x.AGE + 1])->distinct(~[older, firm])"
                + "->sort(~firm->ascending())",
        PERSON + "->extend(~older: x|$x.AGE + 1)->distinct(~[older, NAME])->sort(~NAME->ascending())",
        // over joined rows: a key of the other side, which may be absent, and one a condition says is there
        PERSON + EMPLOYED + "->sort(~f_CITY->ascending())->limit(5)",
        PERSON + EMPLOYED + "->filter(x|$x.f_CITY == 'Oslo')->sort([~f_CITY->descending(), ~NAME->ascending()])",
        PERSON + EMPLOYED + "->project(~[name: x|$x.NAME, city: x|$x.f_CITY])->distinct()->sort(~city->ascending())",
    })
    void ordered(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("the last parts are steps in a select's own order, after the list of columns")
    void theLastPartsAreSteps() {
        Plan plan = planOf(PERSON + "->project(~[firm: x|$x.FIRM])->distinct()->sort(~firm->ascending())->drop(1)->limit(3)");
        assertNotNull(plan);
        assertEquals(List.of(Plan.Read.class, Plan.Compute.class, Plan.Distinct.class, Plan.Order.class, Plan.Cut.class),
                plan.steps.stream().map(Object::getClass).toList());
        Plan.Cut cut = (Plan.Cut) plan.steps.get(4);
        assertEquals(List.of(1L, 3L), List.of(cut.skip, cut.keep));
        Plan.Order order = (Plan.Order) plan.steps.get(3);
        assertEquals("firm", plan.nameOf(order.reads[0]), "the key is the column the project made");
    }

    @Test
    @DisplayName("a sort's key is its table's column under whatever name the row has it, an absent value last going "
            + "up and first going down")
    void aKeyIsItsTablesColumn() {
        SqlSelect sorted = written(PERSON + "->project(~[name: x|$x.NAME, age: x|$x.AGE])"
                + "->sort([~age->descending(), ~name->ascending()])");
        assertEquals(2, sorted.orderBy().size());
        SqlSelect.SortKey first = sorted.orderBy().get(0);
        assertEquals("AGE", assertInstanceOf(SqlExpr.Column.class, first.expr()).name());
        assertEquals("age", first.outputName());
        assertTrue(!first.ascending() && first.nullOrder() == SqlSelect.SortKey.NullOrder.NULLS_FIRST);
        SqlSelect.SortKey second = sorted.orderBy().get(1);
        assertEquals("NAME", assertInstanceOf(SqlExpr.Column.class, second.expr()).name());
        assertTrue(second.ascending() && second.nullOrder() == SqlSelect.SortKey.NullOrder.NULLS_LAST);
    }

    @Test
    @DisplayName("rows are cut by what the query wrote: a drop passes rows over, a limit keeps so many, a slice does "
            + "both and passes none over from the first row")
    void rowsAreCut() {
        SqlSelect both = written(PERSON + "->drop(4)->limit(2)");
        assertEquals(List.of(4L, 2L), List.of(both.offset(), both.limit()));
        SqlSelect slice = written(PERSON + "->slice(4, 6)");
        assertEquals(List.of(4L, 2L), List.of(slice.offset(), slice.limit()));
        SqlSelect fromTheFirst = written(PERSON + "->slice(0, 6)");
        assertNull(fromTheFirst.offset());
        assertEquals(6L, fromTheFirst.limit());
        SqlSelect dropped = written(PERSON + "->drop(0)");
        assertEquals(0L, dropped.offset());
        assertNull(dropped.limit());
    }

    @Test
    @DisplayName("a distinct lists the columns it names, a table's own column as itself whatever step read it")
    void aDistinctListsItsColumns() {
        SqlSelect whole = written(PERSON + "->distinct()");
        assertTrue(whole.distinct());
        assertEquals(3, whole.projections().size());
        assertTrue(whole.projections().stream().allMatch(p -> p.alias() == null && p.expr() instanceof SqlExpr.Column));
        SqlSelect made = written(PERSON + "->project(~[FIRM: x|$x.FIRM, firm: x|$x.FIRM])->distinct()");
        assertTrue(made.distinct());
        assertEquals(Arrays.asList(null, "firm"),
                made.projections().stream().map(SqlSelect.Projection::alias).toList());
    }

    private static final String OLDER = "|let a = " + PERSON + "->filter(x|$x.AGE > 30); ";
    private static final String CROSSED = ", JoinKind.INNER, {l, r|$l.NAME == $r.NAME}, 'r_')";

    @ParameterizedTest
    @DisplayName("a relation the statement reads more than once is read by the name its head gives it")
    @ValueSource(strings = {
        OLDER + "$a->concatenate($a);",
        OLDER + "$a->limit(5)->concatenate($a);",
        OLDER + "$a->join($a" + CROSSED + ";",
        OLDER + "$a->select(~[NAME])->join($a" + CROSSED + "->filter(x|$x.r_AGE > 40);",
        OLDER + "$a->extend(~n: x|$a->size());",
        OLDER + "$a->filter(x|$a->size() > 2);",
        OLDER + "let b = $a->limit(4); $b->concatenate($a)->concatenate($b);",
        "|let a = " + PERSON + "->groupBy(~FIRM, ~n: x|$x.AGE: y|$y->sum()); $a->concatenate($a);",
        "|let a = " + PERSON + "->select(~[NAME, AGE]); $a->distinct()->concatenate($a->limit(2));",
        "|let a = " + PERSON + BESIDE + "; $a->concatenate($a);",
        "|let a = " + PERSON + "->limit(3); $a->concatenate($a);",
        "|let a = " + PERSON + "->limit(3)->extend(~older: x|$x.AGE + 1); $a->concatenate($a);",
        "|let a = " + PERSON + "->distinct()->extend(~older: x|$x.AGE + 1); $a->concatenate($a);",
        // each different row of several queries' rows
        "|let a = " + PERSON + "->concatenate(" + PERSON + ")->distinct(); $a->concatenate($a);",
    })
    void aRelationReadMoreThanOnceIsReadByItsName(String query) {
        assertNotNull(planOfLets(query), query);
        com.legend.sql.SqlWith made = assertInstanceOf(com.legend.sql.SqlWith.class, lowerer().lower(lets(query)));
        assertFalse(made.ctes().isEmpty(), query);
    }

    @Test
    @DisplayName("two relations written alike, each read more than once, are two names")
    void twoRelationsWrittenAlikeAreTwoNames() {
        String again = ", JoinKind.INNER, {l, r|$l.NAME == $r.NAME}, ";
        String query = OLDER + "let b = " + PERSON + "->filter(x|$x.AGE > 30); $a->join($b" + CROSSED + "->join($a" + again
                + "'s_')->join($b" + again + "'t_');";
        assertNotNull(planOfLets(query), query);
        com.legend.sql.SqlWith made = assertInstanceOf(com.legend.sql.SqlWith.class, lowerer().lower(lets(query)));
        assertEquals(2, made.ctes().size(), query);
    }

    @ParameterizedTest
    @DisplayName("a relation read more than once that is written where each read stands has its steps in each plan")
    @ValueSource(strings = {
        // rows in an order, which a name would not keep
        "|let a = " + PERSON + "->sort(~AGE->ascending()); $a->concatenate($a);",
        "|let a = " + PERSON + "->sort(~AGE->ascending())->limit(2); $a->concatenate($a);",
        "|let a = " + PERSON + "->filter(x|$x.AGE > 30)->sort(~NAME->ascending()); $a->join($a" + CROSSED + ";",
        "|let a = " + PERSON + "->sort(~AGE->ascending()); $a->filter(x|$a->size() > 2);",
        // rows whose order is said again over them, beside a column worked out of them
        "|let a = " + PERSON + "->sort(~AGE->ascending())->limit(2)->extend(~older: x|$x.AGE + 1); $a->concatenate($a);",
        "|let a = " + PERSON + "->sort(~AGE->ascending())->limit(2)->extend(~older: x|$x.AGE + 1); "
                + "$a->select(~[NAME])->join($a" + CROSSED + ";",
        "|let a = " + PERSON + "->sort(~AGE->ascending())->limit(2)->extend(~older: x|$x.AGE + 1)->limit(1)"
                + "->extend(~oldest: x|$x.older + 1); $a->concatenate($a);",
        // the rows of several queries as they come
        "|let a = " + PERSON + "->concatenate(" + PERSON + "); $a->limit(5)->concatenate($a);",
        "|let a = " + PERSON + "->concatenate(" + PERSON + ")->filter(x|$x.AGE > 30); $a->join($a" + CROSSED + ";",
        // a named relation read by one that is not
        OLDER + "let b = $a->sort(~AGE->ascending()); $b->concatenate($b)->concatenate($a);",
    })
    void aRelationReadMoreThanOnceWhereEachReadStands(String query) {
        assertNotNull(planOfLets(query), query);
        SqlQuery made = lowerer().lower(lets(query));
        assertEquals(query.startsWith(OLDER), made instanceof com.legend.sql.SqlWith, query);
    }

    @ParameterizedTest
    @DisplayName("a relation read more than once whose select the plan cannot tell is left to the fold rules")
    @ValueSource(strings = {
        "|let a = " + PERSON + "->concatenate(" + PERSON + ")->select(~[NAME]); $a->concatenate($a);",
        "|let a = " + PERSON + "->concatenate(" + PERSON + ")->extend(~q: x|$x.AGE + 1); $a->concatenate($a);",
        // a column worked out over rows whose order is said again, read by the next step
        "|let a = " + PERSON + "->sort(~AGE->ascending())->limit(3)->extend(~firms: x|" + THEIR_FIRMS + "->size())"
                + "->filter(x|$x.firms > 1); $a->concatenate($a);",
    })
    void aRelationReadMoreThanOnceLeftToTheFolds(String query) {
        assertNull(planOfLets(query), query);
        assertDoesNotThrow(() -> lowerer().lower(lets(query)), query);
    }

    private static final String PARTS = "->lateral(x | $x.NAME->split('a')->flatten(~part))";

    @ParameterizedTest
    @DisplayName("a list's values stand beside each row in the select of rows that are as their source gives them")
    @ValueSource(strings = {
        PERSON + PARTS,
        PERSON + "->lateral(x | [1, 2, 3]->flatten(~n))",
        PERSON + PARTS + "->filter(x|$x.part != 'l')",
        PERSON + PARTS + "->select(~[NAME, part])",
        PERSON + PARTS + "->groupBy(~part, ~n: x|$x.AGE: y|$y->sum())",
        PERSON + PARTS + "->lateral(x | $x.part->toOne()->split('e')->flatten(~bit))",
        PERSON + BESIDE + PARTS,
        PERSON + "->filter(x|$x.AGE > 30)" + BESIDE + PARTS,
        PERSON + PARTS + BESIDE,
        WRITTEN + "->lateral(x | $x.s->split('a')->flatten(~part))",
    })
    void aListsValuesStandBesideTheirRow(String query) {
        assertNotNull(planOf(query), query);
        SqlSource rows = written(query).from();
        boolean beside = false;
        while (rows instanceof SqlSource.Join join) {
            beside |= join.kind() == SqlSource.Join.Kind.CROSS_LATERAL;
            rows = join.left();
        }
        assertTrue(beside, query);
        assertFalse(rows instanceof SqlSource.Subselect made && made.inner() instanceof SqlSelect under
                && under.from() instanceof SqlSource.Table && under.where() == null, query);
    }

    @ParameterizedTest
    @DisplayName("a list's values stand beside rows that their select says more of as a table of their own")
    @ValueSource(strings = {
        PERSON + "->filter(x|$x.AGE > 30)" + PARTS,
        PERSON + "->sort(~AGE->ascending())" + PARTS,
        PERSON + "->limit(3)" + PARTS,
        PERSON + "->select(~[NAME])" + PARTS,
        PERSON + "->distinct()" + PARTS,
        PERSON + "->extend(~q: x|$x.NAME + 'a')->lateral(x | $x.q->toOne()->split('a')->flatten(~part))",
        PERSON + "->groupBy(~FIRM, ~n: x|$x.NAME: y|$y->joinStrings(','))"
                + "->lateral(x | $x.n->toOne()->split(',')->flatten(~part))",
        PERSON + NUMBERED + "->lateral(x | range($x.rn)->flatten(~i))",
        PERSON + EMPLOYED + PARTS,
        PERSON + BESIDE + "->filter(x|$x.AGE > 30)" + PARTS,
    })
    void aListsValuesStandBesideATableOfItsOwn(String query) {
        assertNotNull(planOf(query), query);
        assertTrue(written(query).from() instanceof SqlSource.Join join
                && join.kind() == SqlSource.Join.Kind.CROSS_LATERAL && join.left() instanceof SqlSource.Subselect, query);
    }

    @ParameterizedTest
    @DisplayName("a lateral the plan does not have yet is left to the fold rules")
    @ValueSource(strings = {
        // rows that are no list's values
        PERSON + "->lateral(x | " + FIRM + "->filter(f|$f.F_NAME == $x.FIRM))",
        // a join under a prefix over a list's values
        PERSON + PARTS + EMPLOYED,
    })
    void aLateralLeftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    /** A person's name and firm as one list: a column of it has a row for each. */
    private static final String BOTH_NAMES = "x|$x.NAME->concatenate($x.FIRM)";
    /** The firm of the name the rows have as {@code n}, beside them under {@code f_}. */
    private static final String EMPLOYED_BY_NAME = "->join(" + FIRM + ", JoinKind.INNER, {l, f|$l.n == $f.F_NAME}, 'f_')";

    @ParameterizedTest
    @DisplayName("a list among a list of columns puts each row beside each of its values, in the rows' own select: "
            + "a row whose list has none stays")
    @ValueSource(strings = {
        PERSON + "->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])",
        PERSON + "->project(~[v: " + BOTH_NAMES + ", n: x|$x.AGE + 1])",
        PERSON + "->project(~[v: " + BOTH_NAMES + "])",
        PERSON + "->filter(x|$x.AGE > 3)->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])->limit(2)",
        // what follows reads the value as a column of the select
        PERSON + "->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])->sort(~v->ascending())",
        PERSON + "->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])->filter(r|$r.v == 'z')",
        PERSON + "->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])->distinct()",
        PERSON + "->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])->groupBy(~v, ~c: r|$r.n: y|$y->count())",
    })
    void aListAmongAListOfColumns(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        Plan.Compute listed = (Plan.Compute) plan.steps.stream().filter(Plan.Compute.class::isInstance).findFirst()
                .orElseThrow();
        assertEquals("v", plan.nameOf(listed.makes[listed.list]), query);
        assertNotNull(listed.each, query);
        SqlSelect written = assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(typed(query))), query);
        SqlSource.Join beside = assertInstanceOf(SqlSource.Join.class, written.from(), query);
        assertEquals(SqlSource.Join.Kind.LEFT_LATERAL, beside.kind(), query);
        assertInstanceOf(SqlSource.Table.class, beside.left(), query);
    }

    @Test
    @DisplayName("a list among the columns of each different row is beside those rows as a table of their own")
    void aListOverEachDifferentRow() {
        String query = PERSON + "->distinct()->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])";
        Plan plan = planOf(query);
        assertNotNull(plan);
        assertEquals(2, selects(plan));
        SqlSelect written = assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(typed(query))));
        SqlSource.Join beside = assertInstanceOf(SqlSource.Join.class, written.from());
        assertEquals(SqlSource.Join.Kind.LEFT_LATERAL, beside.kind());
        assertInstanceOf(SqlSource.Subselect.class, beside.left());
    }

    @ParameterizedTest
    @DisplayName("a list the plan does not take among a list of columns is left to the fold rules")
    @ValueSource(strings = {
        // a list of columns that reads the value of another's list
        PERSON + "->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])->project(~[a: r|$r.n, b: r|$r.v->concatenate('y')])",
        // of groups
        PERSON + "->groupBy(~FIRM, ~c: x|$x.AGE: y|$y->sum())->project(~[f: r|$r.FIRM, v: r|$r.FIRM->concatenate('z')])",
        // a join under a prefix after it: whether the list's select carries on into the join's is the fold rules' to
        // say, by how each column is written
        PERSON + "->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])" + EMPLOYED_BY_NAME,
        PERSON + "->limit(3)->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + "])" + EMPLOYED_BY_NAME,
    })
    void aListLeftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("two lists among a list of columns are refused, by the fold rules: the plan has none")
    void twoListsAmongAListOfColumns() {
        String query = PERSON + "->project(~[n: x|$x.NAME, v: " + BOTH_NAMES + ", w: x|$x.FIRM->concatenate('q')])";
        assertNull(planOf(query));
        assertThrows(com.legend.error.NotImplementedException.class, () -> lowerer().lower(List.of(typed(query))));
    }

    @ParameterizedTest
    @DisplayName("each different row by columns that hold the order's keys is of the ordered rows' own select")
    @ValueSource(strings = {
        PERSON + "->sort(~AGE->ascending())->distinct()",
        PERSON + "->sort(~AGE->ascending())->distinct(~[AGE, NAME])",
        PERSON + "->sort([~AGE->ascending(), ~NAME->descending()])->distinct(~[NAME, AGE])",
        PERSON + "->filter(x|$x.AGE > 30)->sort(~NAME->ascending())->select(~[NAME, FIRM])->distinct(~[NAME])",
    })
    void eachDifferentRowKeepsTheOrderItsColumnsHold(String query) {
        assertNotNull(planOf(query), query);
        SqlSelect made = written(query);
        assertTrue(made.distinct() && !made.orderBy().isEmpty(), query);
        assertFalse(made.from() instanceof SqlSource.Subselect, query);
    }

    @ParameterizedTest
    @DisplayName("each different row by columns that drop a key of the order is of the ordered rows as a table of "
            + "their own")
    @ValueSource(strings = {
        PERSON + "->sort(~AGE->ascending())->distinct(~[NAME])",
        PERSON + "->sort(~AGE->ascending())->select(~[NAME])->distinct(~[NAME])",
        PERSON + "->sort([~AGE->ascending(), ~NAME->ascending()])->distinct(~[NAME])",
        PERSON + "->sort(~AGE->ascending())->sort(~NAME->ascending())->distinct(~[NAME])",
    })
    void eachDifferentRowIsOverAnOrderItsColumnsDrop(String query) {
        assertNotNull(planOf(query), query);
        SqlSelect made = written(query);
        assertTrue(made.distinct() && made.orderBy().isEmpty(), query);
        assertTrue(made.from() instanceof SqlSource.Subselect rows && rows.inner() instanceof SqlSelect under
                && !under.orderBy().isEmpty(), query);
    }

    @ParameterizedTest
    @DisplayName("an order's key is as its sort read it, and a column listed after a condition as the rows are then")
    @ValueSource(strings = {
        PERSON + BESIDE + "->sort(~F_NAME->ascending())->filter(x|$x.F_NAME->isNotEmpty())->distinct(~[F_NAME])",
        PERSON + BESIDE + "->sort(~F_NAME->ascending())->filter(x|$x.F_NAME->isNotEmpty())->select(~[F_NAME, CITY])",
    })
    void anOrdersKeyIsAsItsSortReadIt(String query) {
        assertNotNull(planOf(query), query);
        SqlSelect made = written(query);
        // the key was read of rows a firm may be absent from; the list, of rows a condition left none such in
        assertTrue(made.orderBy().get(0).expr() instanceof SqlExpr.Column key
                && key.type() instanceof TypeFact.Typed sorted && sorted.nullable(), query);
        assertTrue(made.projections().get(0).expr() instanceof SqlExpr.Column column
                && column.type() instanceof TypeFact.Typed listed && !listed.nullable(), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("a last part the plan does not have yet is left to the fold rules")
    @ValueSource(strings = {
        // each different row by named columns, of rows in the order of a key worked out or kept under another name,
        // or by a column worked out where a key is dropped
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~older->ascending())->distinct(~[older])",
        PERSON + "->project(~[a: x|$x.NAME, b: x|$x.NAME])->sort(~a->ascending())->distinct(~[b])",
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~NAME->ascending())->distinct(~[older])",
        // rows in the order of a key that is worked out, made a table of their own
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~older->ascending())->sort(~NAME->ascending())",
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~older->ascending())->limit(3)->filter(x|$x.AGE > 30)",
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~older->ascending())->groupBy(~FIRM, ~n: x|$x.AGE: y|$y->sum())",
        // a count that is worked out
        PERSON + "->limit(1 + 1)",
    })
    void lastPartsLeftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("a sort by a column worked out in its rows' select is of that select: the key is the column's value, "
            + "written again")
    @ValueSource(strings = {
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~older->ascending())",
        PERSON + "->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])->sort(~older->descending())",
        PERSON + "->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])->sort([~name->ascending(), ~older->ascending()])",
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~older->ascending())->limit(3)",
        PERSON + "->filter(x|$x.AGE > 30)->extend(~older: x|$x.AGE + 1)->sort(~older->ascending())->select(~[NAME])",
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~older->ascending())->filter(x|$x.AGE > 30)",
        PERSON + "->project(~[FIRM: x|$x.FIRM, older: x|$x.AGE + 1])->distinct()->sort(~older->ascending())",
        PERSON + "->extend(~older: x|$x.AGE + 1)->groupBy(~older, ~n: x|$x.AGE: y|$y->sum())"
                + "->sort(~older->ascending())",
    })
    void aSortByAWorkedOutColumnIsOfItsSelect(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        SqlSelect made = written(query);
        assertInstanceOf(SqlSource.Table.class, made.from(), query);
        assertTrue(made.orderBy().stream().anyMatch(k -> !(k.expr() instanceof SqlExpr.Column)), query);
        assertTrue(made.orderBy().stream().allMatch(k -> k.outputName() != null), query);
    }

    @ParameterizedTest
    @DisplayName("a sort by a column that is not written again (a window's, one that reads no column) is over its "
            + "rows as a table of their own")
    @ValueSource(strings = {
        PERSON + NUMBERED + "->sort(~rn->ascending())",
        PERSON + NUMBERED + "->sort([~NAME->ascending(), ~rn->descending()])->limit(3)",
        PERSON + "->extend(~one: x|1)->sort(~one->ascending())",
        PERSON + "->filter(x|$x.AGE > 30)->extend(~one: x|1)->sort([~one->ascending(), ~AGE->ascending()])",
        PERSON + "->project(~[FIRM: x|$x.FIRM, one: x|1])->distinct()->sort(~one->ascending())",
    })
    void aSortByAColumnNotWrittenAgainIsOverATable(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        SqlSelect made = written(query);
        assertInstanceOf(SqlSource.Subselect.class, made.from(), query);
        assertTrue(made.orderBy().stream().allMatch(k -> k.expr() instanceof SqlExpr.Column
                && k.outputName() == null), query);
    }

    @ParameterizedTest
    @DisplayName("new names are given in the rows' select where it lists no columns, or is over a table of its own "
            + "whose columns it lists")
    @ValueSource(strings = {
        PERSON + "->rename(~NAME, ~name)",
        PERSON + "->filter(x|$x.AGE > 30)->rename(~NAME, ~name)",
        PERSON + "->sort(~AGE->ascending())->rename(~AGE, ~age)",
        PERSON + "->rename(~NAME, ~name)->filter(x|$x.name == 'Ann')",
        PERSON + "->rename(~NAME, ~name)->sort(~name->ascending())->limit(2)",
        PERSON + "->rename(~NAME, ~name)->rename(~AGE, ~age)",
        PERSON + "->limit(3)->filter(x|$x.AGE > 30)->rename(~NAME, ~name)",
        PERSON + "->limit(3)->select(~[NAME, AGE])->rename(~NAME, ~name)",
        PLACES + "->rename(~place, ~where)",
    })
    void aRenameIsOfItsRowsSelect(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        SqlSelect made = written(query);
        assertFalse(made.from() instanceof SqlSource.Subselect rows && rows.inner() instanceof SqlSelect under
                && under.from() instanceof SqlSource.Subselect, query);
        assertTrue(made.projections().stream().anyMatch(p -> p.alias() != null), query);
    }

    @ParameterizedTest
    @DisplayName("new names are given over rows cut, made different or grouped, and over one table's whose columns "
            + "are listed: those rows are a table of their own")
    @ValueSource(strings = {
        PERSON + "->limit(3)->rename(~NAME, ~name)",
        PERSON + "->distinct()->rename(~NAME, ~name)",
        PERSON + "->select(~[NAME, AGE])->rename(~NAME, ~name)",
        PERSON + "->project(~[a: x|$x.NAME, b: x|$x.AGE + 1])->rename(~b, ~c)",
        PERSON + "->extend(~b: x|$x.AGE + 1)->rename(~b, ~c)->filter(x|$x.c > 3)",
        PERSON + "->groupBy(~FIRM, ~n: x|$x.AGE: y|$y->sum())->rename(~n, ~total)",
        PERSON + "->groupBy(~FIRM, ~n: x|$x.AGE: y|$y->sum())->sort(~n->ascending())->rename(~n, ~total)",
        PERSON + "->sort(~AGE->ascending())->rename(~AGE, ~age)->sort(~NAME->ascending())",
        PERSON + "->sort(~AGE->ascending())->limit(2)->rename(~AGE, ~age)->sort(~NAME->ascending())",
        PERSON + NUMBERED + "->rename(~rn, ~place)",
        PERSON + NUMBERED + "->rename(~NAME, ~name)->filter(x|$x.rn > 1)",
        PERSON + "->limit(3)" + NUMBERED + "->rename(~rn, ~place)->sort(~place->ascending())",
    })
    void aRenameIsOverRowsThatAreATableOfTheirOwn(String query) {
        assertNotNull(planOf(query), query);
        assertTrue(written(query).from() instanceof SqlSource.Subselect, query);
    }

    @Test
    @DisplayName("a rename in a join's side is of that side's plan")
    void aRenameInAJoinsSide() {
        String query = PERSON + "->join(" + FIRMS + "->concatenate(" + CITIES
                + "->groupBy(~place, ~name: x|$x.name: y|$y->max())), JoinKind.LEFT, {p, x|$p.FIRM == $x.name}, 'x_')";
        assertNotNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("a rename the fold rules place by the select they wrote is left to them")
    @ValueSource(strings = {
        PERSON + EMPLOYED + "->rename(~NAME, ~name)",
        PERSON + "->extend(~q: x|$x.AGE + 1)->sort(~q->ascending())->rename(~q, ~r)",
        PERSON + "->limit(3)->project(~[a: x|$x.NAME, b: x|$x.AGE + 1])->rename(~b, ~c)",
        PERSON + "->groupBy(~FIRM, ~n: x|$x.AGE: y|$y->sum())->distinct()->rename(~n, ~total)",
        PERSON + NUMBERED + "->filter(x|$x.AGE > 3)->rename(~rn, ~place)",
        PERSON + NUMBERED + "->select(~[NAME, AGE])->rename(~NAME, ~name)",
        PERSON + "->extend(~g: x|$x.AGE + 1)->extend(~q: x|$x.g + 1)->rename(~q, ~next)",
    })
    void aRenameLeftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("the rows of several queries put together are a plan, and so are the steps over them")
    @ValueSource(strings = {
        PERSON + "->concatenate(" + PERSON + ")",
        PERSON + "->filter(x|$x.AGE > 60)->concatenate(" + PERSON + "->filter(x|$x.AGE < 20))",
        PLACES,
        PLACES + "->filter(x|$x.name == 'Oslo')",
        PLACES + "->project(~[n: x|$x.name])",
        PLACES + "->select(~[place])",
        PLACES + "->extend(~known: x|$x.place->isNotEmpty())",
        PLACES + "->sort(~name->ascending())->limit(5)",
        PLACES + "->filter(x|$x.name != 'Oslo')->project(~[n: x|$x.name, p: x|$x.place])->sort(~p->descending())",
        PLACES + "->distinct()",
        PLACES + "->distinct()->sort(~name->ascending())->limit(3)",
        PLACES + "->distinct(~[name, place])",
        PLACES + "->distinct(~[place])",
        PERSON + "->concatenate(" + PERSON + ")->distinct()",
        // three of them, in a row and one inside another
        FIRMS + "->concatenate(" + CITIES + ")->concatenate(" + FIRMS + ")",
        FIRMS + "->concatenate(" + CITIES + "->concatenate(" + FIRMS + "))",
        // one of them with last parts or steps of its own, or itself rows put together
        FIRMS + "->sort(~name->ascending())->limit(2)->concatenate(" + CITIES + ")",
        FIRMS + "->distinct()->concatenate(" + CITIES + ")",
        "(" + PLACES + ")->filter(x|$x.name == 'Oslo')->concatenate(" + FIRMS + ")",
        "(" + PLACES + ")->distinct()->concatenate(" + FIRMS + ")",
        "(" + PLACES + ")->limit(4)->concatenate(" + FIRMS + ")",
        PERSON + EMPLOYED + "->select(~[NAME, f_CITY])->concatenate(" + PERSON + EMPLOYED + "->select(~[NAME, f_CITY]))",
        // beside a join
        PERSON + "->join(" + PLACES + ", JoinKind.LEFT, {p, x|$p.FIRM == $x.name}, 'x_')",
        PLACES + "->join(" + PERSON + ", JoinKind.INNER, {x, p|$x.name == $p.FIRM}, 'p_')",
        PLACES + "->join(" + PERSON + ", JoinKind.INNER, {x, p|$x.name == $p.FIRM}, 'p_')->filter(x|$x.p_AGE > 30)",
        PLACES + "->filter(x|$x.name != 'Oslo')->join(" + PERSON + ", JoinKind.LEFT, {x, p|$x.name == $p.FIRM}, 'p_')",
        PERSON + "->join(" + PLACES + "->filter(x|$x.name != 'Oslo'), JoinKind.LEFT, {p, x|$p.FIRM == $x.name}, 'x_')",
        PLACES + "->join(" + PLACES + ", JoinKind.LEFT, {a, b|$a.name == $b.name}, 'b_')",
    })
    void combined(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    private static List<Class<?>> steps(Plan plan) {
        return plan.steps.stream().<Class<?>>map(Object::getClass).toList();
    }

    private static final String WRITTEN = "#TDS\n  s, v\n  A, 1\n  B, 2\n  A, 3\n#";

    @ParameterizedTest
    @DisplayName("rows written in the query are where a plan's rows begin: a step over them reads their columns as "
            + "it reads a table's")
    @ValueSource(strings = {
        WRITTEN,
        WRITTEN + "->filter(x|$x.v > 1)",
        WRITTEN + "->extend(~twice: x|$x.v * 2)->select(~[s, twice])",
        WRITTEN + "->groupBy(~s, ~total: x|$x.v: y|$y->sum())->sort(~s->ascending())",
        WRITTEN + "->sort(~v->ascending())->limit(2)",
        WRITTEN + "->distinct()",
    })
    void rowsWrittenInTheQueryAreWhereAPlansRowsBegin(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        assertInstanceOf(Plan.Written.class, plan.steps.get(0), query);
        assertInstanceOf(SqlSource.Values.class, written(query).from(), query);
    }

    @ParameterizedTest
    @DisplayName("rows written in the query are joined as a table is, on either side")
    @ValueSource(strings = {
        WRITTEN + "->join(" + FIRM + ", JoinKind.LEFT, {w, f|$w.s == $f.F_NAME}, 'f_')",
        PERSON + "->join(" + WRITTEN + ", JoinKind.INNER, {p, w|$p.NAME == $w.s}, 'w_')",
        PERSON + "->join(" + WRITTEN + "->filter(w|$w.v > 1), JoinKind.LEFT, {p, w|$p.NAME == $w.s})",
    })
    void rowsWrittenInTheQueryAreJoinedAsATableIs(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        assertInstanceOf(SqlSource.Join.class, written(query).from(), query);
    }

    @Test
    @DisplayName("no rows written are left to the fold rules: their select says so in a condition of its own")
    void noRowsWrittenAreLeftToTheFolds() {
        String query = "#TDS\n  s, v\n#->filter(x|$x.s == 'A')";
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    /** Each person's place among those of their firm, the oldest first. */
    private static final String NUMBERED = "->extend(over(~FIRM, ~AGE->descending()), ~rn: {p, w, r|$p->rowNumber($r)})";

    @ParameterizedTest
    @DisplayName("a window column is a step of the select its rows are in: they keep their columns, and are put in "
            + "an order and cut after it")
    @ValueSource(strings = {
        PERSON + NUMBERED,
        PERSON + "->filter(x|$x.AGE > 30)" + NUMBERED,
        PERSON + "->extend(~older: x|$x.AGE + 1)" + NUMBERED,
        PERSON + "->project(~[n: x|$x.NAME, FIRM: x|$x.FIRM, AGE: x|$x.AGE])" + NUMBERED,
        PERSON + EMPLOYED + NUMBERED,
        PERSON + "->extend(over(~FIRM, [ascending(~AGE)], rows(unbounded(), 0)), ~running: {p, w, r|$r.AGE}: y|$y->sum())",
        PERSON + "->extend(over(~FIRM, ~AGE->descending()), ~before: {p, w, r|$p->lag($r).NAME})",
        WRITTEN + "->extend(over(~s), ~total: {p, w, r|$r.v}: y|$y->sum())",
        PERSON + "->extend(~total: x|$x.AGE: y|$y->sum())",
        PERSON + NUMBERED + "->sort(~NAME->ascending())",
        PERSON + NUMBERED + "->sort(~NAME->ascending())->limit(2)",
        PERSON + NUMBERED + "->limit(2)",
    })
    void aWindowColumnIsAStepOfItsRowsSelect(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        assertTrue(steps(plan).contains(Plan.Window.class), query);
    }

    @ParameterizedTest
    @DisplayName("a window column reads the rows its select has: over rows cut, made different or grouped under a "
            + "key it is over those rows as a table of their own")
    @ValueSource(strings = {
        PERSON + "->limit(3)" + NUMBERED,
        PERSON + "->distinct()" + NUMBERED,
        PERSON + "->groupBy(~[FIRM, AGE], ~n: x|$x.NAME: y|$y->count())" + NUMBERED,
    })
    void aWindowColumnOverRowsCutIsOverATableOfItsOwn(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(List.of(Plan.Rows.class, Plan.Window.class), steps(plan), query);
        assertInstanceOf(SqlSource.Subselect.class, written(query).from(), query);
    }

    @ParameterizedTest
    @DisplayName("a step after a window column that reads none of the window's columns is of the same select")
    @ValueSource(strings = {
        PERSON + NUMBERED + "->filter(x|$x.AGE > 30)",
        PERSON + NUMBERED + "->select(~[NAME, rn])",
        PERSON + NUMBERED + "->extend(~older: x|$x.AGE + 1)",
        PERSON + NUMBERED + "->extend(over(~FIRM), ~oldest: {p, w, r|$r.AGE}: y|$y->max())",
    })
    void aStepAfterAWindowColumnIsOfItsSelect(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        assertInstanceOf(SqlSource.Table.class, written(query).from(), query);
    }

    @ParameterizedTest
    @DisplayName("a value that reads a window column reads it of the rows as a table of their own: a window's value "
            + "is written once")
    @ValueSource(strings = {
        PERSON + NUMBERED + "->extend(~twice: x|$x.rn * 2)",
        PERSON + NUMBERED + "->extend(over(~FIRM), ~most: {p, w, r|$r.rn}: y|$y->max())",
        PERSON + NUMBERED + "->extend(over(~rn), ~again: {p, w, r|$p->rowNumber($r)})",
        PERSON + NUMBERED + "->project(~[NAME: x|$x.NAME, twice: x|$x.rn * 2])",
    })
    void aValueThatReadsAWindowColumnReadsItOfATable(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        assertInstanceOf(SqlSource.Subselect.class, written(query).from(), query);
    }

    @Test
    @DisplayName("rows with a window column and a condition are a table of their own under a join")
    void rowsWithAWindowColumnAreATableUnderAJoin() {
        String query = PERSON + NUMBERED + "->filter(x|$x.AGE > 30)" + EMPLOYED;
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(List.of(Plan.Rows.class, Plan.Join.class), steps(plan), query);
    }

    @ParameterizedTest
    @DisplayName("a condition on a window column, groups of rows that have one, a join straight after one, and a "
            + "window column over rows in an order are left to the fold rules")
    @ValueSource(strings = {
        PERSON + NUMBERED + "->filter(x|$x.rn == 1)",
        PERSON + NUMBERED + "->groupBy(~FIRM, ~n: x|$x.rn: y|$y->max())",
        PERSON + NUMBERED + EMPLOYED,
        PERSON + "->sort(~NAME->ascending())" + NUMBERED,
        // one row of totals takes a total over every row in its own select where that reads none of its columns
        PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())->extend(~t: x|1: y|$y->sum())",
        PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())->extend(~t: x|$x.n: y|$y->sum())",
        PERSON + "->groupBy(~[], ~n: x|$x.AGE: y|$y->sum())->extend(~t: x|1: y|$y->sum())",
        PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())->sort(~n->ascending())->extend(~t: x|1: y|$y->sum())",
        PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())->extend(over(~n), ~rn: {p, w, r|$p->rowNumber($r)})",
    })
    void moreAfterAWindowColumnIsLeftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("rows put together are where a plan's rows begin, each of their queries a plan of its own, and a "
            + "step over them reads their columns as it reads a table's")
    void rowsPutTogetherAreWhereRowsBegin() {
        Plan plan = planOf(FIRMS + "->concatenate(" + CITIES + "->concatenate(" + FIRMS + "))"
                + "->filter(x|$x.name == 'Oslo')");
        assertNotNull(plan);
        assertEquals(List.of(Plan.Combine.class, Plan.Filter.class), steps(plan));
        Plan.Combine together = (Plan.Combine) plan.steps.get(0);
        assertEquals(3, together.branches.size(), "rows put together inside rows put together are one list of them");
        for (Plan each : together.branches) {
            assertEquals(List.of(Plan.Read.class, Plan.Compute.class), steps(each));
        }
        assertNull(together.once);
        Plan.Filter held = (Plan.Filter) plan.steps.get(1);
        assertEquals("name", plan.nameOf(held.condition.reads[0]));
        assertTrue(plan.ofATable(held.condition.reads[0]), "a column of the rows put together, made by no step");
    }

    @Test
    @DisplayName("a statement that is only rows put together is their union; under a step the union is a table of "
            + "its own, and the step is written once over it")
    void aUnionIsATableOfItsOwnUnderAStep() {
        SqlUnion bare = assertInstanceOf(SqlUnion.class, lowerer().lower(List.of(typed(PLACES))));
        assertTrue(bare.all());
        assertEquals(2, bare.branches().size());
        SqlSelect over = written(PLACES + "->filter(x|$x.name == 'Oslo')");
        SqlSource.Subselect table = assertInstanceOf(SqlSource.Subselect.class, over.from());
        SqlUnion under = assertInstanceOf(SqlUnion.class, table.inner());
        assertTrue(under.all());
        assertNotNull(over.where());
        for (SqlQuery each : under.branches()) {
            assertNull(assertInstanceOf(SqlSelect.class, each).where(), "the condition is not written in each");
        }
    }

    @Test
    @DisplayName("each different row of rows put together is how they are put together: the union that keeps one of "
            + "each, and no step after it")
    void eachDifferentRowIsTheUnionsOwn() {
        Plan plan = planOf(PLACES + "->distinct()->sort(~name->ascending())");
        assertNotNull(plan);
        assertEquals(List.of(Plan.Combine.class, Plan.Order.class), steps(plan));
        assertNotNull(((Plan.Combine) plan.steps.get(0)).once);
        SqlSelect once = written(PLACES + "->distinct()");
        assertTrue(!once.distinct());
        SqlSource.Subselect table = assertInstanceOf(SqlSource.Subselect.class, once.from());
        assertTrue(!assertInstanceOf(SqlUnion.class, table.inner()).all());
        // each different value of some of the columns is a step over the union that keeps every row
        Plan some = planOf(PLACES + "->distinct(~[place])");
        assertNotNull(some);
        assertEquals(List.of(Plan.Combine.class, Plan.Distinct.class), steps(some));
        assertNull(((Plan.Combine) some.steps.get(0)).once);
    }

    @Test
    @DisplayName("each different row of rows put together lists its columns: a column added to them is added to the "
            + "list, and a join of them is of the list")
    void eachDifferentRowListsItsColumns() {
        String once = PERSON + "->concatenate(" + PERSON + ")->distinct()";
        List<String> row = written(once).projections().stream().map(p -> p.out().name()).toList();
        assertTrue(row.size() > 1 && row.contains("AGE"), row.toString());
        SqlSelect added = written(once + "->extend(~older: x|$x.AGE + 1)");
        List<String> names = new ArrayList<>(row);
        names.add("older");
        assertEquals(names, added.projections().stream().map(p -> p.out().name()).toList());
        assertInstanceOf(SqlUnion.class, assertInstanceOf(SqlSource.Subselect.class, added.from()).inner());
        // every row of rows put together is a table's row, and its star
        SqlSelect every = written(PERSON + "->concatenate(" + PERSON + ")->extend(~older: x|$x.AGE + 1)");
        assertInstanceOf(SqlExpr.Star.class, every.projections().get(0).expr());
        assertEquals(2, every.projections().size());
        // a join of them is of the list, as a table of its own
        SqlSource.Join joined = assertInstanceOf(SqlSource.Join.class, written(once + EMPLOYED).from());
        assertInstanceOf(SqlSource.Subselect.class, joined.left());
    }

    @Test
    @DisplayName("a column picked by name stays unnamed under a column added after it, one a step made stays named")
    void aColumnAddedKeepsHowTheOthersWereListed() {
        SqlSelect picked = written(PERSON + "->project(~[NAME: x|$x.NAME, AGE: x|$x.AGE])->select(~[NAME])"
                + "->extend(~same: x|$x.NAME)");
        assertEquals(Arrays.asList(null, "same"),
                picked.projections().stream().map(SqlSelect.Projection::alias).toList());
        SqlSelect made = written(PERSON + "->project(~[NAME: x|$x.NAME, AGE: x|$x.AGE])->extend(~same: x|$x.NAME)");
        assertEquals(List.of("NAME", "AGE", "same"),
                made.projections().stream().map(SqlSelect.Projection::alias).toList());
        // an extend's own column picked by name after it, then another added
        SqlSelect both = written(PERSON + "->extend(~older: x|$x.AGE + 1)->select(~[NAME, older])"
                + "->extend(~same: x|$x.NAME)");
        assertEquals(Arrays.asList(null, "older", "same"),
                both.projections().stream().map(SqlSelect.Projection::alias).toList());
    }

    @Test
    @DisplayName("one of the queries put together that has an order or a cut of its own is a table of its own there")
    void aQueryInAnOrderIsATableOfItsOwn() {
        SqlUnion union = assertInstanceOf(SqlUnion.class, lowerer().lower(List.of(
                typed(FIRMS + "->sort(~name->ascending())->limit(2)->concatenate(" + CITIES + ")"))));
        SqlSelect first = assertInstanceOf(SqlSelect.class, union.branches().get(0));
        assertNull(first.limit());
        SqlSelect own = assertInstanceOf(SqlSelect.class,
                assertInstanceOf(SqlSource.Subselect.class, first.from()).inner());
        assertEquals(2L, own.limit());
        assertEquals(1, own.orderBy().size());
        assertInstanceOf(SqlSource.Table.class, assertInstanceOf(SqlSelect.class, union.branches().get(1)).from());
    }

    @ParameterizedTest
    @DisplayName("rows put together with a query that is no plan, or with a step the plan does not have over them, "
            + "are left to the fold rules")
    @ValueSource(strings = {
        // one of the queries is no plan
        FIRMS + "->concatenate(" + CITY + "->project(~[name: c|$c.C_NAME, place: c|$c.C_NAME->toUpper()])"
                + "->sort(~name->ascending())->filter(x|$x.place == 'OSLO'))",
    })
    void combinedLeftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("a query with a step the plan does not have yet is left to the fold rules")
    @ValueSource(strings = {
        // a condition or a list of columns that reads a column worked out in the same select, over rows in an order
        PERSON + "->project(~[name: x|$x.NAME->toUpper(), age: x|$x.AGE])->sort(~age->ascending())"
                + "->filter(x|$x.name == 'ANN')",
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~AGE->ascending())->project(~[oldest: x|$x.older + 1])",
        // a join over a list that only picks and renames columns, which the join is added to as it stands
        PERSON + "->select(~[NAME, FIRM])" + EMPLOYED,
        // one total of rows in an order, which each of its totals reads them in
        PERSON + "->sort(~NAME->ascending())->aggregate(~names: x|$x.NAME: y|$y->joinStrings(', '))",
        // groups of groups, each different group, and a column worked out of their keys alone
        PERSON + GROUPED + "->groupBy(~n, ~firms: x|$x: y|$y->count())",
        PERSON + GROUPED + "->distinct()",
        PERSON + GROUPED + "->extend(~loud: x|$x.FIRM->toOne()->toUpper())",
        // a list's function that names its value as the row is named, and one whose table query reads its value
        PERSON + "->extend(~n: x|[1, 2]->map(x|$x + 1)->sum())",
        PERSON + "->extend(~n: x|[1, 2]->map(v|" + FIRM + "->limit(2)->map(f|$f.CITY->length() + $v)->sum())->sum())",
        // a table query inside a condition that reads such a column, over rows in an order
        PERSON + "->extend(~older: x|$x.AGE + 1)->sort(~AGE->ascending())->filter(x|" + FIRM
                + "->filter(f|($f.F_NAME == $x.FIRM) && ($x.older > 40))->isNotEmpty())",
        // a table query that reads a row a function inside the value binds: a column of it, plain or worked out
        PERSON + "->filter(x|" + FIRM + "->exists(t|" + THEIR_CITIES + "->isNotEmpty()))",
        PERSON + "->filter(x|" + FIRM + "->limit(5)->exists(t|" + THEIR_CITIES + "->isNotEmpty()))",
        PERSON + "->filter(x|" + FIRM + "->distinct()->forAll(t|" + THEIR_CITIES + "->isNotEmpty()))",
        PERSON + "->filter(x|" + FIRM + "->extend(~n: f|" + CITY + "->filter(c|$c.C_NAME == $f.CITY)->size())"
                + "->exists(t|" + CITY + "->filter(d|$d.C_NAME->length() == $t.n)->isNotEmpty()))",
        PERSON + "->filter(x|" + FIRM + "->extend(~n: f|" + CITY + "->filter(c|$c.C_NAME == $f.CITY)->isNotEmpty())"
                + "->exists(t|" + CITY + "->filter(d|($d.C_NAME == $x.NAME) && $t.n)->isNotEmpty()))",
    })
    void leftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    // ------------------------------------------------------------------ groups

    /** People by their firm, with the sum of their ages. */
    private static final String GROUPED = "->groupBy(~FIRM, ~n: x|$x.AGE: y|$y->sum())";

    @ParameterizedTest
    @DisplayName("rows as groups are a plan: their keys and totals read the rows, and the groups may be put in an "
            + "order and cut")
    @ValueSource(strings = {
        PERSON + GROUPED,
        PERSON + "->filter(x|$x.AGE > 30)" + GROUPED,
        PERSON + "->groupBy(~[FIRM, NAME], ~[n: x|$x.AGE: y|$y->sum(), oldest: x|$x.AGE: y|$y->max()])",
        // the rows themselves counted, a total of a value worked out, and a figure of two totals
        PERSON + "->groupBy(~FIRM, ~n: x|$x: y|$y->count())",
        PERSON + "->groupBy(~FIRM, ~n: x|$x.AGE * 2: y|$y->average())",
        PERSON + "->groupBy(~FIRM, ~spread: x|$x.AGE: y|$y->max()->toOne() - $y->min()->toOne())",
        PERSON + "->groupBy(~FIRM, ~names: x|$x.NAME: y|$y->joinStrings(', '))",
        // of rows under other names, joined, put together, cut
        PERSON + "->project(~[firm: x|$x.FIRM, age: x|$x.AGE])->groupBy(~firm, ~n: x|$x.age: y|$y->sum())",
        PERSON + "->select(~[FIRM, AGE])" + GROUPED,
        PERSON + EMPLOYED + "->groupBy(~f_CITY, ~n: x|$x.AGE: y|$y->average())",
        PLACES + "->groupBy(~place, ~n: x|$x.name: y|$y->count())",
        PERSON + "->limit(10)" + GROUPED,
        PERSON + "->distinct()" + GROUPED,
        PERSON + "->sort(~NAME->ascending())" + GROUPED,
        // in an order and cut
        PERSON + GROUPED + "->sort(~FIRM->ascending())",
        PERSON + GROUPED + "->sort(~FIRM->descending())->limit(3)",
        PERSON + GROUPED + "->sort(~n->descending())",
        PERSON + GROUPED + "->sort([~n->descending(), ~FIRM->ascending()])->limit(3)",
        PERSON + GROUPED + "->limit(5)",
        PERSON + GROUPED + "->limit(5)->sort(~FIRM->ascending())",
        // in an order again
        PERSON + GROUPED + "->sort(~n->ascending())->sort(~FIRM->descending())",
        PERSON + GROUPED + "->sort(~n->ascending())->sort(~FIRM->descending())->limit(2)",
        PERSON + GROUPED + "->sort(~n->ascending())->limit(3)->sort(~FIRM->descending())",
        PERSON + GROUPED + "->sort(~n->ascending())->filter(x|$x.FIRM == 'a')->sort(~FIRM->descending())",
        PERSON + GROUPED + "->sort(~FIRM->ascending())->sort(~n->descending())",
        PERSON + "->groupBy(~[FIRM, AGE], ~n: x|$x.AGE: y|$y->sum())->sort(~n->ascending())->sort(~FIRM->ascending())"
                + "->limit(2)",
        // the rows as one group
        PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())",
        PERSON + "->filter(x|$x.AGE > 30)->aggregate(~[n: x|$x: y|$y->count(), oldest: x|$x.AGE: y|$y->max()])",
        PERSON + "->limit(10)->aggregate(~n: x|$x.AGE: y|$y->sum())",
        PERSON + "->sort(~NAME->ascending())->limit(10)->aggregate(~n: x|$x.AGE: y|$y->sum())",
    })
    void grouped(String query) {
        assertNotNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("a group is a step of the select its rows are in: it reads their columns and makes its keys and "
            + "totals")
    void aGroupIsAStep() {
        Plan plan = planOf(PERSON + "->filter(x|$x.AGE > 30)"
                + "->groupBy(~FIRM, ~[n: x|$x.AGE: y|$y->sum(), names: z|$z.NAME: y|$y->joinStrings(', ')])");
        assertNotNull(plan);
        assertEquals(List.of(Plan.Read.class, Plan.Filter.class, Plan.Group.class),
                plan.steps.stream().map(Object::getClass).toList());
        Plan.Group group = (Plan.Group) plan.steps.get(2);
        assertEquals(List.of("FIRM", "AGE", "NAME"), Arrays.stream(group.reads).mapToObj(plan::nameOf).toList());
        assertEquals(List.of("FIRM", "n", "names"), Arrays.stream(group.makes).mapToObj(plan::nameOf).toList());
        assertEquals(List.of("x", "z"), group.through);
    }

    @Test
    @DisplayName("the rows as one group are a group with no keys")
    void allTheRowsAreOneGroup() {
        Plan plan = planOf(PERSON + "->filter(x|$x.AGE > 30)->aggregate(~n: x|$x.AGE: y|$y->sum())");
        assertNotNull(plan);
        assertEquals(List.of(Plan.Read.class, Plan.Filter.class, Plan.Group.class),
                plan.steps.stream().map(Object::getClass).toList());
        Plan.Group group = (Plan.Group) plan.steps.get(2);
        assertTrue(group.keys.isEmpty());
        assertEquals(List.of("n"), Arrays.stream(group.makes).mapToObj(plan::nameOf).toList());
        assertTrue(written(PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())").groupBy().isEmpty());
    }

    @ParameterizedTest
    @DisplayName("a total of a table query inside a value is a plan the value's plan holds")
    @ValueSource(strings = {
        PERSON + "->filter(x|" + THEIR_FIRMS + "->groupBy(~CITY, ~n: f|$f: y|$y->count())->isNotEmpty())",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->aggregate(~n: f|$f: y|$y->count())->isNotEmpty())",
    })
    void aTotalInsideAValue(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertTrue(holdsQueries(plan), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("groups in the order of a key are sorted in their select; in the order of a total, from outside it")
    void groupsInAnOrder() {
        Plan byKey = planOf(PERSON + GROUPED + "->sort(~FIRM->ascending())->limit(3)");
        assertNotNull(byKey);
        assertEquals(List.of(Plan.Read.class, Plan.Group.class, Plan.Order.class, Plan.Cut.class),
                byKey.steps.stream().map(Object::getClass).toList());
        SqlSelect written = written(PERSON + GROUPED + "->sort(~FIRM->ascending())->limit(3)");
        assertEquals(1, written.groupBy().size());
        assertEquals(written.groupBy().get(0), written.orderBy().get(0).expr(), "the key as the select wrote it");

        Plan byTotal = planOf(PERSON + GROUPED + "->sort(~n->descending())");
        assertNotNull(byTotal);
        assertEquals(List.of(Plan.Rows.class, Plan.Order.class),
                byTotal.steps.stream().map(Object::getClass).toList());
        assertEquals(List.of(Plan.Read.class, Plan.Group.class),
                ((Plan.Rows) byTotal.steps.get(0)).plan.steps.stream().map(Object::getClass).toList());

        // a sort after one by a total takes no key of it: the fold rules hand none on
        SqlSelect again = written(PERSON + GROUPED + "->sort(~n->ascending())->sort(~FIRM->descending())");
        assertEquals(1, again.orderBy().size());
        // and after one by a key, that key
        assertEquals(2, written(PERSON + GROUPED + "->sort(~FIRM->ascending())->sort(~n->descending())")
                .orderBy().size());
    }

    @Test
    @DisplayName("groups of rows cut, made different or in an order are groups of those rows as a table of their own")
    void groupsOfRowsCut() {
        for (String rows : List.of("->limit(10)", "->distinct()", "->sort(~NAME->ascending())")) {
            Plan plan = planOf(PERSON + rows + GROUPED);
            assertNotNull(plan, rows);
            assertEquals(List.of(Plan.Rows.class, Plan.Group.class),
                    plan.steps.stream().map(Object::getClass).toList(), rows);
        }
    }

    @Test
    @DisplayName("a list of columns that reads a total of groups is over the groups as a table of their own; one that "
            + "reads only their keys is the fold rules'")
    void columnsOverGroups() {
        for (String columns : List.of("~[firm: g|$g.FIRM, twice: g|$g.n * 2]", "~[twice: g|$g.n + $g.n]",
                "~[firm: g|$g.FIRM, sum: g|$g.n]", "~[sum: g|$g.n]")) {
            String query = PERSON + GROUPED + "->project(" + columns + ")";
            Plan plan = planOf(query);
            assertNotNull(plan, columns);
            Plan.Rows groups = assertInstanceOf(Plan.Rows.class, plan.steps.get(0), columns);
            assertEquals(List.of(Plan.Read.class, Plan.Group.class), steps(groups.plan), columns);
            assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), columns);
        }
        // a total is written once, in the groups' select
        SqlSelect twice = written(PERSON + GROUPED + "->project(~[firm: g|$g.FIRM, twice: g|$g.n + $g.n])");
        assertTrue(twice.groupBy().isEmpty());
        assertEquals(1, assertInstanceOf(SqlSelect.class,
                assertInstanceOf(SqlSource.Subselect.class, twice.from()).inner()).groupBy().size());
        for (String columns : List.of("~[firm: g|$g.FIRM]", "~[firm: g|$g.FIRM->isEmpty()]",
                "~[firm: g|$g.FIRM, again: g|$g.FIRM]")) {
            String query = PERSON + GROUPED + "->project(" + columns + ")";
            assertNull(planOf(query), columns);
            assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), columns);
        }
        // a table query in such a list the fold rules write before they find the total: theirs
        for (String columns : List.of("~[firms: g|" + FIRM + "->size(), sum: g|$g.n]",
                "~[sum: g|$g.n, firms: g|" + FIRM + "->size()]",
                "~[older: g|" + PERSON + "->filter(y|$y.AGE > $g.n)->size()]")) {
            String query = PERSON + GROUPED + "->project(" + columns + ")";
            assertNull(planOf(query), columns);
            assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), columns);
        }
        // groups cut, and one row of totals, are a table of their own whatever the list reads
        for (String query : List.of(PERSON + GROUPED + "->limit(2)->project(~[firm: g|$g.FIRM])",
                PERSON + GROUPED + "->limit(2)->project(~[firms: g|" + FIRM + "->size(), sum: g|$g.n])",
                PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())->project(~[twice: g|$g.n * 2])")) {
            assertNotNull(planOf(query), query);
            assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
        }
    }

    @ParameterizedTest
    @DisplayName("a condition on groups is in their select, by a key or a total, and two are one")
    @ValueSource(strings = {"->filter(g|$g.n > 40)", "->filter(g|$g.FIRM == 'a')",
        "->filter(g|$g.n > 40 && $g.FIRM->isNotEmpty())", "->filter(g|$g.n > 40)->filter(g|$g.FIRM == 'a')"})
    void aConditionOnGroups(String conditions) {
        String query = PERSON + GROUPED + conditions;
        Plan plan = planOf(query);
        assertNotNull(plan, conditions);
        assertEquals(List.of(Plan.Read.class, Plan.Group.class), steps(plan).subList(0, 2), conditions);
        assertTrue(steps(plan).subList(2, plan.steps.size()).stream().allMatch(Plan.Filter.class::equals), conditions);
        SqlSelect written = written(query);
        assertNotNull(written.having(), conditions);
        assertNull(written.where(), conditions);
        assertEquals(1, written.groupBy().size(), conditions);
        assertInstanceOf(SqlSource.Table.class, written.from(), conditions);
    }

    @ParameterizedTest
    @DisplayName("what follows a condition on groups is said as it is after the groups")
    @ValueSource(strings = {"->sort(~FIRM->ascending())", "->sort(~n->descending())", "->limit(3)",
        "->extend(~twice: g|$g.n * 2)", "->project(~[sum: g|$g.n])", "->select(~[n])", "->distinct()",
        "->groupBy(~n, ~firms: g|$g.FIRM: y|$y->count())", "->rename(~n, ~sum)",
        "->sort(~n->descending())->limit(3)->extend(~twice: g|$g.n * 2)->sort(~FIRM->ascending())"})
    void afterAConditionOnGroups(String next) {
        String query = PERSON + GROUPED + "->filter(g|$g.n > 40)" + next;
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), next);
    }

    @Test
    @DisplayName("a condition on groups cut, or on one row of totals, is over them as a table of their own; one that "
            + "holds a table query is the fold rules'")
    void aConditionOnGroupsApart() {
        for (String query : List.of(PERSON + GROUPED + "->limit(2)->filter(g|$g.n > 40)",
                PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())->filter(g|$g.n > 40)")) {
            assertNotNull(planOf(query), query);
            SqlSelect written = written(query);
            assertNull(written.having(), query);
            assertInstanceOf(SqlSource.Subselect.class, written.from(), query);
        }
        String asks = PERSON + GROUPED + "->filter(g|" + FIRM + "->filter(f|$f.F_NAME == $g.FIRM)->size() > $g.n)";
        assertNull(planOf(asks));
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(asks))));
    }

    @Test
    @DisplayName("a column worked out over groups that reads a total is over the groups as a table of their own; one "
            + "that reads only their keys, or holds a table query, is the fold rules'")
    void aColumnWorkedOutOverGroups() {
        for (String column : List.of("~twice: g|$g.n * 2", "~both: g|$g.FIRM->toOne() + $g.n->toString()",
                "~[twice: g|$g.n * 2, loud: g|$g.FIRM->toOne()->toUpper()]")) {
            for (String conditions : List.of("", "->filter(g|$g.n > 40)")) {
                String query = PERSON + GROUPED + conditions + "->extend(" + column + ")";
                Plan plan = planOf(query);
                assertNotNull(plan, query);
                Plan.Rows groups = assertInstanceOf(Plan.Rows.class, plan.steps.get(0), query);
                assertEquals(Plan.Group.class, steps(groups.plan).get(1), query);
                SqlSelect written = written(query);
                assertTrue(written.groupBy().isEmpty(), query);
            }
        }
        for (String column : List.of("~loud: g|$g.FIRM->toOne()->toUpper()",
                "~more: g|" + FIRM + "->filter(f|$f.F_NAME == $g.FIRM)->size() + $g.n",
                "~[firms: g|" + FIRM + "->size(), twice: g|$g.n * 2]")) {
            String query = PERSON + GROUPED + "->extend(" + column + ")";
            assertNull(planOf(query), column);
            assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), column);
        }
    }

    @ParameterizedTest
    @DisplayName("a choice of the groups' columns narrows their select")
    @ValueSource(strings = {"->select(~[n])", "->select(~[n, FIRM])", "->select(~[FIRM])",
        "->filter(g|$g.n > 40)->select(~[FIRM])", "->select(~[n])->filter(g|$g.n > 40)",
        "->sort(~FIRM->ascending())->select(~[n])", "->select(~[FIRM, n])->sort(~FIRM->ascending())"})
    void aChoiceOfTheGroupsColumns(String next) {
        String query = PERSON + GROUPED + next;
        Plan plan = planOf(query);
        assertNotNull(plan, next);
        assertTrue(steps(plan).contains(Plan.Choice.class), next);
        SqlSelect written = written(query);
        assertEquals(1, written.groupBy().size(), next);
        assertInstanceOf(SqlSource.Table.class, written.from(), next);
        assertEquals(next.contains("[n, FIRM]") || next.contains("[FIRM, n]") ? 2 : 1, written.projections().size(),
                next);
    }

    @ParameterizedTest
    @DisplayName("a column of groups that reads no row is listed after their keys and totals")
    @ValueSource(strings = {"->extend(~k: g|'k')", "->extend(~[k: g|'k', one: g|1])", "->extend(~k: g|'k')->select(~[k, n])",
        "->filter(g|$g.n > 40)->extend(~k: g|'k')", "->select(~[n])->extend(~k: g|'k')->select(~[k])"})
    void aColumnOfGroupsThatReadsNoRow(String next) {
        String query = PERSON + GROUPED + next;
        Plan plan = planOf(query);
        assertNotNull(plan, next);
        assertTrue(steps(plan).contains(Plan.Constants.class), next);
        SqlSelect written = written(query);
        assertEquals(1, written.groupBy().size(), next);
        assertInstanceOf(SqlSource.Table.class, written.from(), next);
        // one row of totals takes it in its own select too, and a choice of that row's columns is over it
        String total = PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum())" + next.replace("FIRM", "n");
        assertNotNull(planOf(total), total);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(total))), total);
        // of what else may follow it, and of a column that reads a key, a plan says nothing yet
        for (String after : List.of("->sort(~k->ascending())", "->filter(g|$g.k == 'k')", "->limit(2)",
                "->extend(~loud: g|$g.FIRM->toOne()->toUpper())", "->rename(~k, ~c)")) {
            String other = PERSON + GROUPED + "->extend(~k: g|'k')" + after;
            assertNull(planOf(other), other);
            assertDoesNotThrow(() -> lowerer().lower(List.of(typed(other))), other);
        }
    }

    @ParameterizedTest
    @DisplayName("what follows a choice of the groups' columns is said as it is after the groups")
    @ValueSource(strings = {"->extend(~twice: g|$g.n * 2)", "->project(~[sum: g|$g.n])", "->sort(~n->descending())",
        "->limit(3)", "->distinct()", "->select(~[n])", "->rename(~n, ~sum)",
        "->sort(~n->descending())->limit(3)->extend(~twice: g|$g.n * 2)"})
    void afterAChoiceOfTheGroupsColumns(String next) {
        String query = PERSON + GROUPED + "->select(~[n, FIRM])" + next;
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), next);
        // a column of one row of totals asked as a value is such a choice
        String total = PERSON + "->aggregate(~n: x|$x.AGE: y|$y->sum()).n->toOne()";
        assertNotNull(planOf(total));
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(total))));
        // a choice of one row of totals, and of groups cut, is over a table of their own
        for (String apart : List.of(PERSON + "->aggregate(~[n: x|$x.AGE: y|$y->sum(), m: x|$x.AGE: y|$y->max()])",
                PERSON + GROUPED + "->limit(2)")) {
            String other = apart + "->select(~[n])" + next;
            assertDoesNotThrow(() -> lowerer().lower(List.of(typed(other))), other);
        }
    }

    @Test
    @DisplayName("a column worked out over rows cut is over them as a table of their own, the order they had said "
            + "again there")
    void aColumnWorkedOutOverRowsCut() {
        String query = PERSON + "->sort(~AGE->descending())->limit(10)->extend(~older: x|$x.AGE + 1)";
        Plan plan = planOf(query);
        assertNotNull(plan);
        Plan.Rows cut = assertInstanceOf(Plan.Rows.class, plan.steps.get(0));
        assertTrue(cut.ordered);
        assertEquals(List.of(Plan.Read.class, Plan.Order.class, Plan.Cut.class), steps(cut.plan));
        SqlSelect written = written(query);
        assertNull(written.limit());
        assertEquals(List.of("AGE desc"), keys(query));
        SqlSelect under = assertInstanceOf(SqlSelect.class,
                assertInstanceOf(SqlSource.Subselect.class, written.from()).inner());
        assertEquals(10L, under.limit());
        assertEquals(1, under.orderBy().size());

        // rows in no order, and each different row, likewise
        for (String rows : List.of("->limit(10)", "->distinct()", "->sort(~AGE->descending())->distinct()",
                "->sort(~AGE->descending())->drop(2)")) {
            String other = PERSON + rows + "->extend(~older: x|$x.AGE + 1)";
            Plan over = planOf(other);
            assertNotNull(over, rows);
            assertInstanceOf(Plan.Rows.class, over.steps.get(0), rows);
            assertDoesNotThrow(() -> lowerer().lower(List.of(typed(other))), rows);
        }
    }

    @ParameterizedTest
    @DisplayName("what follows a column worked out over rows cut is said as it is after any rows in an order")
    @ValueSource(strings = {"->sort(~NAME->ascending())", "->sort(~older->ascending())->limit(3)", "->limit(3)",
        "->filter(x|$x.older > 40)", "->distinct()", "->groupBy(~FIRM, ~n: x|$x.older: y|$y->sum())",
        "->aggregate(~n: x|$x.older: y|$y->sum())", "->select(~[NAME, older])", "->extend(~oldest: x|$x.older + 1)",
        "->rename(~older, ~next)", "->distinct(~[FIRM])", "->limit(3)->extend(~oldest: x|$x.older + 1)"})
    void afterAColumnWorkedOutOverRowsCut(String next) {
        String query = PERSON + "->sort(~AGE->descending())->limit(10)->extend(~older: x|$x.AGE + 1)" + next;
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), next);
    }

    @ParameterizedTest
    @DisplayName("a column worked out over rows cut whose order cannot be said again over them is the fold rules'")
    @ValueSource(strings = {
        // the order's key is a column the rows no longer have
        PERSON + "->sort(~AGE->descending())->select(~[NAME, FIRM])->limit(10)->extend(~loud: x|$x.NAME->toUpper())",
        // or have under another name
        PERSON + "->sort(~AGE->descending())->rename(~AGE, ~years)->limit(10)->extend(~older: x|$x.years + 1)",
        // each different row by named columns, after such a column
        PERSON + "->sort(~AGE->descending())->limit(10)->extend(~older: x|$x.AGE + 1)->distinct(~[FIRM])",
        // the order said again, its key then dropped, before rows cut again take another column
        PERSON + "->sort(~AGE->descending())->limit(10)->extend(~older: x|$x.AGE + 1)->select(~[NAME, older])->limit(3)"
                + "->extend(~oldest: x|$x.older + 1)",
        // such a column read by the next step is written again there, or the rows made a table of their own that
        // keeps no order, by how it is written
        PERSON + "->sort(~AGE->descending())->limit(10)->extend(~older: x|$x.AGE + 1)->extend(~oldest: x|$x.older + 1)",
        PERSON + "->sort(~AGE->ascending())->limit(3)->extend(~firms: x|" + THEIR_FIRMS + "->size())"
                + "->extend(~more: x|$x.firms + 1)->sort(~NAME->ascending())",
        PERSON + "->sort(~AGE->ascending())->limit(3)->extend(~firms: x|" + THEIR_FIRMS + "->size())"
                + "->filter(x|$x.firms > 1)->sort(~NAME->ascending())",
        PERSON + "->sort(~AGE->ascending())->distinct()->extend(~firms: x|" + THEIR_FIRMS + "->size())"
                + "->project(~[name: x|$x.NAME, more: x|$x.firms + 1])->sort(~name->ascending())",
    })
    void aColumnWorkedOutOverRowsCutLeftToTheFolds(String query) {
        assertNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("groups in the order of a total hand no key on, past a column worked out over them cut too")
    @ValueSource(strings = {"->limit(3)->extend(~more: g|$g.n + 1)->sort(~FIRM->ascending())",
        "->limit(3)->extend(~more: g|$g.n + 1)->sort(~more->ascending())",
        "->distinct()->extend(~more: g|$g.n + 1)->sort(~FIRM->ascending())",
        "->limit(3)->extend(~more: g|$g.n + 1)->limit(2)->extend(~most: g|$g.n + 2)->sort(~FIRM->ascending())"})
    void groupsInTheOrderOfATotalThenAColumnWorkedOut(String next) {
        String query = PERSON + GROUPED + "->sort(~n->descending())" + next;
        assertNotNull(planOf(query), next);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), next);
        assertEquals(1, written(query).orderBy().size(), next);
    }

    // ------------------------------------------------------------------ a table query inside a value

    /** Whether a value of {@code plan}, or of a plan its rows begin at the rows of, holds a table query. */
    private static boolean holdsQueries(Plan plan) {
        return plan.holdsQueries() || (plan.steps.get(0) instanceof Plan.Rows under && holdsQueries(under.plan));
    }

    @ParameterizedTest
    @DisplayName("a table query inside a value is a plan of its own, which reads the rows outside it")
    @ValueSource(strings = {
        PERSON + "->filter(x|" + THEIR_FIRMS + "->isNotEmpty())",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->isEmpty())",
        PERSON + "->filter(x|!" + THEIR_FIRMS + "->isEmpty() && ($x.AGE > 30))",
        PERSON + "->filter(x|" + FIRM + "->exists(f|$f.F_NAME == $x.FIRM))",
        PERSON + "->filter(x|$x.FIRM->in(" + FIRM + "->select(~[F_NAME])))",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->size() > 1)",
        // the steps a select holds, inside the value
        PERSON + "->filter(x|" + THEIR_FIRMS + "->select(~[CITY])->isNotEmpty())",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->project(~[place: f|$f.CITY->toUpper()])->isNotEmpty())",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->sort(~CITY->ascending())->limit(2)->isNotEmpty())",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->distinct()->isNotEmpty())",
        PERSON + "->filter(x|" + PLACED + "->filter(f|$f.F_NAME == $x.FIRM)->isNotEmpty())",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->concatenate(" + FIRM
                + "->filter(f|$f.CITY == $x.NAME))->isNotEmpty())",
        // in a column, and under a select's last parts
        PERSON + "->extend(~employed: x|" + THEIR_FIRMS + "->isNotEmpty())",
        PERSON + "->project(~[name: x|$x.NAME, firms: x|" + THEIR_FIRMS + "->size()])",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->isNotEmpty())->sort(~NAME->ascending())->limit(10)",
        // over a joined row
        PERSON + EMPLOYED + "->filter(x|" + CITY + "->filter(c|$c.C_NAME == $x.f_CITY)->isNotEmpty())",
        // inside a function that binds a row of its own, which the query does not read
        PERSON + "->filter(x|" + FIRM + "->exists(t|($t.F_NAME == $x.FIRM) && " + CITY
                + "->filter(d|$d.C_NAME == $x.NAME)->isNotEmpty()))",
        // a function inside such a function, which reads the row the outer one binds: a column of it, plain or
        // worked out by a table query
        PERSON + "->filter(x|" + FIRM + "->exists(t|" + CITY + "->exists(d|$d.C_NAME == $t.CITY)))",
        PERSON + "->filter(x|" + FIRM + "->extend(~n: f|" + CITY + "->filter(c|$c.C_NAME == $f.CITY)->size())"
                + "->exists(t|" + CITY + "->exists(d|$d.C_NAME->length() == $t.n)))",
        PERSON + "->filter(x|" + FIRM + "->extend(~n: f|" + CITY + "->filter(c|$c.C_NAME == $f.CITY)->isNotEmpty())"
                + "->exists(t|" + CITY + "->exists(d|($d.C_NAME == $x.NAME) && $t.n)))",
        // in a join's condition, reading both sides
        PERSON + "->join(" + FIRM + ", JoinKind.INNER, {x, f|" + CITY
                + "->filter(c|($c.C_NAME == $f.CITY) && ($x.FIRM == $f.F_NAME))->isNotEmpty()}, 'f_')",
        // on rows that are a table of their own first: each once, cut, joined and cut, and so inside the value
        PERSON + "->distinct()->filter(x|" + THEIR_FIRMS + "->isNotEmpty())",
        PERSON + "->sort(~AGE->ascending())->limit(5)->filter(x|!" + THEIR_FIRMS + "->isEmpty())",
        PERSON + "->limit(5)->project(~[name: x|$x.NAME, employed: x|" + THEIR_FIRMS + "->isNotEmpty()])",
        PERSON + EMPLOYED + "->limit(5)->filter(x|" + CITY + "->filter(c|$c.C_NAME == $x.f_CITY)->isNotEmpty())",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->isNotEmpty())->limit(5)->filter(x|" + CITY
                + "->filter(c|$c.C_NAME == $x.NAME)->isNotEmpty())",
        PERSON + "->filter(x|" + FIRM + "->limit(3)->filter(f|$f.F_NAME == $x.FIRM)->isNotEmpty())",
        PERSON + "->filter(x|" + FIRM + "->distinct()->filter(f|($f.F_NAME == $x.FIRM) && " + CITY
                + "->filter(c|$c.C_NAME == $f.CITY)->isNotEmpty())->isNotEmpty())",
        // two in one value, and one inside another that reads both rows outside it
        PERSON + "->filter(x|" + THEIR_FIRMS + "->isNotEmpty() || " + CITY
                + "->filter(c|$c.C_NAME == $x.NAME)->isNotEmpty())",
        PERSON + "->filter(x|" + FIRM + "->filter(f|($f.F_NAME == $x.FIRM) && " + CITY
                + "->filter(c|($c.C_NAME == $f.CITY) && ($c.COUNTRY == $x.NAME))->isNotEmpty())->isNotEmpty())",
    })
    void queriesInsideValues(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertTrue(holdsQueries(plan), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("what a query inside a value reads of the row outside it is a read of the value")
    void aQueryInsideAValueReadsTheRowOutside() {
        Plan plan = planOf(PERSON + "->filter(x|" + THEIR_FIRMS + "->isNotEmpty())");
        assertNotNull(plan);
        Plan.Filter kept = assertInstanceOf(Plan.Filter.class, plan.steps.get(1));
        // only the query inside the condition names the person's FIRM
        assertEquals(List.of("FIRM"), Arrays.stream(kept.condition.reads).mapToObj(plan::nameOf).toList());
        Plan firms = plan.inside(kept.condition.body.children().get(0));
        assertNotNull(firms);
        assertEquals(List.of(Plan.Read.class, Plan.Filter.class), steps(firms));
        assertFalse(firms.holdsQueries());
    }

    @Test
    @DisplayName("a query inside a query inside a value is the inner plan's, and reads each row outside it")
    void aQueryInsideAQueryInsideAValue() {
        Plan plan = planOf(PERSON + "->filter(x|" + FIRM + "->filter(f|($f.F_NAME == $x.FIRM) && " + CITY
                + "->filter(c|($c.C_NAME == $f.CITY) && ($c.COUNTRY == $x.NAME))->isNotEmpty())->isNotEmpty())");
        assertNotNull(plan);
        Plan.Filter kept = assertInstanceOf(Plan.Filter.class, plan.steps.get(1));
        // the person's NAME is read two queries in
        assertEquals(List.of("FIRM", "NAME"),
                Arrays.stream(kept.condition.reads).mapToObj(plan::nameOf).sorted().toList());
        Plan firms = plan.inside(kept.condition.body.children().get(0));
        assertNotNull(firms);
        assertTrue(firms.holdsQueries());
        Plan.Filter theirs = assertInstanceOf(Plan.Filter.class, firms.steps.get(1));
        assertEquals(List.of("CITY", "F_NAME"),
                Arrays.stream(theirs.condition.reads).mapToObj(firms::nameOf).sorted().toList());
    }

    /** People cut, kept where firms cut, kept where people cut, and so on {@code deep} times, have one of theirs. */
    private static String cutAndAsked(int level, int deep) {
        boolean people = level % 2 == 0;
        String row = "r" + level;
        String tie = level == 0 ? "" : people ? "($" + row + ".FIRM == $r" + (level - 1) + ".F_NAME)"
                : "($" + row + ".F_NAME == $r" + (level - 1) + ".FIRM)";
        String asked = level == deep ? "" : cutAndAsked(level + 1, deep) + "->isNotEmpty()";
        String kept = tie.isEmpty() ? asked : asked.isEmpty() ? tie : tie + " && " + asked;
        return (people ? PERSON : FIRM) + "->limit(100)->filter(" + row + "|" + kept + ")";
    }

    @Test
    @DisplayName("a condition on rows cut is written once, however deep it stands: a table and its cut rows a level")
    void aConditionOnRowsCutIsWrittenOnce() {
        for (int deep : new int[] {1, 4, 12}) {
            Lowerer lowerer = lowerer();
            lowerer.lower(List.of(typed(cutAndAsked(0, deep))));
            assertEquals("t" + 2 * (deep + 1), lowerer.nextAlias(), deep + " deep");
        }
    }

    @Test
    @DisplayName("a query inside a condition is written where the condition is, in the one statement")
    void aQueryInsideAValueIsWrittenInItsPlace() {
        SqlSelect people = written(PERSON + "->filter(x|" + THEIR_FIRMS + "->isNotEmpty())");
        SqlExpr.Exists asked = assertInstanceOf(SqlExpr.Exists.class, people.where());
        SqlSelect firms = assertInstanceOf(SqlSelect.class, asked.subquery());
        assertInstanceOf(SqlSource.Table.class, firms.from());
        assertNotNull(firms.where());
    }

    /** How many selects {@code plan} is: itself, and each plan its rows begin at the rows of. */
    private static int selects(Plan plan) {
        return plan.steps.get(0) instanceof Plan.Rows under ? 1 + selects(under.plan) : 1;
    }

    @ParameterizedTest
    @DisplayName("a step the select of the steps under it holds is that select's: the query is one select")
    @ValueSource(strings = {
        // a condition on rows in an order, or on listed columns
        PERSON + "->sort(~AGE->ascending())->filter(x|$x.AGE > 30)",
        PERSON + "->project(~[name: x|$x.NAME, age: x|$x.AGE])->filter(x|$x.age > 30)",
        PERSON + "->select(~[NAME, AGE])->filter(x|$x.AGE > 30)->filter(x|$x.NAME != 'Ann')",
        // a list of columns over rows in an order, or over a list
        PERSON + "->sort(~AGE->ascending())->project(~[name: x|$x.NAME])",
        PERSON + "->sort(~AGE->ascending())->select(~[NAME, AGE])",
        PERSON + "->select(~[NAME, AGE])->select(~[NAME])",
        PERSON + "->project(~[name: x|$x.NAME, age: x|$x.AGE])->select(~[age])",
        PERSON + "->project(~[name: x|$x.NAME, age: x|$x.AGE])->project(~[n: x|$x.name, older: x|$x.age + 1])",
        PERSON + "->select(~[NAME, AGE])->extend(~older: x|$x.AGE + 1)",
        PERSON + "->extend(~older: x|$x.AGE + 1)->select(~[NAME, older])",
        // extends one after another, a later one reading a table's column or an earlier one's rename of it
        PERSON + "->extend(~older: x|$x.AGE + 1)->extend(~younger: x|$x.AGE - 1)->extend(~same: x|$x.AGE)"
                + "->extend(~again: x|$x.same + 1)",
        PERSON + "->extend(~older: x|$x.AGE + 1)->filter(x|$x.AGE > 30)->extend(~younger: x|$x.AGE - 1)",
        // rows skipped and then cut, an order after each different row, a join after a condition
        PERSON + "->drop(2)->limit(3)",
        PERSON + "->distinct()->sort(~AGE->ascending())",
        PERSON + "->filter(x|$x.AGE > 30)" + EMPLOYED + "->filter(x|$x.f_CITY == 'Oslo')",
        // each different row of rows put together is how they are put together, and a step over them is their select's
        PLACES + "->distinct()->select(~[name])",
        PLACES + "->distinct()->filter(x|$x.name == 'Oslo')",
        PERSON + EMPLOYED + "->distinct()->sort(~f_CITY->ascending())->limit(3)",
    })
    void aStepItsSelectHolds(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("a step the select of the steps under it does not hold begins a plan over theirs: two selects")
    @ValueSource(strings = {
        // a condition on rows cut, or made different
        PERSON + "->limit(2)->filter(x|$x.AGE > 30)",
        PERSON + "->drop(2)->filter(x|$x.AGE > 30)",
        PERSON + "->slice(1, 5)->filter(x|$x.AGE > 30)",
        PERSON + "->distinct()->filter(x|$x.AGE > 30)",
        // a join over rows cut, made different or in an order, and over a condition on joined rows
        PERSON + "->limit(2)" + EMPLOYED,
        PERSON + "->drop(2)" + EMPLOYED,
        PERSON + "->distinct()" + EMPLOYED,
        PERSON + "->sort(~AGE->ascending())" + EMPLOYED,
        PERSON + EMPLOYED + "->filter(x|$x.f_CITY == 'Oslo')"
                + "->join(" + CITY + ", JoinKind.LEFT, {x, c|$x.f_CITY == $c.C_NAME}, 'c_')",
        // an order over rows in an order, or cut
        PERSON + "->sort(~AGE->ascending())->sort(~NAME->ascending())",
        PERSON + "->limit(5)->sort(~AGE->ascending())",
        PERSON + "->drop(5)->sort(~AGE->ascending())",
        // a cut of rows cut, and rows skipped after any cut
        PERSON + "->limit(5)->limit(2)",
        PERSON + "->slice(1, 5)->limit(2)",
        PERSON + "->limit(5)->drop(2)",
        PERSON + "->drop(5)->drop(2)",
        PERSON + "->limit(5)->slice(1, 3)",
        PERSON + "->drop(5)->slice(1, 3)",
        // each different row of rows in an order, or cut
        PERSON + "->limit(5)->distinct()",
        PERSON + "->project(~[name: x|$x.NAME])->limit(5)->distinct(~[name])",
        PERSON + "->distinct(~[FIRM, NAME])->distinct(~[FIRM])",
        // a list of columns over rows cut, or made different
        PERSON + "->limit(2)->select(~[NAME])",
        PERSON + "->limit(2)->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])",
        PERSON + "->distinct()->select(~[NAME])",
        PERSON + "->distinct()->project(~[name: x|$x.NAME])",
        // a column worked out, read once its rows are a table of their own
        PERSON + "->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])->limit(5)->filter(x|$x.older > 40)",
        PERSON + "->extend(~older: x|$x.AGE + 1)->limit(2)->project(~[oldest: x|$x.older + 1])",
        // each different row of rows made different
        PERSON + "->project(~[name: x|$x.NAME])->distinct()->distinct()",
        // over rows put together
        PLACES + "->limit(3)->filter(x|$x.name == 'Oslo')",
        PLACES + "->distinct()->limit(3)->select(~[name])",
    })
    void aStepBeginsAPlanOverTheRows(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(2, selects(plan), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("extends one after another are one select, each column written once in the order it was added")
    void extendsInARow() {
        StringBuilder query = new StringBuilder(PERSON);
        for (int i = 0; i < 40; i++) {
            query.append("->extend(~e").append(i).append(": x|$x.AGE + ").append(i).append(")");
        }
        Plan plan = planOf(query.toString());
        assertNotNull(plan);
        assertEquals(1, selects(plan));
        assertEquals(41, plan.steps.size());
        SqlSelect made = written(query.toString());
        assertInstanceOf(SqlSource.Table.class, made.from());
        assertEquals(41, made.projections().size());
        for (int i = 0; i < 40; i++) {
            assertEquals("e" + i, made.projections().get(i + 1).alias());
        }
    }

    @ParameterizedTest
    @DisplayName("one of the queries put together, or a join's left side, may be a plan of several selects")
    @ValueSource(strings = {
        FIRMS + "->concatenate(" + CITIES + "->filter(x|$x.name == 'Oslo'))",
        FIRMS + "->concatenate(" + CITIES + "->limit(3)->sort(~name->ascending()))",
        PERSON + "->join(" + FIRMS + "->concatenate(" + CITIES + "->filter(x|$x.name == 'Oslo'))"
                + ", JoinKind.LEFT, {p, x|$p.FIRM == $x.name}, 'x_')",
        PERSON + "->sort(~AGE->descending())->limit(10)" + EMPLOYED + "->sort(~AGE->descending())->limit(10)",
        PERSON + "->limit(9)->filter(x|$x.AGE > 30)->limit(3)->sort(~NAME->ascending())->drop(1)->distinct()",
    })
    void plansOfSeveralSelects(String query) {
        assertNotNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("the plan over rows that are a table of their own begins at them, and writes them as a subselect")
    void rowsOfAPlanAreWhereThePlanOverThemBegins() {
        String query = PERSON + "->sort(~AGE->descending())->limit(10)" + EMPLOYED + "->filter(x|$x.f_CITY == 'Oslo')";
        Plan plan = planOf(query);
        assertNotNull(plan);
        assertEquals(List.of(Plan.Rows.class, Plan.Join.class, Plan.Filter.class), steps(plan));
        Plan under = ((Plan.Rows) plan.steps.get(0)).plan;
        assertEquals(List.of(Plan.Read.class, Plan.Order.class, Plan.Cut.class), steps(under));
        SqlSelect written = written(query);
        assertNotNull(written.where());
        assertNull(written.limit());
        SqlSource.Join join = assertInstanceOf(SqlSource.Join.class, written.from());
        SqlSelect first = assertInstanceOf(SqlSelect.class,
                assertInstanceOf(SqlSource.Subselect.class, join.left()).inner());
        assertEquals(10L, first.limit());
        assertEquals(1, first.orderBy().size());
        assertInstanceOf(SqlSource.Table.class, first.from());
        assertInstanceOf(SqlSource.Table.class, join.right());
    }

    private static List<String> keys(String query) {
        return written(query).orderBy().stream().map(k -> ((SqlExpr.Column) k.expr()).name()
                + (k.ascending() ? "" : " desc")).toList();
    }

    @Test
    @DisplayName("a sort of rows in an order keeps that order among the rows its own keys leave equal")
    void aSortKeepsTheOrderTheRowsHad() {
        Plan plan = planOf(PERSON + "->sort(~AGE->descending())->sort(~FIRM->ascending())");
        assertNotNull(plan);
        Plan.Order order = (Plan.Order) plan.steps.get(1);
        assertEquals(List.of("FIRM", "AGE"), List.of(plan.nameOf(order.reads[0]), plan.nameOf(order.reads[1])));
        assertEquals(List.of("FIRM", "AGE desc"), keys(PERSON + "->sort(~AGE->descending())->sort(~FIRM->ascending())"));
        // three deep, the last asked first
        assertEquals(List.of("NAME", "FIRM", "AGE desc"),
                keys(PERSON + "->sort(~AGE->descending())->sort(~FIRM->ascending())->sort(~NAME->ascending())"));
        // a key asked again is the new sort's alone
        assertEquals(List.of("AGE", "FIRM"),
                keys(PERSON + "->sort([~AGE->descending(), ~FIRM->ascending()])->sort(~AGE->ascending())"));
        // the rows cut, or with a condition on them, are still in their order
        assertEquals(List.of("FIRM", "AGE desc"),
                keys(PERSON + "->sort(~AGE->descending())->limit(5)->sort(~FIRM->ascending())"));
        assertEquals(List.of("FIRM", "AGE desc"),
                keys(PERSON + "->sort(~AGE->descending())->filter(x|$x.AGE > 30)->sort(~FIRM->ascending())"));
        // rows that became a table of their own for another step first are in no order the sort knows
        assertEquals(List.of("FIRM"),
                keys(PERSON + "->sort(~AGE->descending())->limit(5)->filter(x|$x.AGE > 30)->sort(~FIRM->ascending())"));
        // a key the rows no longer have is not kept
        assertEquals(List.of("NAME"),
                keys(PERSON + "->sort(~AGE->descending())->select(~[NAME, FIRM])->sort(~NAME->ascending())"));
    }

    // ------------------------------------------------------------------ a statement that is one value

    @ParameterizedTest
    @DisplayName("a statement that is one value is a plan with no rows of its own, which holds the plan of each table "
            + "query inside the value")
    @ValueSource(strings = {
        PERSON + "->size()",
        PERSON + "->filter(x|$x.AGE > 30)->size()",
        PERSON + "->filter(x|$x.AGE > 30)->isNotEmpty()",
        PERSON + "->isEmpty()",
        PERSON + "->select(~[NAME])->size() + " + FIRM + "->size()",
        PERSON + GROUPED + "->size()",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->isNotEmpty())->size()",
        // a value the value code writes as a table query of its own making: the plan makes the query
        PERSON + "->filter(x|$x.AGE > 30).NAME->size()",
        PERSON + "->filter(x|$x.AGE > 30).NAME->joinStrings(', ')",
    })
    void aStatementThatIsOneValue(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertTrue(plan.steps.isEmpty(), query);
        assertTrue(plan.holdsQueries(), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @Test
    @DisplayName("a value that reads no rows is a plan that holds nothing")
    void aValueOfNoRows() {
        Plan plan = planOf("1 + 2");
        assertNotNull(plan);
        assertTrue(plan.steps.isEmpty());
        assertFalse(plan.holdsQueries());
    }

    @Test
    @DisplayName("a value the plan cannot read leaves its statement to the fold rules")
    void aValueLeftToTheFolds() {
        assertNull(planOf("[1, 2, 3]->fold({x, y|$x + $y}, 0)"));
        // a table query inside it that is no plan
        assertNull(planOf(PERSON + "->extend(~d: x|$x.AGE * 2)->sort(~AGE->ascending())->filter(x|$x.d > 1)->size()"));
        // rows asked of what the value code would write as a table query of its own making
        assertNull(planOf(PERSON + "->select(~[NAME])->removeDuplicates()->size()"));
        // a property of rows that is no column of theirs, over rows that are no plan
        assertNull(planOf("#TDS\n  i:Integer, s:String\n  1, a\n  2, b\n#.csv"));
    }

    // ---- a column worked out in the select that reads it ------------------------------------------------------------

    @ParameterizedTest
    @DisplayName("a list of columns may read a column worked out in its select, whose value is written again there")
    @ValueSource(strings = {
        PERSON + "->extend(~older: x|$x.AGE + 1)->extend(~oldest: x|$x.older + 1)",
        PERSON + "->project(~[older: x|$x.AGE + 1])->project(~[oldest: x|$x.older + 1])",
        PERSON + "->project(~[older: x|$x.AGE + 1])->extend(~oldest: x|$x.older + $x.older)",
        PERSON + "->extend(~older: x|$x.AGE + 1)->extend(~oldest: x|$x.older + 1)"
                + "->extend(~more: x|$x.oldest + $x.older)",
        PERSON + "->filter(x|$x.AGE > 30)->extend(~older: x|$x.AGE + 1)"
                + "->project(~[n: x|$x.NAME, o: x|$x.older * 2])",
    })
    void aListOfColumnsReadsAColumnWorkedOutInItsSelect(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        Plan.Compute last = assertInstanceOf(Plan.Compute.class, plan.steps.get(plan.steps.size() - 1), query);
        assertNotNull(last.under, query);
        SqlSelect written = assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(typed(query))), query);
        assertFalse(written.from() instanceof SqlSource.Subselect, query);
    }

    @ParameterizedTest
    @DisplayName("a condition may read a column worked out in its select, whose value it writes again")
    @ValueSource(strings = {
        PERSON + "->project(~[name: x|$x.NAME->toUpper()])->filter(x|$x.name == 'ANN')",
        PERSON + "->extend(~older: x|$x.AGE + 1)->filter(x|$x.older > 40)->extend(~oldest: x|$x.older + 1)",
        // a table query inside the condition reads it of the row outside
        PERSON + "->extend(~older: x|$x.AGE + 1)->filter(x|" + FIRM
                + "->filter(f|($f.F_NAME == $x.FIRM) && ($x.older > 40))->isNotEmpty())",
        // in a branch of rows put together, and in a table query a value counts
        FIRMS + "->concatenate(" + CITY + "->project(~[name: c|$c.C_NAME, place: c|$c.C_NAME->toUpper()])"
                + "->filter(x|$x.place == 'OSLO'))",
        PERSON + "->extend(~d: x|$x.AGE * 2)->filter(x|$x.d > 1)->size()",
    })
    void aConditionReadsAColumnWorkedOutInItsSelect(String query) {
        assertNotNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("a key or a total may read a column worked out in its select, whose value it writes again")
    @ValueSource(strings = {
        PERSON + "->extend(~older: x|$x.AGE + 1)->groupBy(~FIRM, ~n: x|$x.older: y|$y->sum())",
        PERSON + "->project(~[initial: x|$x.NAME->substring(0, 1)])->groupBy(~initial, ~n: x|$x: y|$y->count())",
        PERSON + "->extend(~older: x|$x.AGE + 1)->groupBy(~older, ~[n: x|$x: y|$y->count(), "
                + "most: x|$x.older * 2: y|$y->max()])",
        PERSON + "->extend(~older: x|$x.AGE + 1)->aggregate(~n: x|$x.older: y|$y->sum())",
        PERSON + "->filter(x|$x.AGE > 30)->extend(~older: x|$x.AGE + 1)->filter(x|$x.older < 60)"
                + "->groupBy(~FIRM, ~n: x|$x.older: y|$y->sum())",
    })
    void aGroupReadsAColumnWorkedOutInItsSelect(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertEquals(1, selects(plan), query);
        Plan.Group group = assertInstanceOf(Plan.Group.class, plan.steps.get(plan.steps.size() - 1), query);
        assertNotNull(group.under, query);
        SqlSelect written = assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(typed(query))), query);
        assertFalse(written.from() instanceof SqlSource.Subselect, query);
    }

    @Test
    @DisplayName("a column that is a query of its own is not written again: its rows are a table of their own, and "
            + "it is read of that by name")
    void aColumnThatIsAQueryIsReadByName() {
        String has = PERSON + "->extend(~has: x|" + FIRM + "->filter(f|$f.F_NAME == $x.FIRM)->isNotEmpty())";
        String counted = PERSON + "->extend(~firms: x|" + FIRM + "->filter(f|$f.F_NAME == $x.NAME)->size())";
        for (String query : List.of(
                has + "->groupBy(~has, ~n: x|$x: y|$y->count())",
                has + "->filter(x|$x.has)",
                has + "->extend(~hasNot: x|!$x.has)",
                has + "->project(~[n: x|$x.NAME, hasNot: x|!$x.has])",
                // read from a table query inside the step, whose own condition hands the refusal out to it
                has + "->extend(~both: x|" + FIRM + "->filter(f|($f.F_NAME == $x.NAME) && $x.has)->size())",
                has + "->filter(x|" + FIRM + "->filter(f|($f.F_NAME == $x.NAME) && $x.has)->isNotEmpty())",
                has + "->extend(~both: x|" + FIRM + "->filter(f|$f.CITY == 'Oslo')"
                        + "->filter(f|($f.F_NAME == $x.NAME) && $x.has)->size())",
                // there over rows cut first, which are a table of their own for the condition already
                has + "->extend(~both: x|" + FIRM + "->limit(5)->filter(f|($f.F_NAME == $x.NAME) && $x.has)->size())",
                counted + "->extend(~more: x|" + FIRM + "->filter(f|($f.F_NAME == $x.NAME) && ($x.firms > 2))"
                        + "->size())")) {
            Plan plan = planOf(query);
            assertNotNull(plan, query);
            assertEquals(1, selects(plan), query);
            SqlSelect written = assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(typed(query))), query);
            assertInstanceOf(SqlSource.Subselect.class, written.from(), query);
        }
    }

    @ParameterizedTest
    @DisplayName("a query two deep inside a total asks each row around it for a read its own row refuses: the "
            + "group, whose row it is not, has none to give, and the row it is of becomes a table of its own")
    @ValueSource(strings = {
        // the refused read is the group's own row's, a query of its own
        PERSON + "->extend(~c1: x|" + FIRM + "->size())->groupBy(~AGE, ~z: x|" + FIRM + "->filter(f|" + CITY
                + "->filter(d|($d.C_NAME == $f.CITY) && ($x.c1 > 2))->isNotEmpty())->size(): y|$y->sum())",
        // the refused read is the row's between them, a draw
        PERSON + "->groupBy(~AGE, ~z: x|" + FIRM + "->extend(~q: f|generateGuid()->length())->filter(f|" + CITY
                + "->filter(d|($d.C_NAME == $f.CITY) && ($f.q > $x.AGE))->isNotEmpty())->size(): y|$y->sum())",
    })
    void aGroupAnswersOnlyForItsOwnRow(String query) {
        assertNotNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("what the row a variable is refuses, no row further out is asked for: not one whose variable has "
            + "the same name, nor one that has a column of the same name")
    @ValueSource(strings = {
        // two functions, one inside the other, call their row x
        PERSON + "->extend(~n: x|" + FIRM + "->extend(~k: x|" + CITY + "->size())->filter(x|" + CITY
                + "->filter(c|($c.C_NAME == $x.CITY) && ($x.k > 1))->isNotEmpty())->size())",
        PERSON + "->groupBy(~AGE, ~n: x|" + FIRM + "->extend(~k: x|" + CITY + "->size())->filter(x|" + CITY
                + "->filter(c|($c.C_NAME == $x.CITY) && ($x.k > 1))->isNotEmpty())->size(): y|$y->sum())",
        // the row outside has a column of the name the row between makes
        PERSON + "->extend(~z: x|" + FIRM + "->extend(~AGE: f|generateGuid()->length())->filter(f|" + CITY
                + "->filter(d|$f.AGE > 3)->isNotEmpty())->size())",
    })
    void whatItsRowRefusesNoRowFurtherOutAnswers(String query) {
        assertNotNull(planOf(query), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed(query))), query);
    }

    @ParameterizedTest
    @DisplayName("a group answers for no row but its own: a column of another row that has its name is read of "
            + "that row, made a table of its own. The fold rules read a group's rows by name alone and give the "
            + "group's column there, so the two roads differ on these, and the comparison says so")
    @ValueSource(strings = {
        PERSON + "->groupBy(~NAME, ~z: x|" + FIRM + "->extend(~AGE: f|generateGuid()->length())->filter(f|" + CITY
                + "->filter(d|$f.AGE > 3)->isNotEmpty())->size(): y|$y->sum())",
        PERSON + "->project(~[q: x|$x.AGE])->groupBy(~q, ~z: x|" + FIRM + "->extend(~q: f|generateGuid()->length())"
                + "->filter(f|" + CITY + "->filter(d|$f.q > $x.q)->isNotEmpty())->size(): y|$y->sum())",
        // a group inside a group: the one inside refuses for its own row, and the one outside is not asked
        PERSON + "->extend(~c1: x|$x.AGE + 2)->groupBy(~AGE, ~u: x|" + CITY + "->extend(~c1: f|generateGuid()"
                + "->length())->groupBy(~C_NAME, ~q: f|" + FIRM + "->filter(d|$f.c1 > 25)->size(): y|$y->sum())"
                + "->size(): y|$y->sum())",
        // the group outside reads a column of that name itself
        PERSON + "->extend(~c1: x|$x.AGE + 2)->groupBy(~AGE, ~[t: x|$x.c1: y|$y->sum(), u: x|" + CITY
                + "->extend(~c1: f|" + FIRM + "->size())->groupBy(~C_NAME, ~q: f|" + FIRM
                + "->filter(d|$f.c1 > 25)->size(): y|$y->sum())->size(): y|$y->sum()])",
    })
    void aGroupAnswersForNoRowButItsOwn(String query) {
        assertNotNull(planOf(query), query);
        IllegalStateException differ = assertThrows(IllegalStateException.class,
                () -> lowerer().lower(List.of(typed(query))), query);
        assertTrue(differ.getMessage().startsWith("a statement's plan and the fold rules do not write it alike"),
                differ.getMessage());
    }

    @Test
    @DisplayName("a condition that reads a column worked out in its select says what rows it is on")
    void aConditionThatCopiesSaysItsRows() {
        String query = PERSON + "->extend(~older: x|$x.AGE + 1)->filter(x|$x.older > 40)";
        Plan plan = planOf(query);
        assertNotNull(plan);
        assertEquals(1, selects(plan));
        Plan.Filter condition = assertInstanceOf(Plan.Filter.class, plan.steps.get(plan.steps.size() - 1));
        assertNotNull(condition.under);
        assertTrue(condition.condition.copies);
        SqlSelect written = assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(typed(query))));
        assertFalse(written.from() instanceof SqlSource.Subselect);
        assertNotNull(written.where());
    }

    @Test
    @DisplayName("past the limit on what such reads may add to a select, the writer makes its rows a table of their "
            + "own, and the columns read theirs of it")
    void pastTheLimitTheRowsAreATableOfTheirOwn() {
        String big = "x|" + String.join(" + ", java.util.Collections.nCopies(60, "$x.AGE"));
        for (String query : List.of(
                PERSON + "->extend(~big: " + big + ")->extend(~twice: x|$x.big + $x.big)",
                PERSON + "->project(~[big: " + big + "])->project(~[thrice: x|$x.big + $x.big + $x.big])",
                PERSON + "->extend(~big: " + big + ")->extend(~twice: x|$x.big + $x.big)"
                        + "->extend(~more: x|$x.twice + $x.big)",
                PERSON + "->select(~[NAME, AGE])->extend(~big: " + big + ")->extend(~twice: x|$x.big + $x.big)",
                PERSON + "->extend(~big: " + big + ")->filter(x|($x.big + $x.big + $x.big) > 0)",
                PERSON + "->project(~[big: " + big + "])->filter(x|($x.big + $x.big + $x.big) > 0)")) {
            Plan plan = planOf(query);
            assertNotNull(plan, query);
            // where the rows become a table is the writer's to say: the plan is one select
            assertEquals(1, selects(plan), query);
            SqlSelect written = assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(typed(query))), query);
            SqlSource.Subselect rows = assertInstanceOf(SqlSource.Subselect.class, written.from(), query);
            assertFalse(((SqlSelect) rows.inner()).from() instanceof SqlSource.Subselect, query);
        }
    }

    @ParameterizedTest
    @DisplayName("a list worked out value by value inside a value is that value's own: it reads the row as the "
            + "value does, and holds no query")
    @ValueSource(strings = {
        PERSON + "->extend(~n: x|[1, 2, 3]->map(v|$v + $x.AGE)->sum())",
        PERSON + "->filter(x|[1, 2, 3]->map(v|$v + $x.AGE)->sum() > 3)",
        PERSON + "->project(~[NAME: x|$x.NAME, n: x|[$x.AGE, 2]->map(v|$v * 2)->sum()])",
        PERSON + "->extend(~n: x|[1, 2]->map(v|[3, 4]->map(w|$w + $v + $x.AGE)->sum())->sum())",
    })
    void aListWorkedOutInsideAValueIsTheValuesOwn(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertFalse(holdsQueries(plan), query);
        assertDoesNotThrow(() -> written(query), query);
    }

    @ParameterizedTest
    @DisplayName("a value worked out of each row of a table query inside a value is that query listing the one "
            + "value: a plan of its own, which the value reads")
    @ValueSource(strings = {
        PERSON + "->extend(~last: x|" + THEIR_FIRMS + "->map(f|$f.CITY)->max())",
        PERSON + "->extend(~n: x|" + THEIR_FIRMS + "->map(f|$f.CITY->length() + $x.AGE)->sum())",
        PERSON + "->filter(x|" + THEIR_FIRMS + "->map(f|$f.CITY->length())->sum() > 3)",
        PERSON + "->extend(~n: x|" + FIRM + "->limit(2)->map(f|$f.CITY->length())->sum())",
    })
    void aValueOfEachRowOfAQueryIsAPlanOfItsOwn(String query) {
        Plan plan = planOf(query);
        assertNotNull(plan, query);
        assertTrue(holdsQueries(plan), query);
        assertDoesNotThrow(() -> written(query), query);
    }

    /** The people, as a view names them, and the oldest of each firm's, as another does. */
    private static final String NAMED = "#>{test::DB.V_NAMED}#";
    private static final String OLDEST = "#>{test::DB.V_OLDEST}#";
    private static final String BOUND = "->from(test::RT)";

    /** {@code query} as the lowering is handed it, a view in it the query the view names. */
    private static TypedSpec inlined(String query) {
        List<TypedSpec> body = lets(query);
        assertEquals(1, body.size(), query);
        return body.get(0);
    }

    @ParameterizedTest
    @DisplayName("a view is the query it names and a from() says nothing of its rows: the steps either side are one plan's")
    @ValueSource(strings = {
        NAMED,
        NAMED + "->filter(x|$x.AGE > 30)",
        NAMED + "->filter(x|$x.AGE > 30)->sort(~AGE->descending())->limit(2)",
        NAMED + "->project(~[name: x|$x.NAME->toUpper()])",
        OLDEST,
        OLDEST + "->sort(~AGE->ascending())",
        PERSON + BOUND + "->filter(x|$x.AGE > 30)",
        PERSON + "->filter(x|$x.AGE > 30)" + BOUND + "->project(~[name: x|$x.NAME])",
        PERSON + "->filter(x|$x.AGE > 30)" + BOUND + "->sort(~AGE->descending())" + BOUND + "->limit(2)",
        NAMED + BOUND + "->filter(x|$x.AGE > 30)",
        // on a side of a join, in a value, in rows put together
        FIRM + "->join(" + PERSON + BOUND + "->filter(x|$x.AGE > 30), JoinKind.LEFT, {f, p|$p.FIRM == $f.F_NAME}, 'p_')",
        FIRM + "->join(" + OLDEST + ", JoinKind.LEFT, {f, o|$o.FIRM == $f.F_NAME}, 'o_')",
        FIRM + "->filter(f|" + NAMED + "->filter(x|$x.NAME == $f.F_NAME)->isNotEmpty())",
        FIRMS + BOUND + "->concatenate(" + CITIES + ")",
    })
    void passedThrough(String query) {
        TypedSpec typed = inlined(query);
        Plan plan = Plan.of(lowerer(), typed);
        assertNotNull(plan, query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(typed)), query);
    }

    @Test
    @DisplayName("the steps either side of a from(), and a view's and those after it, are one select's where a table's are")
    void oneSelectAcross() {
        Plan bound = Plan.of(lowerer(), inlined(PERSON + "->filter(x|$x.AGE > 30)" + BOUND
                + "->project(~[name: x|$x.NAME])"));
        assertNotNull(bound);
        assertEquals(List.of(Plan.Read.class, Plan.Filter.class, Plan.Compute.class), steps(bound));
        Plan named = Plan.of(lowerer(), inlined(NAMED + "->filter(x|$x.AGE > 30)"));
        assertNotNull(named);
        assertInstanceOf(Plan.Read.class, named.steps.get(0));
        assertInstanceOf(Plan.Filter.class, named.steps.get(named.steps.size() - 1));
    }

    @Test
    @DisplayName("each different row of rows put together is their union only with nothing between the two")
    void eachOnceAcrossAFrom() {
        Plan together = planOf(PLACES + "->distinct()");
        assertNotNull(together);
        assertEquals(List.of(Plan.Combine.class), steps(together));
        assertFalse(written(PLACES + "->distinct()").distinct());
        String query = PLACES + BOUND + "->distinct()";
        Plan plan = planOf(query);
        assertNotNull(plan);
        assertEquals(List.of(Plan.Combine.class, Plan.Distinct.class), steps(plan));
        // as the fold rules write it, or this throws (BothRoads)
        assertTrue(written(query).distinct());
    }

    /** {@code spec}, each read of the people's table in it {@code whole}'s rows. */
    private static TypedSpec swap(TypedSpec spec, java.util.function.Function<TypedTableReference, TypedSpec> whole) {
        return spec instanceof TypedTableReference table && table.table().equals("T_PERSON") ? whole.apply(table)
                : spec.mapChildren(child -> swap(child, whole));
    }

    private static List<OutputCol> columnsOf(TypedTableReference table) {
        return com.legend.compiler.element.type.Type.schemaView(table.info().type()).columns().stream()
                .map(c -> new OutputCol(c.name(), PureSql.type(c.type()), true, OutputCol.Origin.PHYSICAL)).toList();
    }

    /** The people as a table the statement's session holds. */
    private static TypedSpec kept(TypedTableReference table) {
        return new TypedHeldTable("people", columnsOf(table), table.info());
    }

    /** The people as what is deployed for an access point, asked with {@code values}. */
    private static TypedSpec deployed(TypedTableReference table, List<TypedSpec> values) {
        return new TypedDeployedRead("test::Product.people", "d1", "test", "people", false, false,
                values.stream().<SqlType>map(v -> SqlType.Scalar.VARCHAR).toList(), values, columnsOf(table),
                table.info());
    }

    @ParameterizedTest
    @DisplayName("a table its session holds, and what is deployed for an access point, are read whole as a table is")
    @ValueSource(strings = {
        PERSON,
        PERSON + "->filter(x|$x.AGE > 30)",
        PERSON + "->filter(x|$x.AGE > 30)->project(~[name: x|$x.NAME, older: x|$x.AGE + 1])",
        PERSON + "->sort(~AGE->descending())->limit(2)",
        PERSON + "->distinct()",
        PERSON + GROUPED,
        PERSON + EMPLOYED,
        PERSON + NUMBERED,
        PERSON + "->project(~[n: x|$x.NAME, both: " + BOTH_NAMES + "])",
    })
    void readWhole(String query) {
        TypedSpec held = swap(typed(query), PlanTest::kept);
        Plan ofHeld = Plan.of(lowerer(), held);
        assertNotNull(ofHeld, query);
        assertInstanceOf(Plan.Kept.class, ofHeld.steps.get(0), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(held)), query);
        TypedSpec deployed = swap(typed(query), table -> deployed(table, List.of(typed("'a'"))));
        Plan ofDeployed = Plan.of(lowerer(), deployed);
        assertNotNull(ofDeployed, query);
        assertInstanceOf(Plan.Deployed.class, ofDeployed.steps.get(0), query);
        assertDoesNotThrow(() -> lowerer().lower(List.of(deployed)), query);
    }

    @ParameterizedTest
    @DisplayName("rows read whole on a side of a join, in a value and put together are a plan's")
    @ValueSource(strings = {
        FIRM + "->join(" + PERSON + ", JoinKind.LEFT, {f, p|$p.FIRM == $f.F_NAME}, 'p_')",
        FIRM + "->join(" + PERSON + "->filter(x|$x.AGE > 30), JoinKind.INNER, {f, p|$p.FIRM == $f.F_NAME}, 'p_')",
        FIRM + "->filter(f|" + PERSON + "->filter(x|$x.FIRM == $f.F_NAME)->isNotEmpty())",
        FIRM + "->extend(~people: f|" + PERSON + "->filter(x|$x.FIRM == $f.F_NAME)->size())",
        PERSON + "->select(~[NAME])->concatenate(" + PERSON + "->select(~[NAME]))",
    })
    void readWholeInside(String query) {
        for (java.util.function.Function<TypedTableReference, TypedSpec> whole
                : List.<java.util.function.Function<TypedTableReference, TypedSpec>>of(PlanTest::kept,
                        table -> deployed(table, List.of()))) {
            TypedSpec swapped = swap(typed(query), whole);
            assertNotNull(Plan.of(lowerer(), swapped), query);
            assertDoesNotThrow(() -> lowerer().lower(List.of(swapped)), query);
        }
    }

    /** The first read of a column of the row {@code name} in {@code spec}. */
    private static @com.legend.base.Nullable TypedSpec readOf(TypedSpec spec, String name) {
        if (spec instanceof TypedPropertyAccess read && read.source() instanceof TypedVariable row
                && row.name().equals(name)) {
            return read;
        }
        for (TypedSpec child : spec.children()) {
            TypedSpec found = readOf(child, name);
            if (found != null) {
                return found;
            }
        }
        return null;
    }

    @Test
    @DisplayName("what is deployed, asked with a value that reads a row, is left to the fold rules")
    void deployedAskedWithARow() {
        TypedSpec firms = typed(FIRM + "->filter(f|" + PERSON + "->filter(x|$x.AGE > 30)->isNotEmpty()"
                + " && $f.F_NAME->startsWith('A'))");
        TypedSpec theirName = readOf(firms, "f");
        assertNotNull(theirName);
        assertNull(Plan.of(lowerer(), deployed((TypedTableReference) typed(PERSON), List.of(theirName))));
        // the people deployed for the firm of each row: the statement is written, and alike both ways
        TypedSpec asked = swap(firms, table -> deployed(table, List.of(theirName)));
        SqlSelect written = assertInstanceOf(SqlSelect.class, lowerer().lower(List.of(asked)));
        assertTrue(String.valueOf(written).contains("Deployed[accessPoint=test::Product.people"), String.valueOf(written));
    }

    @Test
    @DisplayName("what is deployed, asked with a value that is a table query, holds a plan of the query or none at all")
    void deployedAskedWithAQuery() {
        TypedTableReference people = (TypedTableReference) typed(PERSON);
        String another = PERSON + "->filter(x|" + FIRM + "->filter(f|$f.F_NAME == $x.FIRM)->isNotEmpty())";
        // how many firms there are, a query that binds no name: a plan of its own
        TypedSpec firms = typed(FIRM + "->size()");
        assertNotNull(Plan.of(lowerer(), deployed(people, List.of(firms))));
        assertInstanceOf(SqlSelect.class,
                lowerer().lower(List.of(swap(typed(another), table -> deployed(table, List.of(firms))))));
        // how many people are deployed: a read the value's plan does not hold, so the statement is the fold rules'
        TypedSpec theirs = swap(typed(PERSON + "->size()"), table -> deployed(table, List.of()));
        assertNull(Plan.of(lowerer(), deployed(people, List.of(theirs))));
        SqlSelect written = assertInstanceOf(SqlSelect.class,
                lowerer().lower(List.of(swap(typed(another), table -> deployed(table, List.of(theirs))))));
        assertTrue(String.valueOf(written).contains("Deployed[accessPoint=test::Product.people"), String.valueOf(written));
    }

    @Test
    @DisplayName("while a plan is written the fold rules write no rows: rows the plan holds no plan of are refused")
    void theFoldRulesWriteNoRowsUnderAPlan() {
        Lowerer lowerer = lowerer();
        Plan value = Plan.of(lowerer, typed("1 + 2"));
        assertNotNull(value);
        lowerer.writing(value);
        IllegalStateException refused =
                assertThrows(IllegalStateException.class, () -> lowerer.relation(typed(PERSON)));
        assertTrue(refused.getMessage().contains("holds no plan of"), refused.getMessage());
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
