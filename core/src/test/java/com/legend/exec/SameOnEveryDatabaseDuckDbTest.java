// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.TestBackends;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@link SameOnEveryDatabase} asked of DuckDB, through its ADBC driver. */
final class SameOnEveryDatabaseDuckDbTest {

    /** Its overflow; every digit of a long Float where the others write its shortest ones; a date-time in a variant
     *  with a space where they write a {@code T}. */
    @Test
    void itAnswersAsEveryDatabase() throws Exception {
        String longFloat = String.valueOf(SameOnEveryDatabase.ANSWERS.get(SameOnEveryDatabase.LONG_FLOAT))
                .replace("\"T\":\"-1" + "0".repeat(300),
                        "\"T\":\"-1000000000000000052532413974404335021972656250" + "0".repeat(255));
        try (Sessions.Session s = TestBackends.of(DatabaseType.DuckDB).openSession()) {
            SameOnEveryDatabase.ask(new SameOnEveryDatabase.On("type: DuckDB; specification: DuckDB { }; auth: Test;",
                    Map.of("BIT", "BOOLEAN"), Map.of(SameOnEveryDatabase.LONG_FLOAT, longFloat,
                            SameOnEveryDatabase.PAST_ITS_TYPE,
                            "failed: Out of Range Error: Overflow in multiplication of INT32",
                            SameOnEveryDatabase.WHEN, SameOnEveryDatabase.ANSWERS.get(SameOnEveryDatabase.WHEN)
                                    .replace("2024-02-29T12", "2024-02-29 12"))), s);
        }
    }
}
