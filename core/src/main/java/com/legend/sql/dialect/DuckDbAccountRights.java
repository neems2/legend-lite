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

    /** DuckDB's own lists of what is there, which a deploy and a load ask before they change anything. */
    private static final List<String> LISTS = List.of("duckdb_tables", "duckdb_views", "duckdb_functions", "duckdb_columns");

    private static final String SENT_TO_THE_SERVER = "A deploy, a load and a refresh are sent to lite's server by the account"
            + " that runs them, and the server runs each statement as that account: it needs every right of its list, and"
            + " no owner may do more";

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

    /** {@inheritDoc} A schema of its own is one it may make things in; it reads each table that a view it makes
     *  reads, and each thing it made before, whose columns a deploy asks. */
    @Override
    public List<Right> deploys(Whole of) {
        List<Right> all = new ArrayList<>();
        String to = named(of.deployer());
        for (String schema : once(of.tables().stream().map(this::schemaOf))) {
            all.add(new Right("schema " + schema, MAKES, "to make its tables and add their columns", "GRANT " + MAKES
                    + " ON SCHEMA " + schema + " TO " + to));
        }
        for (String schema : once(of.made().stream().map(this::schemaOf))) {
            all.add(new Right("schema " + schema, MAKES, "to make its views and functions", "GRANT " + MAKES + " ON SCHEMA "
                    + schema + " TO " + to));
        }
        all.addAll(asks(to, LISTS));
        for (BatchLanding.Deployed t : of.tables()) {
            all.add(new Right("table " + nameOf(t), "SELECT", "to compare it with the model's, and for the views that read it",
                    "GRANT SELECT ON " + nameOf(t) + " TO " + to));
        }
        all.addAll(reads(of, of.deployer(), of.made()));
        return all;
    }

    /** The rights to ask DuckDB what is there, by each of {@code lists}. */
    private List<Right> asks(String to, List<String> lists) {
        List<Right> all = new ArrayList<>();
        for (String list : lists) {
            all.add(new Right("function main." + list, "EXECUTE", "to ask the database what is there", "GRANT EXECUTE ON"
                    + " FUNCTION main." + list + " TO " + to));
        }
        return all;
    }

    private String schemaOf(BatchLanding.Deployed table) {
        String name = nameOf(table);
        return name.substring(0, name.lastIndexOf('.'));
    }

    /** A table as a statement names it: by its schema and its name, and by its catalog before them where it is in
     *  one. */
    private String nameOf(BatchLanding.Deployed table) {
        return dialect.ddlQualified(table.table().schema(), table.table().table(), table.table().quoting());
    }

    @Override
    public List<String> giversNotes(Whole of) {
        return List.of("The server is started with the name of this account (--entitlements), and takes a GRANT or a REVOKE"
                + " from no other. It sends each statement below in #SQL{ }# to the call that a query is sent to");
    }

    @Override
    public List<String> deployersNotes(Whole of, @Nullable String untold) {
        return List.of(SENT_TO_THE_SERVER);
    }

    @Override
    public List<String> loadersNotes() {
        return List.of(SENT_TO_THE_SERVER, "A load's file is the one its account sent to the server for it: a statement"
                + " reads no file that it names");
    }

    /** {@inheritDoc} What it does with the rows of each table, and no right to make one. */
    @Override
    public List<Right> lands(Whole of, String does, List<Used> tables) {
        List<Right> all = new ArrayList<>();
        String to = named(does);
        // a load asks whether its tables are there, and no more of what is
        all.addAll(asks(to, LISTS.subList(0, 1)));
        for (Used t : tables) {
            // a statement gives one right here
            for (Use use : t.uses()) {
                all.add(new Right("table " + nameOf(t.table()), use.right, t.what(), "GRANT " + use.right + " ON "
                        + nameOf(t.table()) + " TO " + to));
            }
        }
        return all;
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
