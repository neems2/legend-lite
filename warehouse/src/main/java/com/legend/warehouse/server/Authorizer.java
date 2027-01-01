package com.legend.warehouse.server;

import com.legend.json.Json;
import com.legend.warehouse.server.duck.Collect;
import com.legend.warehouse.server.duck.Conn;
import com.legend.duckdb.check.ReaderCheck;
import com.legend.warehouse.server.duck.Result;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What a READER may run (owners are not checked): {@link ReaderCheck}'s answer for the reader and the roles they hold, on
 * the connection their statement will run on. Allows or denies; never rewrites (docs/SERVER_PROGRAM_2026_09_26.md §3).
 * The database is locked down first ({@code Database#lockDown}).
 */
final class Authorizer {

    /** A statement a reader may not run: why. */
    static final class Denied extends Exception {
        final boolean parse;

        Denied(ReaderCheck.Denied denied) {
            super(denied.getMessage());
            this.parse = denied.parse;
        }
    }

    /** The table functions a reader calls with no grant. */
    static final Set<String> GENERATORS = ReaderCheck.GENERATORS;
    /** DuckDB's own functions a reader may not call, though they need no grant: ReaderFunctionsTest holds the review. */
    static final Set<String> DENIED_FUNCTIONS = ReaderCheck.DENIED_FUNCTIONS;

    private final Grants grants;
    private final ReaderCheck check;

    Authorizer(Grants grants, Set<String> builtins) {
        this.grants = grants;
        this.check = new ReaderCheck(builtins);
    }

    /** DuckDB's own function names, read from the database (the same set for every catalog). */
    static Set<String> builtins(Conn conn) throws Exception {
        Set<String> out = new HashSet<>();
        try (Result r = conn.execute(ReaderCheck.BUILTINS)) {
            for (List<Json.Node> row : Collect.json(r, Long.MAX_VALUE)) out.add(Grants.norm(((Json.Str) row.get(0)).value()));
        }
        return out;
    }

    /** Throws {@link Denied} unless {@code user} may run {@code sql} against {@code catalog}. */
    void check(Conn conn, String sql, String catalog, String user) throws Denied, Exception {
        Set<String> principals = grants.principals(user);
        try {
            check.check(new ReaderCheck.Database<Exception>() {
                @Override
                public String parsed(String text) throws Exception {
                    try (Result r = conn.execute(ReaderCheck.PARSE, text)) {
                        return ((Json.Str) Collect.json(r, 1).get(0).get(0)).value();
                    }
                }

                @Override
                public List<@com.legend.base.Nullable String> macros(String schema, String name) throws Exception {
                    try (Result r = conn.execute(ReaderCheck.MACROS, schema, name)) {
                        List<@com.legend.base.Nullable String> texts = new ArrayList<>();
                        for (List<Json.Node> row : Collect.json(r, Long.MAX_VALUE)) {
                            texts.add(row.get(0) instanceof Json.Str t ? t.value() : null);
                        }
                        return texts;
                    }
                }
            }, (c, schema, name) -> grants.canSelect(principals, c, schema, name), sql, catalog);
        } catch (ReaderCheck.Denied denied) {
            throw new Denied(denied);
        }
    }
}
