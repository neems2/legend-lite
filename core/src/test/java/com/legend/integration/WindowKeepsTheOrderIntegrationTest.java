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

    private static String rows(String query) {
        var backend = LaneFloor.backend();
        try (Sessions.Session connection = backend.openSession()) {
            return Lean.run(backend.withStorelessRuntime(""), SORTED + query, StorelessRuntime.RUNTIME, connection).rows()
                    .toString();
        }
    }
}
