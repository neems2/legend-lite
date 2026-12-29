// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.exec.Sessions;
import com.legend.model.ConnectionDefinition.DatabaseType;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlExpr;
import com.legend.sql.SqlFn;
import com.legend.sql.SqlSelect;
import com.legend.sql.SqlSource;
import com.legend.sql.SqlType;
import com.legend.testbackend.Fixture;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * {@link SqlFn#MD5}, {@link SqlFn#SHA1} and {@link SqlFn#SHA256} on the in-process databases (2026-10-16, the dialect
 * program's Phase 3): a string's digest in lower-case hex, the same on H2 (its {@code HASH}, which has no
 * {@code md5}/{@code sha1}/{@code sha256}) as on DuckDB, and as Java computes it.
 */
class DigestTest {

    private static final Map<SqlFn, String> ALGORITHMS = Map.of(SqlFn.MD5, "MD5", SqlFn.SHA1, "SHA-1", SqlFn.SHA256, "SHA-256");
    private static final Map<DatabaseType, SqlDialect> DATABASES = Map.of(DatabaseType.DuckDB, new DuckDb(), DatabaseType.H2, new H2(),
            DatabaseType.SQLite, new SQLite());

    private static SqlSelect digest(SqlFn fn, String s) {
        return SqlSelect.starOf(new SqlSource.Dual()).withProjections(List.of(new SqlSelect.Projection(
                SqlExpr.Call.of(fn, new SqlExpr.StringLit(s)), "v", null)));
    }

    @Test
    void theInProcessDatabasesDigestAsJavaDoes() throws Exception {
        for (var db : DATABASES.entrySet()) {
            try (Sessions.Session c = com.legend.testbackend.TestBackends.bare(db.getKey()); Fixture st = Fixture.on(c)) {
                for (var a : ALGORITHMS.entrySet()) {
                    for (String s : List.of("Scott", "Firm X", "é ü")) {
                        assertEquals(java(a.getValue(), s), one(st, db.getValue().render(digest(a.getKey(), s))),
                                db.getKey() + " " + a.getKey() + " " + s);
                    }
                }
            }
        }
    }

    /** A NULL's digest is NULL on each (the PR audit of 2026-10-16). */
    @Test
    void aNullsDigestIsNull() throws Exception {
        for (var db : DATABASES.entrySet()) {
            try (Sessions.Session c = com.legend.testbackend.TestBackends.bare(db.getKey()); Fixture st = Fixture.on(c)) {
                for (SqlFn fn : List.of(SqlFn.MD5, SqlFn.SHA1, SqlFn.SHA256)) {
                    SqlSelect q = SqlSelect.starOf(new SqlSource.Dual()).withProjections(List.of(new SqlSelect.Projection(SqlExpr.Call.of(
                            SqlFn.COALESCE, SqlExpr.Call.of(fn, new SqlExpr.NullLit()), new SqlExpr.StringLit("none")), "v", null)));
                    assertEquals("none", one(st, db.getValue().render(q)), db.getKey() + " " + fn);
                }
            }
        }
    }

    /** Each row's own text, of lengths up to three of the 64-byte blocks a digest is worked out in. */
    @Test
    void eachRowsOwnTextIsDigested() throws Exception {
        List<String> texts = IntStream.range(0, 180).mapToObj(n -> "x".repeat(n) + (n % 2 == 0 ? "" : "é")).toList();
        OutputCol text = new OutputCol("t", SqlType.Scalar.VARCHAR, false, OutputCol.Origin.DERIVED);
        SqlExpr own = SqlExpr.Column.of("r", text);
        SqlSource rows = new SqlSource.Values(texts.stream().map(t -> List.<SqlExpr>of(new SqlExpr.StringLit(t))).toList(), List.of("t"), "r",
                List.of(text));
        for (var a : ALGORITHMS.entrySet()) {
            Map<String, Object> want = new HashMap<>();
            for (String t : texts) {
                want.put(t, java(a.getValue(), t));
            }
            SqlSelect digests = SqlSelect.starOf(rows).withProjections(List.of(new SqlSelect.Projection(own, "t", null),
                    new SqlSelect.Projection(SqlExpr.Call.of(a.getKey(), own), "v", null)));
            for (var db : DATABASES.entrySet()) {
                Map<String, Object> said = new HashMap<>();
                try (Sessions.Session c = com.legend.testbackend.TestBackends.bare(db.getKey()); Fixture st = Fixture.on(c);
                        Fixture.Read read = st.read(db.getValue().render(digests))) {
                    while (read.next()) {
                        said.put((String) read.value(1), read.value(2));
                    }
                }
                assertEquals(want, said, db.getKey() + " " + a.getKey());
            }
        }
    }

    private static String java(String algorithm, String s) throws Exception {
        byte[] d = java.security.MessageDigest.getInstance(algorithm).digest(
                s.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        return java.util.HexFormat.of().formatHex(d);
    }

    private static Object one(Fixture st, String sql) throws Exception {
        try (Fixture.Read rs = st.read(sql)) {
            assertTrue(rs.next(), sql);
            return rs.value(1);
        }
    }
}
