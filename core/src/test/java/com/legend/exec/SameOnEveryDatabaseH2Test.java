// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.result.Batch;
import com.legend.testbackend.TestBackends;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** {@link SameOnEveryDatabase} asked of H2, through its JDBC driver. */
final class SameOnEveryDatabaseH2Test {

    private static final String CONNECTION = "type: H2; specification: LocalH2 { }; auth: Test;";

    private static final Map<String, String> TYPES = Map.of("BIT", "BOOLEAN", "DOUBLE", "DOUBLE PRECISION");

    /** Its overflow; an average of 12 digits; a Decimal times a Float computed in decimals; a text's length in UTF-16
     *  units (the register's S439); and a map, which lite's SQL writes with a function H2 has not. */
    @Test
    void itAnswersAsEveryDatabase() throws Exception {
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
        otherwise.put(SameOnEveryDatabase.MAP, "failed: Function \"MAP_FROM_ENTRIES\" not found");
        try (Sessions.Session s = TestBackends.of(DatabaseType.H2).openSession()) {
            SameOnEveryDatabase.ask(new SameOnEveryDatabase.On(CONNECTION, TYPES, otherwise), s);
        }
    }

    /** Every TIMESTAMP is in microseconds; a type H2 names otherwise has no unit. */
    @Test
    void itsTimestampsAreMicroseconds() {
        assertEquals(Batch.Unit.MICROSECOND, H2Connector.INSTANCE.timestampUnit("TIMESTAMP"));
        assertNull(H2Connector.INSTANCE.timestampUnit("TIMESTAMP WITH TIME ZONE"));
    }

    /** A timestamp written in the query, which H2 types {@code TIMESTAMP(9)}: Arrow holds one past 2262 and the time
     *  now, and refuses a digit finer than a microsecond, which the rows' text keeps. */
    @Test
    void aFinerDigitIsRefusedAsArrowAndNeverCut() throws Exception {
        try (Sessions.Session s = TestBackends.of(DatabaseType.H2).openSession()) {
            assertEquals("ID Integer BIGINT Long, T DateTime TIMESTAMP MICROSECOND DateWithSubsecond"
                    + " [{\"ID\":1,\"T\":\"9999-12-31T00:00:00.000000000Z\"}]", written(s, "%9999-12-31T00:00:00"));
            assertEquals("ID Integer BIGINT Long, T DateTime TIMESTAMP MICROSECOND DateWithSubsecond"
                    + " [{\"ID\":1,\"T\":\"2024-01-02T03:04:05.123456789Z\"}] [no Arrow: column 'T':"
                    + " 2024-01-02T03:04:05.123456789 is no whole count of the microseconds its database answers the"
                    + " column in]", written(s, "%2024-01-02T03:04:05.123456789"));
            String now = written(s, "now()");
            assertFalse(now.contains("no Arrow"), now);
        }
    }

    private static String written(Sessions.Session s, String timestamp) throws Exception {
        return SameOnEveryDatabase.answered(new SameOnEveryDatabase.On(CONNECTION, TYPES, Map.of()), s,
                "->filter(r|$r.ID == 1)->select(~[ID])->extend(~T: r|" + timestamp + ")");
    }
}
