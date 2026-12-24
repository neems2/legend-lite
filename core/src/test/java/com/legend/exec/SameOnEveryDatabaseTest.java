// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.TestBackends;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@link SameOnEveryDatabase} asked of the databases that run in this process: DuckDB through ADBC, H2 through JDBC. */
final class SameOnEveryDatabaseTest {

    /** Its overflow, and every digit of a long Float where the others write its shortest ones. */
    @Test
    void duckDbAnswersAsEveryDatabase() throws Exception {
        String longFloat = String.valueOf(SameOnEveryDatabase.ANSWERS.get(SameOnEveryDatabase.LONG_FLOAT))
                .replace("\"T\":\"-1" + "0".repeat(300),
                        "\"T\":\"-1000000000000000052532413974404335021972656250" + "0".repeat(255));
        try (Sessions.Session s = TestBackends.of(DatabaseType.DuckDB).openSession()) {
            SameOnEveryDatabase.ask(new SameOnEveryDatabase.On("type: DuckDB; specification: DuckDB { }; auth: Test;",
                    Map.of("BIT", "BOOLEAN"), false, Map.of(SameOnEveryDatabase.LONG_FLOAT, longFloat,
                            SameOnEveryDatabase.PAST_ITS_TYPE,
                            "failed: Out of Range Error: Overflow in multiplication of INT32")), s);
        }
    }

    /** Its overflow; an average of 12 digits; a Decimal times a Float computed in decimals; a text's length in UTF-16
     *  units (the register's S439). */
    @Test
    void h2AnswersAsEveryDatabase() throws Exception {
        Map<String, String> otherwise = new HashMap<>();
        SameOnEveryDatabase.ANSWERS.forEach((query, answer) -> {
            String its = answer.replace("\"A\":4.666666666666667", "\"A\":4.66666666667")
                    .replace("\"V\":123.45670000000001", "\"V\":123.4567")
                    .replace("\"NAME\":\"é😀\",\"L\":2", "\"NAME\":\"é😀\",\"L\":3");
            if (!its.equals(answer)) {
                otherwise.put(query, its);
            }
        });
        otherwise.put(SameOnEveryDatabase.PAST_ITS_TYPE, "failed: Numeric value out of range");
        try (Sessions.Session s = TestBackends.of(DatabaseType.H2).openSession()) {
            SameOnEveryDatabase.ask(new SameOnEveryDatabase.On("type: H2; specification: LocalH2 { }; auth: Test;",
                    Map.of("BIT", "BOOLEAN", "DOUBLE", "DOUBLE PRECISION"), true, otherwise), s);
        }
    }
}
