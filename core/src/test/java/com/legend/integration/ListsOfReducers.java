// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.error.ModelException;
import com.legend.exec.Sessions;
import com.legend.testbackend.StorelessRuntime;
import com.legend.testbackend.TestBackend;
import com.legend.testing.Lean;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * A LIST THAT HOLDS A REDUCER'S VALUE (PR #362; the user's rulings of 2026-12-19, "option A", and of 2026-12-20, "Yes
 * go ahead with the broad rule for 362"; register row {@code lists-of-reducers-refused}): no list that holds a
 * reducer's value goes to the database, however it is built (a literal, {@code concatenate}, {@code add},
 * {@code split}, {@code toOneMany}, or any other function that yields a list from a reducer's value), on every
 * database: refused by name when the query is planned, naming the function that reads it and the way round, a column of
 * its own for each total, then combined. A database that computes a list read as a list in a query of its own
 * (Postgres's {@code unnest((SELECT ARRAY[...]))}, SQLite's {@code json_each}) computes there an aggregate that reads
 * no column ({@code COUNT(*)}, {@code SUM(1)}) and a window over that query's one row: before the rulings Postgres
 * answered 1, 1 for {@code [$y->count(), 0]->max()} where 3, 2 is right, five rows of 1 for the same in an
 * {@code aggregate}, and 100, 200 for the second partition of a window's {@code [$y->sum(), 100]->max()} where 300, 300
 * is right (PR #362's fourth audit, M1), and for a list a function built from a reducer's value, 1, 1 for
 * {@code $y->count()->concatenate(0)->max()} and {@code a, a} for a split of a constant's join joined again (its fifth,
 * M2), each with no warning, measured on the embedded Postgres. Each row of those audits' tables is refused here
 * ({@link #REFUSED}), the controls among them, whose reducer reads a column and which Postgres answered right: the line
 * is the list, whatever its reducer reads; and so are the three shapes the fifth audit's S1 found answered right before
 * the refusal, a membership and a sort's pick. The right answers are kept by the way round ({@link #WAY_ROUND}) and by
 * the spellings that read no list ({@link #NO_LIST}).
 *
 * <p>Run on each in-process database and on the embedded Postgres by the test named for it
 * ({@code ListsOfReducers<database>Test}: a database is named by its own test alone, DialectLeakRatchetTest), each
 * with the refusals by name its database answers instead: H2 writes no list reduction.
 */
final class ListsOfReducers {

    private ListsOfReducers() {
    }

    /** Two groups, of three values and of two. */
    static final String NUMS = "|#TDS\n  p, o, v\n  0, 1, 10\n  0, 2, 20\n  0, 3, 30\n  1, 1, 100\n  1, 2, 200\n#";

    /** A query refused by its list, holding {@code reducer}'s value, read by {@code reader}. */
    record Refused(String query, String reducer, String reader) {

        /** The refusal, word for word: an extreme of numbers ({@code max()}, {@code min()}, each reader here of
         *  numbers) names its two-argument form beside the way round. */
        String message() {
            String extreme = reader.equals("max()") || reader.equals("min()") ? reader.substring(0, 3) : null;
            return "a list that holds a reducer's value (" + reducer + "), read as a list by " + reader + ", is not"
                    + " supported yet: compute each total in a column of its own first (for example with extend, or a"
                    + " second groupBy), then combine them" + (extreme == null ? "" : "; or, for two values, use the"
                            + " two-argument " + extreme + "(), which reads no list ($y->count()->" + extreme + "(0))");
        }
    }

    /** A query and the rows Pure answers for it. */
    record Answered(String query, List<List<Object>> rows) {
    }

    private static String grouped(String map, String reduce) {
        return NUMS + "->groupBy(~p, ~s:" + map + ":y|" + reduce + ")->sort(~p->ascending())";
    }

    private static String aggregated(String map, String reduce) {
        return NUMS + "->aggregate(~s:" + map + ":y|" + reduce + ")";
    }

    private static String windowed(String reduce) {
        return NUMS + "->extend(over(~p), ~s:{p,w,r|$r.v}:y|" + reduce + ")->sort([~p->ascending(), ~o->ascending()])";
    }

    /** PR #362's fourth audit's M1 table, row by row, then its other measured rows; its fifth audit's M2 table, a list
     *  built by a function, row by row; and the shapes its S1 found answered before the refusal: each refused by name,
     *  named by the function that reads the list (the outermost, where two do). */
    static final List<Refused> REFUSED = List.of(
            new Refused(grouped("x|$x", "[$y->count(), 0]->max()"), "count()", "max()"),
            new Refused(grouped("x|1", "[$y->sum(), 0]->max()"), "sum()", "max()"),
            new Refused(grouped("x|$x", "[$y->count(), 0]->median()"), "count()", "median()"),
            new Refused(aggregated("x|$x", "[$y->count(), 0]->max()"), "count()", "max()"),
            new Refused(windowed("[$y->sum(), 100]->max()"), "sum()", "max()"),
            // the control: its count reads a column, and Postgres answered it right; refused the same
            new Refused(grouped("x|$x.v", "[$y->count(), 0]->max()"), "count()", "max()"),
            // wrong on Postgres and SQLite before the refusal too (1, 1)
            new Refused(grouped("x|$x", "[$y->count(), 0]->sort()->at(1)"), "count()", "at()"),
            new Refused(windowed("[$y->sum(), 300]->removeDuplicates()->size()"), "sum()", "size()"),
            new Refused(windowed("[$y->sum(), 100]->contains(300)"), "sum()", "contains()"),
            // the fifth audit's M2: a list a function builds from a reducer's value (Postgres answered each wrong)
            new Refused(grouped("x|$x", "$y->count()->concatenate(0)->max()"), "count()", "max()"),
            new Refused(aggregated("x|$x", "$y->count()->concatenate(0)->max()"), "count()", "max()"),
            new Refused(grouped("x|$x", "[0, 1]->add($y->count())->max()"), "count()", "max()"),
            new Refused(grouped("x|$x", "$y->count()->concatenate(0)->median()"), "count()", "median()"),
            new Refused(grouped("x|$x", "$y->count()->concatenate([0, 1])->sum()"), "count()", "sum()"),
            new Refused(grouped("x|$x", "$y->count()->toString()->concatenate('0')->joinStrings('-')"), "count()",
                    "joinStrings()"),
            new Refused(grouped("x|'a'", "$y->joinStrings(',')->split(',')->joinStrings('-')"), "joinStrings()",
                    "joinStrings()"),
            new Refused(grouped("x|'a'", "$y->joinStrings(',')->split(',')->size()"), "joinStrings()", "size()"),
            new Refused(grouped("x|$x", "$y->count()->toOneMany()->max()"), "count()", "max()"),
            // the built list's control, its count reading a column (SQLite raised its own "misuse of aggregate"), and
            // the built list over a window (Postgres refused it, "LIST_MAX over Unknown[]")
            new Refused(grouped("x|$x.v", "$y->count()->concatenate(0)->max()"), "count()", "max()"),
            new Refused(windowed("$y->sum()->concatenate(100)->max()"), "sum()", "max()"),
            // the fifth audit's S1: answered right before the refusal, and refused by the user's rulings
            new Refused(grouped("x|$x", "[$y->count(), 0]->contains(3)"), "count()", "contains()"),
            new Refused(grouped("x|$x", "3->in([$y->count(), 0])"), "count()", "in()"),
            new Refused(grouped("x|$x.v", "[$y->count(), 0]->sort()->at(1)"), "count()", "at()"));

    /** The way round of a membership: H2 writes it over a literal list as {@code IN}, and answers it. */
    static final Answered MEMBERSHIP = new Answered(NUMS + "->extend(over(~p), ~t:{p,w,r|$r.v}:y|$y->sum())"
            + "->extend(~s:r|[$r.t, 100]->contains(300))->select(~[p, o, s])->sort([~p->ascending(), ~o->ascending()])",
            rows(row(0, 1, false), row(0, 2, false), row(0, 3, false), row(1, 1, true), row(1, 2, true)));

    /** The way round the refusal names, for each of {@link #REFUSED}'s shapes: each total in a column of its own,
     *  then the list over that column, a level above. Pure's answers. */
    static final List<Answered> WAY_ROUND = List.of(
            new Answered(NUMS + "->groupBy(~p, ~c:x|$x:y|$y->count())->extend(~s:r|[$r.c, 0]->max())"
                    + "->select(~[p, s])->sort(~p->ascending())", rows(row(0, 3), row(1, 2))),
            // the control's
            new Answered(NUMS + "->groupBy(~p, ~c:x|$x.v:y|$y->count())->extend(~s:r|[$r.c, 0]->max())"
                    + "->select(~[p, s])->sort(~p->ascending())", rows(row(0, 3), row(1, 2))),
            new Answered(NUMS + "->groupBy(~p, ~c:x|1:y|$y->sum())->extend(~s:r|[$r.c, 0]->max())"
                    + "->select(~[p, s])->sort(~p->ascending())", rows(row(0, 3), row(1, 2))),
            new Answered(NUMS + "->groupBy(~p, ~c:x|$x:y|$y->count())->extend(~s:r|[$r.c, 0]->median())"
                    + "->select(~[p, s])->sort(~p->ascending())", rows(row(0, 1.5), row(1, 1.0))),
            new Answered(NUMS + "->aggregate(~c:x|$x:y|$y->count())->extend(~s:r|[$r.c, 0]->max())->select(~s)",
                    rows(row(5))),
            new Answered(NUMS + "->extend(over(~p), ~t:{p,w,r|$r.v}:y|$y->sum())->extend(~s:r|[$r.t, 100]->max())"
                    + "->select(~[p, o, s])->sort([~p->ascending(), ~o->ascending()])",
                    rows(row(0, 1, 100), row(0, 2, 100), row(0, 3, 100), row(1, 1, 300), row(1, 2, 300))),
            new Answered(NUMS + "->groupBy(~p, ~c:x|$x:y|$y->count())->extend(~s:r|[$r.c, 0]->sort()->at(1))"
                    + "->select(~[p, s])->sort(~p->ascending())", rows(row(0, 3), row(1, 2))),
            new Answered(NUMS + "->extend(over(~p), ~t:{p,w,r|$r.v}:y|$y->sum())"
                    + "->extend(~s:r|[$r.t, 300]->removeDuplicates()->size())->select(~[p, o, s])"
                    + "->sort([~p->ascending(), ~o->ascending()])",
                    rows(row(0, 1, 2), row(0, 2, 2), row(0, 3, 2), row(1, 1, 1), row(1, 2, 1))),
            // a list built from the total's column, as the fifth audit's M2 builds one from the total
            new Answered(NUMS + "->groupBy(~p, ~c:x|$x:y|$y->count())->extend(~s:r|$r.c->concatenate(0)->max())"
                    + "->select(~[p, s])->sort(~p->ascending())", rows(row(0, 3), row(1, 2))),
            MEMBERSHIP);

    /** What reads no list keeps its answer on every database (each kept by the rule the user ruled on 2026-12-20): a
     *  reducer alone; the arithmetic the parser writes over a list ({@code $y->sum() + 1} is
     *  {@code plus([sum($y), 1])}, an operator run, however it is spelled); a one-element list, its element; a
     *  reducer's value, to-one, read by a list function; the two-argument extremes (the first row's and the control's
     *  answer without a list); a list that holds no reducer's value, the reducer's value the needle. */
    static final List<Answered> NO_LIST = List.of(
            new Answered(grouped("x|$x", "$y->count()"), rows(row(0, 3), row(1, 2))),
            new Answered(grouped("x|$x.v", "$y->sum() + 1"), rows(row(0, 61), row(1, 301))),
            new Answered(grouped("x|$x", "[$y->count(), 1]->plus()"), rows(row(0, 4), row(1, 3))),
            new Answered(windowed("$y->sum() + 1"), rows(row(0, 1, 10, 61), row(0, 2, 20, 61), row(0, 3, 30, 61),
                    row(1, 1, 100, 301), row(1, 2, 200, 301))),
            new Answered(grouped("x|$x.v", "[$y->sum()]->plus()"), rows(row(0, 60), row(1, 300))),
            new Answered(grouped("x|$x", "$y->count()->max()"), rows(row(0, 3), row(1, 2))),
            new Answered(grouped("x|$x.p->toString()", "$y->joinStrings()->joinStrings('-')"),
                    rows(row(0, "000"), row(1, "11"))),
            new Answered(grouped("x|$x", "$y->count()->max(0)"), rows(row(0, 3), row(1, 2))),
            new Answered(grouped("x|$x.v", "$y->count()->max(0)"), rows(row(0, 3), row(1, 2))),
            new Answered(aggregated("x|$x", "$y->count()->max(0)"), rows(row(5))),
            new Answered(windowed("$y->sum()->max(100)"), rows(row(0, 1, 10, 100), row(0, 2, 20, 100),
                    row(0, 3, 30, 100), row(1, 1, 100, 300), row(1, 2, 200, 300))),
            new Answered(grouped("x|$x.v", "$y->sum()->in([60, 70])"), rows(row(0, true), row(1, false))),
            new Answered(grouped("x|$x", "$y->count()->in([3, 5])"), rows(row(0, true), row(1, false))));

    /** A database without a list encoding's refusal, by name: never an answer. */
    static final String NO_LIST_ENCODING = "reached a dialect without a list encoding";

    /** Each shape on {@code backend}'s database: {@link #REFUSED}'s refused word for word; {@link #WAY_ROUND}'s and
     *  {@link #NO_LIST}'s answered, or, for a query {@code refusedHere} names, the database's refusal by name (its
     *  message holds the text named). */
    static void checked(TestBackend backend, Map<String, String> refusedHere) throws Exception {
        String model = backend.withStorelessRuntime("");
        try (Sessions.Session c = backend.openSession()) {
            for (Refused r : REFUSED) {
                ModelException e = assertThrows(ModelException.class,
                        () -> Lean.run(model, r.query(), StorelessRuntime.RUNTIME, c), r.query());
                assertEquals(r.message(), e.getMessage(), backend.name() + ": " + r.query());
            }
            List<Answered> answered = new ArrayList<>(WAY_ROUND);
            answered.addAll(NO_LIST);
            for (Answered a : answered) {
                String refusal = refusedHere.get(a.query());
                if (refusal != null) {
                    Exception e = assertThrows(Exception.class,
                            () -> Lean.run(model, a.query(), StorelessRuntime.RUNTIME, c), a.query());
                    assertTrue(String.valueOf(e.getMessage()).contains(refusal), a.query() + ": " + e.getMessage());
                    continue;
                }
                List<List<Object>> rows = new ArrayList<>();
                for (List<Object> r : Lean.run(model, a.query(), StorelessRuntime.RUNTIME, c).rows()) {
                    rows.add(row(r.toArray()));
                }
                assertEquals(a.rows(), rows, backend.name() + ": " + a.query());
            }
        }
    }

    @SafeVarargs
    private static List<List<Object>> rows(List<Object>... rows) {
        return List.of(rows);
    }

    /** Cells as the expected rows spell them: a number by its value, a whole one a long and any other a double. */
    private static List<Object> row(Object... cells) {
        List<Object> r = new ArrayList<>(cells.length);
        for (Object c : cells) {
            if (c instanceof Number n) {
                BigDecimal d = new BigDecimal(n.toString()).stripTrailingZeros();
                r.add(d.scale() <= 0 ? (Object) d.longValueExact() : (Object) d.doubleValue());
            } else {
                r.add(c);
            }
        }
        return r;
    }
}
