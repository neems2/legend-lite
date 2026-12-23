// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.TestBackends;
import org.junit.jupiter.api.Test;

/**
 * {@link ListsOfReducers}' shapes on Postgres 16 (the embedded server), where a list reduction is a query over
 * {@code unnest((SELECT ARRAY[...]))}: each list that holds a reducer's value refused by name, as on every database,
 * where before the user's rulings (2026-12-19, "option A", a literal; 2026-12-20, "Yes go ahead with the broad rule for
 * 362", a list however it is built) a count of the rows or a window in such a list was computed over that query's one
 * row, a wrong answer with no warning (PR #362's fourth audit, M1, and its fifth, M2); the way round and what reads no
 * list answered. In {@code //core:window_read_through_a_list_postgres_test}, beside the same rule's other side: it
 * needs the embedded Postgres in its runfiles.
 */
class ListsOfReducersPostgresTest {

    @Test
    void checked() throws Exception {
        ListsOfReducers.checked(TestBackends.of(DatabaseType.Postgres), java.util.Map.of());
    }
}
