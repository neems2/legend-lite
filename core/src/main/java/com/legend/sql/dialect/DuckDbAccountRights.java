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
 * is given on a schema or on the database: a person finds what they were given and nothing else.
 */
final class DuckDbAccountRights extends AccountRights {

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

    /** {@inheritDoc} To read a view and to call a function are the one right here, on its name. */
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
