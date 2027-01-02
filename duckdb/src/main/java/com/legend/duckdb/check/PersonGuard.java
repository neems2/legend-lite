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
 * (docs/designs/2027-01-01-one-duckdb-for-several-people.md, points 3 and 5). DuckDB has no accounts, so the
 * connection itself refuses what the person was not given, as a database with accounts does: no text is sent on it
 * unchecked, whoever sends it. A statement is a query, or one of the fixed forms that carry a read
 * ({@link StatementForms}); the read is one {@code SELECT}, and every table, view and function that DuckDB's own parse
 * of it names was given to the person. A check that cannot be made refuses too.
 */
public final class PersonGuard implements DuckConnection.Guard {

    /** Who was given what on the database, as its server keeps it. */
    public interface Rights {
        /** Whether {@code person} reads {@code name} of {@code schema} in {@code catalog}, each as a statement writes
         *  it. */
        boolean reads(String person, String catalog, String schema, String name);

        /** DuckDB's own functions, which need no grant, once a connection listed them; null before. */
        @Nullable Set<String> needNoGrant();

        /** {@code listed} kept for every later connection: the list is the same for all of them. */
        void needNoGrant(Set<String> listed);
    }

    private final String person;
    private final Rights rights;

    private PersonGuard(String person, Rights rights) {
        this.person = person;
        this.rights = rights;
    }

    /** {@code connection} answers for {@code person} from now on: it is told who asks, and every statement sent on
     *  it is checked against {@code rights} first. */
    public static void on(DuckConnection connection, String person, Rights rights) throws DuckException {
        try (DuckStatement named = connection.prepare(ReaderCheck.ASKS_AS)) {
            named.bindText(1, person);
            named.execute().close();
        }
        connection.run(ReaderCheck.ASKING);
        connection.guardedBy(new PersonGuard(person, rights));
    }

    @Override
    public void check(DuckConnection.Unguarded asks, String sql) throws DuckException {
        String read = StatementForms.of(sql).read();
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
            }, (catalog, schema, name) -> rights.reads(person, catalog, schema, name), read, "");
        } catch (ReaderCheck.Denied denied) {
            throw new DuckException(0, "permission denied: " + person + " may not run this on the server's DuckDB ("
                    + denied.getMessage() + ")");
        } catch (DuckException e) {
            DuckException unchecked = new DuckException(e.kind(), "a statement of " + person + "'s could not be checked"
                    + " against what they were given, so it was not run: " + e.getMessage());
            unchecked.initCause(e);
            throw unchecked;
        }
    }

    /** DuckDB's own functions, which need no grant: asked once a server. */
    private Set<String> ownFunctions(DuckConnection.Unguarded asks) throws DuckException {
        Set<String> kept = rights.needNoGrant();
        if (kept == null) {
            Set<String> listed = new LinkedHashSet<>();
            texts(asks, ReaderCheck.BUILTINS).forEach(name -> listed.add(ReaderCheck.norm(Objects.requireNonNull(name))));
            rights.needNoGrant(listed);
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
