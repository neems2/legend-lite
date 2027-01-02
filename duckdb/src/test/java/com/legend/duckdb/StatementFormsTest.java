// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.duckdb;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import com.legend.duckdb.check.StatementForms;
import com.legend.duckdb.check.StatementForms.Checked;
import com.legend.duckdb.check.StatementForms.Need;
import java.util.List;
import org.junit.jupiter.api.Test;

/**
 * The closed list of statement forms sent for a person on a DuckDB that several people share: what each form leaves
 * to be checked, by the statements that a deploy and a load of lite's send, and by texts that are almost one.
 */
class StatementFormsTest {

    private static final String CATALOG = "\"w05 at 127.0.0.1:39611\"";

    private static Checked one(String sql) {
        assertEquals(List.of(sql), StatementForms.statements(sql), sql);
        return StatementForms.of(sql);
    }

    /** What is left to check of each statement of {@code sql}, a text of several. */
    private static List<Checked> each(String sql) {
        return StatementForms.statements(sql).stream().map(StatementForms::of).toList();
    }

    private static void head(String sql, Need need) {
        assertEquals(new Checked(null, false, need), one(sql), sql);
    }

    /** In no form of the list: all of it is checked as a query, which refuses what is none. */
    private static void asAQuery(String sql) {
        assertEquals(new Checked(sql, false, null), one(sql), sql);
    }

    private static Need schema(String catalog, String schema) {
        return new Need("CREATE", catalog, schema, "");
    }

    @Test
    void aQueryIsCheckedWhole() {
        asAQuery("SELECT t0.ID AS ID FROM desk__Book.ids AS t0");
        asAQuery("FROM query(getvariable('legend_lite_asks'))");
    }

    @Test
    void aSessionsSettingAndItsVariablesNeedNothing() {
        head("SET TimeZone='UTC'", null);
        assertEquals(new Checked("SELECT max(b) FROM t", false, null), one("SET VARIABLE lite_asked_3 = (SELECT max(b) FROM t)"));
        assertEquals(new Checked("SELECT count(*) FROM read_csv(?, header = false)", false, null),
                one("SET VARIABLE lite_lines = (SELECT count(*) FROM read_csv(?, header = false))"));
        assertEquals(new Checked("SELECT (SELECT list(x) FROM duckdb_views())", false, null),
                one("SET VARIABLE legend_lite_before = (SELECT list(x) FROM duckdb_views())"));
        assertEquals(new Checked("SELECT CASE WHEN EXISTS (SELECT 1 FROM duckdb_tables()) THEN 'SELECT 1' ELSE 'SELECT NULL' END",
                false, null), one("SET VARIABLE legend_lite_asks = CASE WHEN EXISTS (SELECT 1 FROM duckdb_tables()) THEN 'SELECT 1'"
                        + " ELSE 'SELECT NULL' END"));
    }

    /** Who is asking is a variable of the connection's too, and no statement of a person's sets it. */
    @Test
    void noFormSetsWhoIsAsking() {
        asAQuery("SET VARIABLE lite_who_asks = 'carol'");
        asAQuery("SET VARIABLE other = 1");
        asAQuery("CREATE OR REPLACE TEMPORARY MACRO current_user() AS 'carol'");
    }

    @Test
    void theSessionsScratchNeedsNothing() {
        head("CREATE OR REPLACE TEMPORARY TABLE __made(ID BIGINT, DESK VARCHAR(8), LAKE_IN_ID BIGINT NOT NULL);", null);
        head("Create Temporary Table __landed_1(ID BIGINT NULL, DESK VARCHAR(8) NULL);", null);
        head("Drop table if exists __made;", null);
        head("Drop table if exists __batch;", null);
        assertEquals(new Checked("SELECT l.batch_id + 1 AS batch_id FROM a.b.c AS l", false, null),
                one("CREATE TEMPORARY TABLE __batch AS SELECT l.batch_id + 1 AS batch_id FROM a.b.c AS l"));
        assertEquals(new Checked("SELECT \"ID\" FROM read_csv(?, header = true)", false, null),
                one("INSERT INTO __landed_1 SELECT \"ID\" FROM read_csv(?, header = true)"));
        head("Create Temporary Table __read(INGEST VARCHAR NOT NULL, BATCH_ID BIGINT NOT NULL, PRIMARY KEY(INGEST));", null);
        assertEquals(new Checked("SELECT 'desk::Trades' AS ingest, 0 AS batch_id", false, null),
                one("INSERT INTO __read (ingest, batch_id) SELECT 'desk::Trades' AS ingest, 0 AS batch_id"));
        assertEquals(new Checked("SELECT t0.DESK FROM a.b.c AS t0", false, null),
                one("CREATE TEMPORARY TABLE __rows AS SELECT t0.DESK FROM a.b.c AS t0"));
        // what a load's files did not say: the columns that were not read, and the files that mark no row deleted
        head("Create Temporary Table __landed_1_unread(NAME VARCHAR NULL, PLACE INTEGER NULL, I INTEGER NULL);", null);
        assertEquals(new Checked("WITH s AS (SELECT name FROM parquet_schema(?)) SELECT name, 1, 0 FROM s", false, null),
                one("INSERT INTO __landed_1_unread WITH s AS (SELECT name FROM parquet_schema(?)) SELECT name, 1, 0 FROM s"));
        assertEquals(new Checked("SELECT 'GONE', 1, 0 FROM read_csv(?, header = false)", false, null),
                one("INSERT INTO __landed_1_unmarked SELECT 'GONE', 1, 0 FROM read_csv(?, header = false)"));
        head("Drop table if exists __landed_1_unmarked;", null);
        // a temporary table of any other name, or with more than columns, is no scratch of lite's
        asAQuery("CREATE TEMPORARY TABLE mine(ID BIGINT)");
        asAQuery("Create Temporary Table __landed_1_other(NAME VARCHAR NULL);");
        asAQuery("CREATE OR REPLACE TEMPORARY TABLE __made(ID BIGINT DEFAULT nextval('s'))");
        // and a lasting table is dropped by whoever may make things in its schema
        head("Drop table if exists desk.trades;", schema("", "desk"));
    }

    @Test
    void whatIsMadeNeedsTheRightToMakeThingsInItsSchema() {
        head("Create Schema if not exists " + CATALOG + ".\"desk\";", schema("w05 at 127.0.0.1:39611", "desk"));
        head("Create Schema if not exists desk__Book;", schema("", "desk__book"));
        head("CREATE TABLE IF NOT EXISTS " + CATALOG + ".\"desk\".\"trades\"(ID BIGINT, DESK VARCHAR(8), LAKE_IN_ID BIGINT NOT"
                + " NULL) WITH ('format-version' = '2');", schema("w05 at 127.0.0.1:39611", "desk"));
        head("ALTER TABLE " + CATALOG + ".\"desk\".\"trades\" ADD COLUMN IF NOT EXISTS PX DECIMAL(38, 19)",
                schema("w05 at 127.0.0.1:39611", "desk"));
        head("COMMENT ON VIEW desk__Book.ids IS '(access point desk::Book.ids; it''s deployed by legend-lite)'",
                schema("", "desk__book"));
        head("COMMENT ON MACRO TABLE desk__Book.within IS 'x'", schema("", "desk__book"));
        head("DROP VIEW desk__Book.fewer", schema("", "desk__book"));
        head("DROP MACRO TABLE desk__Book.fewer_called", schema("", "desk__book"));
        // a view's read and a function's are kept, and run later for whoever reads them
        assertEquals(new Checked("SELECT t0.ID AS ID FROM a.b.c AS t0", false, schema("", "desk__book"), true),
                one("CREATE OR REPLACE VIEW desk__Book.ids (ID) AS SELECT t0.ID AS ID FROM a.b.c AS t0"));
        assertEquals(new Checked("SELECT * FROM (SELECT 1 WHERE desks IS NOT NULL)", false, schema("", "desk__book"), true),
                one("CREATE OR REPLACE MACRO desk__Book.within(desks) AS TABLE SELECT * FROM (SELECT 1 WHERE desks IS NOT NULL)"));
        // a column that computes, a table made from a read, and a comment that ends early are none of these
        asAQuery("CREATE TABLE IF NOT EXISTS a.b(ID BIGINT DEFAULT (secret()))");
        asAQuery("CREATE TABLE IF NOT EXISTS a.b AS SELECT * FROM secret");
        asAQuery("COMMENT ON VIEW a.b IS 'x'; DROP TABLE a.c; --'");
        // nothing that lasts takes the name of one of the session's own tables, which a statement reads by it alone
        asAQuery("CREATE TABLE IF NOT EXISTS main.__made(ID BIGINT)");
        asAQuery("CREATE OR REPLACE VIEW main.__batch (ID) AS SELECT 1 AS ID");
        // nor has a function a name of DuckDB's own where a bare name would find it first
        asAQuery("CREATE OR REPLACE MACRO main.query(a) AS TABLE SELECT 1 AS x");
        asAQuery("CREATE OR REPLACE MACRO range(a) AS TABLE SELECT 1 AS x");
        assertEquals(new Checked("SELECT 1 AS x", false, schema("", "desk__book"), true),
                one("CREATE OR REPLACE MACRO desk__Book.query(a) AS TABLE SELECT 1 AS x"));
        asAQuery("CREATE TABLE IF NOT EXISTS main.__landed_2_unread(ID BIGINT)");
        asAQuery("CREATE TABLE IF NOT EXISTS desk.lite_not_read(ID BIGINT)");
    }

    @Test
    void rowsAddedAndChangedNeedTheRightOnTheirTable() {
        Need adds = new Need("INSERT", "w05 at 127.0.0.1:39611", "desk", "trades");
        assertEquals(new Checked("SELECT s.\"ID\" AS ID FROM __landed_1 AS s CROSS JOIN __batch AS b;", false, adds),
                one("INSERT INTO " + CATALOG + ".\"desk\".\"trades\" (ID, DESK) SELECT s.\"ID\" AS ID FROM __landed_1 AS s CROSS JOIN"
                        + " __batch AS b;"));
        head("SELECT * FROM iceberg_rewrite_data_files('" + CATALOG + ".\"desk\".\"trades\"', min_input_files => 20)", adds);
        String lock = CATALOG + ".\"desk\".\"batch_lock\"";
        assertEquals(new Checked("SELECT batch_id = l.batch_id + 1 FROM " + lock + " AS l WHERE l.ingest = 'desk::Trades' AND"
                + " EXISTS (SELECT 1 AS one FROM __batch AS b WHERE b.batch_id > 0)", false,
                new Need("UPDATE", "w05 at 127.0.0.1:39611", "desk", "batch_lock")),
                one("UPDATE " + lock + " AS l SET batch_id = l.batch_id + 1 WHERE l.ingest = 'desk::Trades' AND EXISTS (SELECT 1"
                        + " AS one FROM __batch AS b WHERE b.batch_id > 0);"));
    }

    /** An UPDATE that takes rows from beside its table, or answers rows, is in no form. */
    @Test
    void anUpdateReadsOnlyInsideItsValuesAndItsCondition() {
        asAQuery("UPDATE a.b AS l SET x = s.y FROM secret AS s WHERE l.k = s.k");
        asAQuery("UPDATE a.b AS l SET x = 1 WHERE true RETURNING (SELECT y FROM secret)");
        asAQuery("UPDATE a.b AS l SET x = 1");
        asAQuery("UPDATE a.b AS l SET x = 1 WHERE true; DROP TABLE a.c");
    }

    @Test
    void aTextOfSeveralIsCheckedStatementByStatement() {
        Checked nothing = new Checked(null, false, null);
        assertEquals(List.of(nothing, new Checked(null, false, schema("a", "b")), new Checked(null, false, schema("a", "b")),
                nothing), each("BEGIN TRANSACTION; ALTER TABLE a.b.c ADD COLUMN IF NOT EXISTS ID BIGINT; ALTER TABLE a.b.d ADD"
                        + " COLUMN IF NOT EXISTS NAME VARCHAR(20); COMMIT;"));
        List<Checked> tried = each("BEGIN TRANSACTION; CREATE SCHEMA IF NOT EXISTS s; CREATE OR REPLACE VIEW s.v (ID)"
                + " AS SELECT 1 AS ID; COMMENT ON VIEW s.v IS 'a; b'; SET VARIABLE legend_lite_after = (SELECT 1); ROLLBACK");
        assertEquals(6, tried.size());
        assertEquals("SELECT 1 AS ID", tried.get(2).read());
        assertNull(tried.get(3).read());
        assertEquals("SELECT (SELECT 1)", tried.get(4).read());
        assertEquals(nothing, tried.get(5));
        // a statement hidden in one is checked as itself: here as a query, which it is not
        assertEquals(new Checked("ATTACH 'x' AS y", false, null), each("BEGIN TRANSACTION; DROP TABLE a.b.c; ATTACH 'x' AS y;"
                + " COMMIT").get(2));
        // and a text that does not begin as a transaction is one statement, whatever follows
        asAQuery("SELECT 1; DROP TABLE a.b.c");
    }
}
