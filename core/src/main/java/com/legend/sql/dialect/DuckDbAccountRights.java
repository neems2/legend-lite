// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.sql.dialect;

import com.legend.base.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * THE RIGHTS OF A DUCKDB THAT LITE'S SERVER KEEPS FOR SEVERAL PEOPLE
 * (docs/designs/2027-01-01-one-duckdb-for-several-people.md, point 4). DuckDB has no accounts, so the server keeps who
 * may read what, and its entitlements account gives and takes each right by the statements here, in Postgres's
 * spelling, sent in {@code #SQL{ }#} to the call a query is sent to. A thing is named as the database names it. Nothing
 * is given on a schema or on the database: a person finds what they were given and nothing else. Each statement is
 * recorded as one row added to the record of who was given what, which the server's DuckDB keeps in a file of its
 * own and asks before it runs a person's statement ("Entitlements", on the same page).
 */
final class DuckDbAccountRights extends AccountRights {

    /** The record's table, as every statement names it, and the six columns that a change gives: the database
     *  writes the others. The connection's guard lets one statement add to it, of exactly this form. */
    private static final com.legend.sql.NameQuoting RECORD = com.legend.sql.NameQuoting.BARE.within(
            new com.legend.sql.NameQuoting.Catalog("lite_entitlements", "main"));
    private static final String CHANGES = "change";
    private static final List<String> GIVEN = List.of("gives", "privilege", "account", "catalog", "schema", "name");
    /** The right to make things in a schema, by its word: the one right that is on a schema. */
    private static final String MAKES = "CREATE";

    private static final String BY_THE_COMMAND_LINE = "On this database a deploy, a load and a refresh are run by the command"
            + " line, on the server's machine, by whoever may open its file: the server runs none yet, so there is no right to"
            + " give for one";

    DuckDbAccountRights(AnsiSqlRenderer dialect) {
        super(dialect);
    }

    @Override
    public String place(Whole of) {
        return "the DuckDB of lite's server (" + of.database() + ")";
    }

    @Override
    public boolean givesTheDeployer() {
        return true;
    }

    /** {@inheritDoc} None: the server is started with the name of the account that gives rights. */
    @Override
    public List<Right> gives(Whole of) {
        return List.of();
    }

    @Override
    public List<Right> deploys(Whole of) {
        return List.of();
    }

    @Override
    public List<String> giversNotes(Whole of) {
        return List.of("The server is started with the name of this account (--entitlements), and takes a GRANT or a REVOKE"
                + " from no other. It sends each statement below in #SQL{ }# to the call that a query is sent to");
    }

    @Override
    public List<String> deployersNotes(Whole of, @Nullable String untold) {
        return List.of(BY_THE_COMMAND_LINE);
    }

    @Override
    public List<String> loadersNotes() {
        return List.of(BY_THE_COMMAND_LINE);
    }

    @Override
    public List<Right> lands(Whole of, String does, List<Used> tables) {
        return List.of();
    }

    /** {@inheritDoc} A name is kept as DuckDB compares it, in lower case; an account by its exact name, one that is
     *  not quoted in lower case, as SQL reads it. A thing of the server's own file is named by its schema and its name,
     *  and a table of a catalog by the catalog before them; a schema, for the right to make things in it, by its name
     *  alone, and the row keeps no name of a thing. Where the name before them is the file's own, the row keeps none:
     *  only the database can tell, as it adds the row, so a file that is renamed keeps its rights. */
    @Override
    public RenderedStatement records(Change change) {
        List<String> thing = change.thing();
        boolean aSchema = change.right().equals(MAKES);
        int parts = aSchema ? 1 : 2;
        if (thing.size() != parts && thing.size() != parts + 1) {
            throw new IllegalArgumentException((change.gives() ? "GRANT" : "REVOKE") + " ... ON " + String.join(".", thing)
                    + (aSchema ? ": a schema is named as the database names it, by its name (trades__desk), or by its"
                            + " catalog before it" : ": a thing is named as the database names it, by its schema and its"
                            + " name (trades__desk.positions), or by its catalog before them"));
        }
        String before = thing.size() == parts + 1 ? dialect.stringLit(lower(thing.get(0))) : null;
        String catalog = before == null ? dialect.stringLit("")
                : "CASE WHEN " + before + " = lower(current_database()) THEN '' ELSE " + before + " END";
        return new RenderedStatement("INSERT INTO " + dialect.ddlQualified(null, CHANGES, RECORD) + " ("
                + String.join(", ", GIVEN) + ") VALUES (" + (change.gives() ? "TRUE" : "FALSE") + ", "
                + dialect.stringLit(change.right()) + ", " + dialect.stringLit(change.account()) + ", "
                + catalog + ", " + dialect.stringLit(lower(thing.get(thing.size() - parts))) + ", "
                + dialect.stringLit(aSchema ? "" : lower(thing.get(thing.size() - 1))) + ");", List.of());
    }

    private static String lower(String name) {
        return name.toLowerCase(java.util.Locale.ROOT);
    }

    /** {@inheritDoc} To read a view and to call a function are two rights here, each on its name. */
    @Override
    public List<Right> reads(Whole of, String does, List<DeployedViews.Made> made) {
        List<Right> all = new ArrayList<>();
        String to = named(does);
        for (DeployedViews.Made m : made) {
            boolean view = m.parameters() == null;
            String name = dialect.keptName(m.schema(), m.name());
            all.add(new Right(m.kind() + " " + name, view ? "SELECT" : "EXECUTE", m.path(), "GRANT " + (view ? "SELECT ON "
                    : "EXECUTE ON FUNCTION ") + name + " TO " + to));
        }
        return all;
    }
}
