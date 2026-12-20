// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.TestBackends;
import org.junit.jupiter.api.Test;

import java.util.Map;

/** {@link ListsOfReducers}' shapes on SQLite, whose list operations are correlated subqueries over
 *  {@code json_each}: each list that holds a reducer's value refused by name, as on every database; the way round, its
 *  total a column of the level below, and what reads no list answered. */
class ListsOfReducersSQLiteTest {

    @Test
    void checked() throws Exception {
        ListsOfReducers.checked(TestBackends.of(DatabaseType.SQLite), Map.of());
    }
}
