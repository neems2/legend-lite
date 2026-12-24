// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.exec.Sessions;
import com.legend.testbackend.StorelessRuntime;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** A window's column extends a sorted relation's rows in their order, as any column does. */
@ExtendWith(LaneFloor.class)
class WindowKeepsTheOrderIntegrationTest {

    private static final String SORTED = "|#TDS\n  id:Integer, s:String, v:Integer\n  1, A, 1\n  2, B, 2\n  3, A, 3\n"
            + "  4, B, 4\n  5, A, 5\n  6, B, 6\n#";

    @Test
    @DisplayName("over a limit, and over a window's column")
    void keepsTheOrder() {
        String windowed = "->extend(over(~s), ~w: {p,w,r|$r.v}:y|$y->min())->sort(~id->descending())";
        for (var asked : List.of(
                List.of("->sort(~id->descending())->limit(4)->extend(over(~s), ~t: {p,w,r|$r.v}:y|$y->sum())->select(~[id, t])",
                        "[[6, 10], [5, 8], [4, 10], [3, 8]]"),
                List.of("->sort(~id->descending())->limit(4)->extend(~t: r|$r.v:y|$y->sum())->select(~[id, t])",
                        "[[6, 18], [5, 18], [4, 18], [3, 18]]"),
                List.of(windowed + "->extend(over(~s), ~t: {p,w,r|$r.w}:y|$y->sum())->select(~[id, t])",
                        "[[6, 6], [5, 3], [4, 6], [3, 3], [2, 6], [1, 3]]"),
                List.of(windowed + "->extend(~t: r|$r.w:y|$y->sum())->select(~[id, t])",
                        "[[6, 9], [5, 9], [4, 9], [3, 9], [2, 9], [1, 9]]"))) {
            assertEquals(asked.get(1), rows(asked.get(0)), asked.get(0));
        }
    }

    @Test
    @DisplayName("over a sort column renamed since, under a window's column and a plain one")
    void aRenamedSortColumn() {
        String renamed = "->sort(~id->descending())->rename(~id, ~k)";
        String window = "->extend(over(~s), ~t: {p,w,r|$r.v}:y|$y->sum())";
        for (var asked : List.of(
                List.of(renamed + "->limit(4)" + window + "->select(~[k, t])", "[[6, 10], [5, 8], [4, 10], [3, 8]]"),
                List.of(renamed + window + "->extend(over(~s), ~u: {p,w,r|$r.t}:y|$y->sum())->select(~[k, u])",
                        "[[6, 36], [5, 27], [4, 36], [3, 27], [2, 36], [1, 27]]"),
                List.of(renamed + "->limit(4)->extend(~z: r|$r.v + 1)->select(~[k, z])",
                        "[[6, 7], [5, 6], [4, 5], [3, 4]]"))) {
            assertEquals(asked.get(1), rows(asked.get(0)), asked.get(0));
        }
    }

    @Test
    @DisplayName("a sort column dropped, and its name given to another: the order stays the first column's")
    void aNameTakenByAnotherColumn() {
        String taken = "->sort(~id->descending())->select(~[s, v])->extend(~id: r|0 - $r.v)";
        for (var asked : List.of(
                List.of(taken + "->limit(4)", "[[B, 6, -6], [A, 5, -5], [B, 4, -4], [A, 3, -3]]"),
                List.of(taken + "->limit(4)->extend(~t: r|1:y|$y->sum())",
                        "[[B, 6, -6, 4], [A, 5, -5, 4], [B, 4, -4, 4], [A, 3, -3, 4]]"),
                List.of(taken + "->limit(4)->extend(~z: r|$r.v + 1)",
                        "[[B, 6, -6, 7], [A, 5, -5, 6], [B, 4, -4, 5], [A, 3, -3, 4]]"))) {
            assertEquals(asked.get(1), rows(asked.get(0)), asked.get(0));
        }
    }

    @Test
    @DisplayName("a sort column shown since as its text, or as another value: the order stays the number's")
    void aNameShowingAnotherValue() {
        String text = "->sort(~id->descending())->project(~[id: x|$x.id->toString(), s: x|$x.s, v: x|$x.v])->limit(4)";
        String negated = "->limit(6)->sort([~id->descending(), ~v->ascending()])->project(~[id: x|0 - $x.id, s: x|$x.s])"
                + "->rename(~id, ~k)";
        for (var asked : List.of(
                List.of(text, "[[12, B, 12], [11, A, 11], [10, B, 10], [9, A, 9]]"),
                List.of(text + "->extend(~t: r|1:y|$y->sum())",
                        "[[12, B, 12, 4], [11, A, 11, 4], [10, B, 10, 4], [9, A, 9, 4]]"),
                List.of(negated, "[[-12, B], [-11, A], [-10, B], [-9, A], [-8, A]]"),
                List.of(negated + "->limit(4)", "[[-12, B], [-11, A], [-10, B], [-9, A]]"))) {
            assertEquals(asked.get(1), rows(ACROSS_TEN, asked.get(0)), asked.get(0));
        }
    }

    @Test
    @DisplayName("two sort columns dropped past a limit, and the first one's name given to another column")
    void theStatementsOwnOrder() {
        String sorted = "->extend(~w: r|10 - $r.id)->sort([~id->descending(), ~v->ascending()])";
        String renamed = "->select(~[s, w, t])->extend(~id: r|$r.w)";
        for (var asked : List.of(
                List.of(sorted + "->limit(4)->extend(~t: r|1:y|$y->sum())" + renamed,
                        "[[B, -2, 4, -2], [A, -1, 4, -1], [B, 0, 4, 0], [A, 1, 4, 1]]"),
                List.of(sorted + "->limit(4)->extend(~t: r|$r.v + 1)" + renamed,
                        "[[B, -2, 13, -2], [A, -1, 12, -1], [B, 0, 11, 0], [A, 1, 10, 1]]"),
                List.of(sorted + "->select(~[s, w])->extend(~id: r|$r.w)",
                        "[[B, -2, -2], [A, -1, -1], [B, 0, 0], [A, 1, 1], [A, 2, 2]]"))) {
            assertEquals(asked.get(1), rows(ACROSS_TEN, asked.get(0)), asked.get(0));
        }
    }

    // ids that sort one way as numbers and another as text
    private static final String ACROSS_TEN = "|#TDS\n  id:Integer, s:String, v:Integer\n  8, A, 8\n  9, A, 9\n  10, B, 10\n"
            + "  11, A, 11\n  12, B, 12\n#";

    private static String rows(String query) {
        return rows(SORTED, query);
    }

    private static String rows(String relation, String query) {
        var backend = LaneFloor.backend();
        try (Sessions.Session connection = backend.openSession()) {
            return Lean.run(backend.withStorelessRuntime(""), relation + query, StorelessRuntime.RUNTIME, connection).rows()
                    .toString();
        }
    }
}
