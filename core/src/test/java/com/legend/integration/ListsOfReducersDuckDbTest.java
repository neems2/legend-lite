// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.TestBackends;
import org.junit.jupiter.api.Test;

import java.util.Map;

/** {@link ListsOfReducers}' shapes on DuckDB, whose list operations are functions: each list that holds a reducer's
 *  value refused by name, as on every database (it answered each before the rulings); the way round and what reads no
 *  list answered. */
class ListsOfReducersDuckDbTest {

    @Test
    void checked() throws Exception {
        ListsOfReducers.checked(TestBackends.of(DatabaseType.DuckDB), Map.of());
    }
}
