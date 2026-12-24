// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.adbc.AdbcDriver;
import com.legend.executionplan.ExecutionPlan;
import com.legend.executionplan.PlannedSql;

import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * A SERVER DATABASE READ THROUGH ITS ADBC DRIVER (2026-12-20): what a connector says to have its sessions read so, in
 * place of a JDBC driver's facts. A new database is one such connector: the facts every connector answers
 * ({@link DatabaseConnector}: its type, how a declared connection names it, what a failed statement does to its
 * transaction), the function its driver's library is entered by, the options a connection is opened with, and its
 * {@link #route}, what its answers hold that Arrow does not say. Its sessions, the pool they come from, the reading of
 * their rows, a cancel and a transaction are every such database's ({@link AdbcSessions}, {@link ArrowDecode}), and no class of theirs names one.
 */
interface AdbcConnector extends DatabaseConnector {

    /** The function its driver's library fills ADBC's table by ({@code AdbcDriverPostgresqlInit}). */
    String entryPoint();

    /** What this database adds to the one route. */
    AdbcRoute route();

    /** The property naming its driver's library file: {@code legend.adbc.} and its type in lower case. */
    default String library() {
        return "legend.adbc." + type().name().toLowerCase(Locale.ROOT);
    }

    /** The options a connection to the database {@code url} reaches is opened with, under ADBC's and the driver's own
     *  names; by default the URL alone, as every server's driver takes one ({@code uri}). They are where its driver's
     *  waits are bounded, as {@link #serverAccess} bounds a JDBC driver's: ADBC has no call that bounds a read once a
     *  connection is open. */
    default Map<String, String> options(String url) {
        return Map.of("uri", url);
    }

    /** {@inheritDoc} Through its ADBC driver ({@link #connect}). */
    @Override
    default Sessions.Session session(Sessions.Opening.Url url,
            ExecutionPlan.@com.legend.base.Nullable DatabaseSettings settings, List<PlannedSql> opening) {
        Sessions.Session session = pooled() ? AdbcSessions.pooled(url.url(), this, opening)
                : connect(url.url()).session();
        session.state().settingsHeld(settings);
        return session;
    }

    /** A connection to the database {@code url} reaches, through the ADBC driver {@link #library} names, refused by name
     *  where it names none: one database a URL and identity in this process ({@link AdbcDatabases}), a connection of its
     *  own for each. */
    default AdbcSessions.Link connect(String url) {
        Path library = AdbcDatabases.named(library());
        if (library == null) {
            throw new com.legend.error.NotImplementedException(type() + "'s ADBC driver is not given: name its library"
                    + " with -D" + library() + "=FILE");
        }
        AdbcDriver driver = AdbcDatabases.driver(type().toString(), library, entryPoint());
        return AdbcSessions.Link.on(AdbcDatabases.hold(driver, new Reached(type(), url, identity()),
                type() + "'s database", options(url)), false, route());
    }

    /** What names a server's database in this process: its type, the URL it is reached by, and who its connections
     *  open as. */
    record Reached(com.legend.executionplan.DatabaseType type, String url, String identity) {
    }

    /** {@inheritDoc} 0: an ADBC driver streams its answer by itself. */
    @Override
    default int fetchRows() {
        return 0;
    }

    /** {@inheritDoc} No: no fetch size is asked ({@link #fetchRows}). */
    @Override
    default boolean fetchesInTransaction() {
        return false;
    }
}
