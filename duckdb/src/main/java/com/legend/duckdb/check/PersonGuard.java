// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.duckdb.check;

import com.legend.base.Nullable;
import com.legend.duckdb.DuckChunk;
import com.legend.duckdb.DuckConnection;
import com.legend.duckdb.DuckException;
import com.legend.duckdb.DuckResult;
import com.legend.duckdb.DuckStatement;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * THE GUARD OF A CONNECTION THAT ANSWERS FOR ONE PERSON, on a DuckDB that several people share
 * (docs/designs/2027-01-01-one-duckdb-for-several-people.md, points 3 and 5, and "Entitlements"). DuckDB has no
 * accounts, so the connection itself refuses what the person was not given, as a database with accounts does: no text
 * is sent on it unchecked, whoever sends it. A statement is a query, or one of the fixed forms that carry a read
 * ({@link StatementForms}); the read is one {@code SELECT}, and the person holds a right on every table, view and
 * function that DuckDB's own parse of it names, by the record of who was given what ({@link Entitlements}), asked on
 * this connection each time. Only the account that gives rights adds to that record. A check that cannot be made
 * refuses too.
 */
public final class PersonGuard implements DuckConnection.Guard {

    /** What the server of a shared database was started with, and keeps for every connection to it. */
    public interface Server {
        /** Whether {@code account} is the one that gives and takes rights. */
        boolean entitles(String account);

        /** DuckDB's own functions, which need no grant, once a connection listed them; null before. */
        @Nullable Set<String> needNoGrant();

        /** {@code listed} kept for every later connection: the list is the same for all of them. */
        void needNoGrant(Set<String> listed);
    }

    /** The record could not be asked: carried out of a check that declares no failure of its own. */
    private static final class Unasked extends RuntimeException {
        private static final long serialVersionUID = 1L;
        private final DuckException why;

        Unasked(DuckException why) {
            super(why);
            this.why = why;
        }
    }

    /** The statement that answers the text a connection keeps in the variable it is given. */
    private static final String KEPT = "SELECT CAST(getvariable(?::VARCHAR) AS VARCHAR)";

    private final String person;
    private final Server server;

    private PersonGuard(String person, Server server) {
        this.person = person;
        this.server = server;
    }

    /** {@code connection} answers for {@code person} from now on: it is told who asks, and every statement sent on
     *  it is checked first, against the record that its database has open ({@link Entitlements#open}). */
    public static void on(DuckConnection connection, String person, Server server) throws DuckException {
        try (DuckStatement named = connection.prepare(ReaderCheck.ASKS_AS)) {
            named.bindText(1, person);
            named.execute().close();
        }
        connection.run(ReaderCheck.ASKING);
        connection.guardedBy(new PersonGuard(person, server));
    }

    @Override
    public List<String> statements(String sql) {
        return StatementForms.statements(sql);
    }

    @Override
    public void check(DuckConnection.Unguarded asks, String sql) throws DuckException {
        check(asks, StatementForms.of(sql));
    }

    private void check(DuckConnection.Unguarded asks, StatementForms.Checked form) throws DuckException {
        if (form.changesRights() && !server.entitles(person)) {
            throw new DuckException(0, "permission denied: " + person + " gives and takes no rights on the server's DuckDB"
                    + " (its entitlements account does)");
        }
        StatementForms.Need need = form.need();
        if (need != null) {
            boolean held;
            try {
                held = holds(asks, need.privilege(), need.catalog(), need.schema(), need.name());
            } catch (Unasked unasked) {
                throw unchecked(unasked.why);
            }
            if (!held) {
                String on = (need.catalog().isEmpty() ? "" : need.catalog() + ".") + need.schema();
                throw new DuckException(0, "permission denied: " + person + " may not run this on the server's DuckDB (no "
                        + need.privilege() + " granted on " + (need.name().isEmpty() ? "schema " + on : "table " + on + "."
                                + need.name()) + ")");
            }
        }
        String read = form.read();
        if (read == null) {
            return;
        }
        try {
            new ReaderCheck(ownFunctions(asks)).check(new ReaderCheck.Database<DuckException>() {
                @Override
                public String parsed(String text) throws DuckException {
                    return Objects.requireNonNull(texts(asks, ReaderCheck.PARSE, text).get(0), "DuckDB's parse");
                }

                @Override
                public List<@Nullable String> macros(String schema, String name) throws DuckException {
                    return texts(asks, ReaderCheck.MACROS, schema, name);
                }

                @Override
                public @Nullable String kept(String name) throws DuckException {
                    return !form.kept() && StatementForms.RUN.contains(name) ? texts(asks, KEPT, name).get(0) : null;
                }
            }, new ReaderCheck.Given() {
                @Override
                public boolean reads(String catalog, String schema, String name) {
                    return holds(asks, Entitlements.SELECT, catalog, schema, name);
                }

                @Override
                public boolean calls(String catalog, String schema, String name) {
                    return holds(asks, Entitlements.EXECUTE, catalog, schema, name);
                }

                @Override
                public String calling() {
                    return Entitlements.EXECUTE;
                }

                @Override
                public boolean own(String name) {
                    return !form.kept() && StatementForms.scratch(name);
                }

                @Override
                public boolean describes() {
                    return !form.kept();
                }

                @Override
                public boolean readsAFileGiven() {
                    return !form.kept();
                }
            }, read, "");
        } catch (ReaderCheck.Denied denied) {
            throw new DuckException(0, "permission denied: " + person + " may not run this on the server's DuckDB ("
                    + denied.getMessage() + ")");
        } catch (Unasked unasked) {
            throw unchecked(unasked.why);
        } catch (DuckException e) {
            throw unchecked(e);
        }
    }

    private boolean holds(DuckConnection.Unguarded asks, String privilege, String catalog, String schema, String name) {
        try {
            return Entitlements.holds(asks, person, privilege, catalog, schema, name);
        } catch (DuckException e) {
            throw new Unasked(e);
        }
    }

    private DuckException unchecked(DuckException e) {
        DuckException unchecked = new DuckException(e.kind(), "a statement of " + person + "'s could not be checked"
                + " against what they were given, so it was not run: " + e.getMessage());
        unchecked.initCause(e);
        return unchecked;
    }

    /** DuckDB's own functions, which need no grant: asked once a server. */
    private Set<String> ownFunctions(DuckConnection.Unguarded asks) throws DuckException {
        Set<String> kept = server.needNoGrant();
        if (kept == null) {
            Set<String> listed = new LinkedHashSet<>();
            texts(asks, ReaderCheck.BUILTINS).forEach(name -> listed.add(ReaderCheck.norm(Objects.requireNonNull(name))));
            server.needNoGrant(listed);
            kept = listed;
        }
        return kept;
    }

    /** The first column of what {@code sql} answers, a row's null as null. */
    private static List<@Nullable String> texts(DuckConnection.Unguarded asks, String sql, String... values)
            throws DuckException {
        try (DuckStatement st = asks.prepare(sql)) {
            for (int i = 0; i < values.length; i++) {
                st.bindText(i + 1, values[i]);
            }
            try (DuckResult rows = st.execute()) {
                List<@Nullable String> out = new ArrayList<>();
                for (DuckChunk chunk = rows.next(); chunk != null; chunk = rows.next()) {
                    try (DuckChunk held = chunk) {
                        for (int row = 0; row < held.size(); row++) {
                            out.add(held.vector(0).valid(row) ? held.vector(0).getString(row) : null);
                        }
                    }
                }
                return out;
            }
        }
    }
}
