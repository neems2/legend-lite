// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.duckdb.check;

import com.legend.base.Nullable;
import com.legend.duckdb.DuckChunk;
import com.legend.duckdb.DuckConnection;
import com.legend.duckdb.DuckException;
import com.legend.duckdb.DuckResult;
import com.legend.duckdb.DuckStatement;

import java.util.List;

/**
 * THE RECORD OF WHO WAS GIVEN WHAT on a DuckDB that several people share
 * (docs/designs/2027-01-01-one-duckdb-for-several-people.md, "Entitlements"). DuckDB has no accounts, so its rights
 * are kept as a database keeps them: in a table, in a DuckDB file of its own beside the shared one, which every
 * connection to the shared database finds by one name. A row is one right given or taken, and rows are only added:
 * what an account holds is what the last change says for that account, that privilege and that thing. The database
 * itself writes the order of a change, its time and who made it, so no statement can say otherwise.
 */
public final class Entitlements {

    /** The name that every statement calls the record's database by. */
    public static final String DATABASE = "lite_entitlements";
    /** The schema of the record's one table. */
    public static final String SCHEMA = "main";
    /** The record's one table: a row is a change. */
    public static final String TABLE = "change";
    /** The columns that a change's statement gives, in the order it gives them; the database fills in the others. */
    public static final List<String> GIVEN = List.of("gives", "privilege", "account", "catalog", "schema", "name");

    /** The right to read a table or a view. */
    public static final String SELECT = "SELECT";
    /** The right to call a function. */
    public static final String EXECUTE = "EXECUTE";

    private static final String CHANGES = DATABASE + "." + SCHEMA + "." + TABLE;
    private static final String COUNTER = DATABASE + "." + SCHEMA + ".changed";

    private static final String ATTACH = "ATTACH IF NOT EXISTS ? AS " + DATABASE;
    private static final List<String> MADE = List.of(
            "CREATE SEQUENCE IF NOT EXISTS " + COUNTER,
            "CREATE TABLE IF NOT EXISTS " + CHANGES + " ("
                    + "n BIGINT NOT NULL DEFAULT nextval('" + COUNTER + "'), "
                    + "changed_at TIMESTAMPTZ NOT NULL DEFAULT now(), "
                    + "changed_by VARCHAR NOT NULL DEFAULT getvariable('" + ReaderCheck.WHO_ASKS + "'), "
                    + "gives BOOLEAN NOT NULL, privilege VARCHAR NOT NULL, account VARCHAR NOT NULL, "
                    + "catalog VARCHAR NOT NULL, schema VARCHAR NOT NULL, name VARCHAR NOT NULL)");

    /** What the last change says for an account, a privilege and a thing: one row, its value null where there is no
     *  change. A thing of the shared database's own file is kept with no catalog, whether or not a statement names
     *  the file. */
    private static final String HELD = "SELECT arg_max(gives, n) FROM " + CHANGES + " WHERE account = ? AND privilege = ?"
            + " AND CASE WHEN catalog = lower(current_database()) THEN '' ELSE catalog END"
            + " = CASE WHEN ? = lower(current_database()) THEN '' ELSE ? END AND schema = ? AND name = ?";

    private Entitlements() {
    }

    /** The record kept in {@code file} is open on {@code connection}'s database, for every connection to it: made
     *  where the file is new, and left as it is where it is not. {@code connection} is one that may change a
     *  database. */
    public static void open(DuckConnection connection, String file) throws DuckException {
        try (DuckStatement attach = connection.prepare(ATTACH)) {
            attach.bindText(1, file);
            attach.execute().close();
        }
        for (String made : MADE) {
            connection.run(made);
        }
    }

    /** Whether {@code account} holds {@code privilege} on {@code name} of {@code schema} in {@code catalog}, asked of
     *  the record on the connection that {@code asks} is. A name is compared as DuckDB compares it, in no case; an
     *  account by its exact name. */
    static boolean holds(DuckConnection.Unguarded asks, String account, String privilege, String catalog, String schema,
            String name) throws DuckException {
        String in = ReaderCheck.norm(catalog);
        try (DuckStatement held = asks.prepare(HELD)) {
            held.bindText(1, account);
            held.bindText(2, privilege);
            held.bindText(3, in);
            held.bindText(4, in);
            held.bindText(5, ReaderCheck.norm(schema));
            held.bindText(6, ReaderCheck.norm(name));
            try (DuckResult rows = held.execute()) {
                @Nullable Boolean last = null;
                for (DuckChunk chunk = rows.next(); chunk != null; chunk = rows.next()) {
                    try (DuckChunk one = chunk) {
                        if (one.size() > 0 && one.vector(0).valid(0)) {
                            last = one.vector(0).getBoolean(0);
                        }
                    }
                }
                return last != null && last;
            }
        }
    }
}
