// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.sql.SqlQuery;

/**
 * While a statement can be written two ways, from its {@link Plan} and by the fold rules the plan replaces, the test
 * lanes write every planned statement both ways and require one statement of the two. One statement is one text on
 * every database, so a plan that passes changes no answer. The plan compared is the plan as it was made of the query:
 * a tuning pass ({@link Plan#tuned}) changes the statement on purpose and has tests of its own. The product writes a
 * planned statement once.
 */
final class BothRoads {

    /** Set for every test lane; unset in the product. */
    static final boolean COMPARED = Boolean.getBoolean("legend.plan.bothroads");

    private static final int SHOWN = 400;

    private BothRoads() {
    }

    /** Refuses a statement its plan and the fold rules write differently, or after which they left different names. */
    static void same(SqlQuery planned, SqlQuery folded, boolean sameNames) {
        if (planned.equals(folded) && sameNames) {
            return;
        }
        String p = planned.toString();
        String f = folded.toString();
        int at = 0;
        while (at < p.length() && at < f.length() && p.charAt(at) == f.charAt(at)) {
            at++;
        }
        int from = Math.max(0, at - SHOWN / 4);
        throw new IllegalStateException("a statement's plan and the fold rules do not write it alike"
                + (planned.equals(folded) ? ": the same statement, but the names taken after it differ" : "")
                + "\n  from the plan:  ..." + p.substring(from, Math.min(p.length(), from + SHOWN))
                + "\n  by the folds:   ..." + f.substring(from, Math.min(f.length(), from + SHOWN)));
    }
}
