// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.Fixture;
import com.legend.testbackend.TestBackends;
import com.legend.testbackend.TestSessions;
import org.junit.jupiter.api.Test;

import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.regex.MatchResult;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertEquals;

/** {@link HistoryLoads} on BigQuery ({@code BigQueryBackend}). */
class HistoryLoadsBigQueryTest extends HistoryLoadsOnAnAccount {

    /** {@inheritDoc} One in which a setting lasts from one statement to the next. */
    @Override
    Sessions.Session held() {
        return TestBackends.heldSystem(type());
    }

    @Override
    DatabaseType type() {
        return DatabaseType.BigQuery;
    }

    /** A load is in the part of the world its connection's dataset is in, where an ingest of no dataset group lands. The
     *  suite's own session is in another, so one that is in none asks. */
    @Test
    void aDatasetIsLoadedWhereItIs() throws Exception {
        Sessions.Session anywhere = TestBackends.of(type()).openSession();
        Fixture account = Fixture.on(anywhere, type());
        String own = OWN + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        account.execute("CREATE SCHEMA " + own + " OPTIONS (location = 'EU')");
        try {
            Project p = new Project(new Db(connection(own), null), "t::There", "[ T( ID: Varchar(3), N: BigInt ); ]");
            assertEquals(List.of("T,1,false,2,2,0,0"), p.load(null, "T", "ID,N\na,1\nb,2\n"));
            assertEquals(List.of(List.of("a", "1", "1"), List.of("b", "2", "1")), texts(anywhere, "SELECT ID, N, LAKE_IN_ID"
                    + " FROM " + own + ".T ORDER BY ID"));
        } finally {
            account.execute("DROP SCHEMA " + own + " CASCADE");
        }
    }

    /** {@inheritDoc} The tests spell its tables' names as they like. */
    @Override
    void make(String schema) {
        account().execute("CREATE SCHEMA " + schema + " OPTIONS (is_case_insensitive = TRUE)");
    }

    @Override
    String connection(String schema) {
        return """
                type: BigQuery;
                specification: BigQuery { projectId: '%s'; defaultDataset: '%s'; };
                auth: GCPApplicationDefaultCredentials;
                """.formatted(TestBackends.cloudAccounts().getProperty("bigquery.projectId"), schema);
    }

    @Override
    List<List<String>> schemas(String own) {
        return texts(held(), "SELECT schema_name FROM INFORMATION_SCHEMA.SCHEMATA WHERE STARTS_WITH(schema_name, '" + own
                + "')");
    }

    @Override
    String uses(String schema) {
        return "SET @@dataset_id = '" + schema + "'";
    }

    private static final Pattern ITS_OWN_WORDS = Pattern.compile("'[^']*'|\"([^\"]*)\"|\\bVARCHAR\\b|information_schema\\.tables"
            + "|current_schema\\(\\)");

    /** {@inheritDoc} A name goes between backquotes, and every change says which rows. */
    @Override
    String asked(String sql) {
        String asked = ITS_OWN_WORDS.matcher(sql).replaceAll((MatchResult m) -> switch (m.group()) {
            case "VARCHAR" -> "STRING";
            case "information_schema.tables" -> "`region-us`.INFORMATION_SCHEMA.TABLES";
            case "current_schema()" -> "@@dataset_id";
            default -> java.util.regex.Matcher.quoteReplacement(m.group(1) == null ? m.group() : "`" + m.group(1) + "`");
        });
        return asked.matches("(UPDATE|DELETE) .*") && !asked.contains(" WHERE ") ? asked + " WHERE TRUE" : asked;
    }

    /** {@inheritDoc} Its driver tells a statement's columns only once it has run. */
    @Override
    List<List<String>> texts(Sessions.Session session, String sql) {
        return TestSessions.refereeTexts(session, sql);
    }

    @Override
    String member(String column, String name) {
        return "COALESCE(JSON_VALUE(" + column + ", '$." + name + "'), TO_JSON_STRING(JSON_QUERY(" + column + ", '$." + name
                + "')))";
    }

    @Override
    Set<String> refused() {
        return Set.of("\uFEFFID,N\na,1\n", "ID,N\n\na,1\n", "ID,N\na,1,\n", "ID,N\na,1.0\n", "ID,N\n\"a\" ,1\n");
    }

    @Override
    boolean beingSent(long size) {
        return Thread.getAllStackTraces().values().stream().flatMap(Arrays::stream).anyMatch(at -> at.getClassName().equals(
                "com.legend.exec.BigQueryCells"));
    }
}
