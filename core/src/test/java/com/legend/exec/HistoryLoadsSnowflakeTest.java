// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.testbackend.Fixture;
import com.legend.testbackend.TestBackends;

import java.io.File;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Properties;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link HistoryLoads} on Snowflake ({@code SnowflakeBackend}). */
class HistoryLoadsSnowflakeTest extends HistoryLoadsOnAnAccount {

    @Override
    DatabaseType type() {
        return DatabaseType.Snowflake;
    }

    @Override
    void make(String schema) {
        account().execute("CREATE SCHEMA " + schema);
    }

    @Override
    String connection(String schema) {
        Properties p = TestBackends.cloudAccounts();
        // the account's name, its region and its cloud
        Matcher address = Pattern.compile("//([^.]+)\\.([^.]+)\\.([^.]+)\\.snowflakecomputing\\.com/.*[?&]role=([^&]+)").matcher(
                p.getProperty("snowflake.url"));
        assertTrue(address.find(), "the account's address says its region, its cloud and a role");
        return """
                type: Snowflake;
                specification: Snowflake { name: '%s'; account: '%s'; warehouse: '%s'; region: '%s'; cloudType: '%s'; role: '%s'; };
                auth: SnowflakePublic { publicUserName: '%s'; privateKeyVaultReference: 'KEY'; passPhraseVaultReference: 'PHRASE'; };
                """.formatted(p.getProperty("snowflake.database"), address.group(1), p.getProperty("snowflake.warehouse"),
                address.group(2), address.group(3), address.group(4), p.getProperty("snowflake.property.user"));
    }

    @Override
    Map<String, String> environment() throws IOException {
        Properties p = TestBackends.cloudAccounts();
        return Map.of("KEY", Files.readString(Path.of(p.getProperty("snowflake.property.private_key_file"))), "PHRASE",
                p.getProperty("snowflake.property.private_key_file_pwd"));
    }

    /** {@inheritDoc} Its rows come as JSON, which the driver reads in any Java, and a time to the microsecond. */
    @Override
    Fixture account() {
        Fixture account = super.account();
        account.execute("ALTER SESSION SET JDBC_QUERY_RESULT_FORMAT = 'JSON', TIMESTAMP_NTZ_OUTPUT_FORMAT ="
                + " 'YYYY-MM-DD HH24:MI:SS.FF6'");
        return account;
    }

    @Override
    List<List<String>> schemas(String own) {
        return account().texts("SHOW TERSE SCHEMAS LIKE '" + own + "%' ->> SELECT \"name\" FROM $1");
    }

    @Override
    String uses(String schema) {
        return "USE SCHEMA " + schema;
    }

    @Override
    String member(String column, String name) {
        return column + ":" + name + "::VARCHAR";
    }

    @Override
    Set<String> refused() {
        return Set.of("ID,N\n\na,1\n", "ID,N\na,1,\n", "ID,N\na,1.0\n");
    }

    /** {@inheritDoc} The driver is handed a copy of it, whole, in the machine's temporary folder. */
    @Override
    boolean beingSent(long size) {
        File[] copies = new File(System.getProperty("java.io.tmpdir")).listFiles((folder, name) -> name.startsWith(
                "legend-load-"));
        return copies != null && Arrays.stream(copies).anyMatch(f -> f.length() == size);
    }
}
