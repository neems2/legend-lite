// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.TestBackends;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;

/** {@link ListsOfReducers}' shapes on H2, which writes no list reduction: each list that holds a reducer's value
 *  refused by name, as on every database; the way round refused by name where it reduces a list, and answered where it
 *  is a membership in a literal list; what reads no list answered. */
class ListsOfReducersH2Test {

    @Test
    void checked() throws Exception {
        Map<String, String> refused = new HashMap<>();
        for (ListsOfReducers.Answered a : ListsOfReducers.WAY_ROUND) {
            if (a != ListsOfReducers.MEMBERSHIP) {
                refused.put(a.query(), ListsOfReducers.NO_LIST_ENCODING);
            }
        }
        ListsOfReducers.checked(TestBackends.of(DatabaseType.H2), refused);
    }
}
