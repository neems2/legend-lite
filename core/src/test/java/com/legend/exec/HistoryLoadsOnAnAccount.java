// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.exec;

import com.legend.Compiler;
import com.legend.Execution;
import com.legend.base.RunControl;
import com.legend.error.DataError;
import com.legend.result.Output;
import com.legend.testbackend.Fixture;
import com.legend.testbackend.TestBackends;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** {@link HistoryLoads} on an account whose properties file the run names ({@code CloudBackend}): one database for every
 *  test, each in schemas of its own. A load signs in by itself; the test asks what it left on the suite's one session. */
abstract class HistoryLoadsOnAnAccount extends HistoryLoads {

    /** The schema the suite's session is in. */
    private static String in = "";

    private final List<String> made = new ArrayList<>();

    /** The database, a schema of the test's own made in it. */
    @Override
    Db database() {
        String own = OWN + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        made.add(own);
        make(own);
        return new Db(connection(own), own);
    }

    /** {@code schema} made. */
    abstract void make(String schema);

    /** The connection a model declares to the account, {@code schema} the one a bare name is in where it says that. */
    abstract String connection(String schema);

    /** The suite's session. */
    Sessions.Session held() {
        return TestBackends.of(type()).openSession();
    }

    Fixture account() {
        return Fixture.on(held(), type());
    }

    /** The schemas whose names begin with {@code own}. */
    abstract List<List<String>> schemas(String own);

    @AfterEach
    void drop() {
        for (String own : made) {
            for (List<String> schema : schemas(own)) {
                account().execute("DROP SCHEMA " + schema.getFirst() + " CASCADE");
            }
        }
    }

    /** The statement that puts a session in {@code schema}. */
    abstract String uses(String schema);

    @Override
    Sessions.Session session(Project p, boolean toChange) {
        String own = Objects.requireNonNull(p.database.own());
        if (!in.equals(own)) {
            account().execute(uses(own));
            in = own;
        }
        return held();
    }

    /** {@inheritDoc} Its server signs in to no such database, so on the suite's session. */
    @Override
    void answer(Project p, String query, String runtime, Output output) throws IOException {
        try (Sessions.Session held = session(p, false)) {
            Execution.run(Compiler.query(p.ctx, query), runtime, SessionSource.given(held), PlanSessions.refusing("a read"),
                    ProductRun.Establish.AS_GIVEN, output);
        }
    }

    /** {@inheritDoc} A time ends in no zeros. */
    @Override
    String cell(String text) {
        return said(text).replaceAll("(:\\d\\d(?:\\.\\d*[1-9])?)\\.?0+$", "$1");
    }

    /** {@inheritDoc} A table once made stays, so a batch refused after leaves those it made, with no rows, and says of its
     *  ingest that no batch of it has landed. */
    @Override
    List<String> held(String table, List<String> rows) {
        List<String> landed = rows.stream().filter(r -> !table.toLowerCase(Locale.ROOT).endsWith("\"batch_lock\"")
                || !r.endsWith(",0")).toList();
        return landed.isEmpty() ? List.of() : super.held(table, landed);
    }

    /** {@inheritDoc} Fewer: each takes seconds here. */
    @Override
    int sent(int random) {
        return Math.min(random / 5 + 2, 11);
    }

    @Override
    void landed(int loads) {
        assertEquals(6, loads, () -> "each waited for the one before it: " + refusals);
    }

    /** Those of the {@link #READERS_OWN} that the database's reader refuses. */
    abstract Set<String> refused();

    /** Each file of the readers' own lands as it is written, or is refused by its name. */
    @Test
    void itsReaderLandsTheReadersOwnAsWrittenOrRefusesThem() throws Exception {
        for (var file : READERS_OWN.entrySet()) {
            if (refused().contains(file.getKey())) {
                String said = String.valueOf(assertThrows(DataError.class, () -> readersOwn(file.getKey()), file.getKey())
                        .getMessage());
                assertTrue(said.startsWith("the file 'T-"), said);
            } else {
                assertEquals(file.getValue(), readersOwn(file.getKey()), file.getKey());
            }
        }
    }

    /** Whether a file of {@code size} is on its way to the database. */
    abstract boolean beingSent(long size);

    /** A run stopped while its file is sent: the sending ends, nothing is left, and the next load lands. */
    @Test
    void aLoadStoppedWhileItsFileIsSentLeavesNothing() throws Exception {
        Project p = new Project(database(), "t::One", "[ T( ID: BigInt, NAME: String ); ]");
        StringBuilder rows = new StringBuilder("ID,NAME\n");
        for (int i = 0; i < 1_000_000; i++) {
            rows.append(i).append(",a name long enough to take a while\n");
        }
        Planned load = p.planned(null, "T", rows.toString());
        RunControl control = new RunControl();
        CompletableFuture<List<String>> running = CompletableFuture.supplyAsync(() -> {
            try {
                return load.run(control);
            } catch (IOException e) {
                throw new UncheckedIOException(e);
            }
        });
        while (!running.isDone() && !beingSent(rows.length())) {
            Thread.onSpinWait();
        }
        control.stop(RunControl.Reason.GONE);
        assertInstanceOf(RunControl.Stopped.class, assertThrows(ExecutionException.class, () -> running.get(20,
                TimeUnit.SECONDS)).getCause());
        assertEquals(List.of(), p.everything());
        assertEquals(List.of("T,1,false,1,1,0,0"), p.load(null, "T", "ID,NAME\n1,\n"));
    }
}
