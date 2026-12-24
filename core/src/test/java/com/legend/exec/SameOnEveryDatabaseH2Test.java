// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.result.Batch;
import com.legend.testbackend.TestBackends;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@link SameOnEveryDatabase} asked of H2, through its JDBC driver. */
final class SameOnEveryDatabaseH2Test {

    /** Its overflow; an average of 12 digits; a Decimal times a Float computed in decimals; a text's length in UTF-16
     *  units (the register's S439); a map, which lite's SQL writes with a function H2 has not; and nanoseconds where
     *  H2 types a timestamp {@code TIMESTAMP(9)}: one written in the query, one adjusted. */
    @Test
    void itAnswersAsEveryDatabase() throws Exception {
        Map<String, String> otherwise = new HashMap<>();
        SameOnEveryDatabase.ANSWERS.forEach((query, answer) -> {
            String its = answer.replace("\"A\":4.666666666666667", "\"A\":4.66666666667")
                    .replace("\"V\":123.45670000000001", "\"V\":123.4567")
                    .replace("\"NAME\":\"é😀\",\"L\":2", "\"NAME\":\"é😀\",\"L\":3")
                    .replace("LATER Date TIMESTAMP MICROSECOND", "LATER Date TIMESTAMP NANOSECOND");
            if (!its.equals(answer)) {
                otherwise.put(query, its);
            }
        });
        otherwise.put(SameOnEveryDatabase.LITERALS, SameOnEveryDatabase.ANSWERS.get(SameOnEveryDatabase.LITERALS)
                .replace("TIMESTAMP MICROSECOND", "TIMESTAMP NANOSECOND"));
        otherwise.put(SameOnEveryDatabase.PAST_ITS_TYPE, "failed: Numeric value out of range");
        otherwise.put(SameOnEveryDatabase.MAP, "failed: Function \"MAP_FROM_ENTRIES\" not found");
        try (Sessions.Session s = TestBackends.of(DatabaseType.H2).openSession()) {
            SameOnEveryDatabase.ask(new SameOnEveryDatabase.On("type: H2; specification: LocalH2 { }; auth: Test;",
                    Map.of("BIT", "BOOLEAN", "DOUBLE", "DOUBLE PRECISION"), otherwise), s);
        }
    }

    /** A timestamp's unit follows the digits H2 declares for its column; a type it names otherwise has none. */
    @Test
    void aTimestampsUnitIsTheOneItsDigitsNeed() {
        assertEquals(Batch.Unit.MICROSECOND, H2Connector.INSTANCE.timestampUnit("TIMESTAMP", 0));
        assertEquals(Batch.Unit.MICROSECOND, H2Connector.INSTANCE.timestampUnit("TIMESTAMP", 6));
        assertEquals(Batch.Unit.NANOSECOND, H2Connector.INSTANCE.timestampUnit("TIMESTAMP", 7));
        assertEquals(Batch.Unit.NANOSECOND, H2Connector.INSTANCE.timestampUnit("TIMESTAMP", 9));
        assertNull(H2Connector.INSTANCE.timestampUnit("TIMESTAMP WITH TIME ZONE", 6));
    }
}
