// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.testing.EmbeddedKerberosPostgres;
import com.legend.testing.Runfile;
import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * TEAMS THAT USE EACH OTHER'S DATA, THROUGH LITE'S SERVER (docs/designs/2026-12-29-teams-use-each-others-models.md): a company's
 * login server, its Postgres and lite's server, and the teams' story (python/tests/teams.py) played by three people who each
 * signed in with {@code kinit}. The server plans what each asks and runs it in the database as that person.
 */
class KerberosTeamsPostgresTest {

    private static final List<String> PEOPLE = List.of("alice", "bob", "carol");

    @Test
    void eachTeamIsAPersonWhoAsksTheServer() throws Exception {
        Path tmp = Path.of(System.getenv("TEST_TMPDIR"));
        try (EmbeddedKerberosPostgres realm = new EmbeddedKerberosPostgres(tmp)) {
            realm.change(PEOPLE.stream().map(person -> "CREATE ROLE " + person + " LOGIN").toArray(String[]::new));
            Served.Carried lite = Served.on(LegendHttpServer.LITE, LegendHttpServer.NO_SOURCES,
                    Transport.Listen.DEFAULT_STALL, Transport.Listen.DEFAULT_KEEP_ALIVE,
                    new Transport.Limits(4, 4, 64L << 20, Duration.ofSeconds(1), Transport.Limits.DEFAULT_DEADLINE),
                    LegendHttpServer.BUSY_WAIT, realm.keytab());
            lite.server().start();
            try {
                Map<String, String> theirs = new HashMap<>(realm.atTheirMachine(PEOPLE.getFirst()));
                for (String person : PEOPLE) {
                    theirs.put("TICKETS_OF_" + person.toUpperCase(Locale.ROOT), realm.atTheirMachine(person).get("KRB5CCNAME"));
                }
                theirs.put("LITE_ADDRESS", "http://localhost:" + lite.transport().port());
                theirs.put("LITE_POSTGRES_PORT", String.valueOf(realm.port()));
                theirs.put("RUNFILES_DIR", System.getenv("TEST_SRCDIR"));
                theirs.put("NO_PROXY", "localhost,127.0.0.1");
                Path said = tmp.resolve("python.log");
                ProcessBuilder b = new ProcessBuilder(Runfile.property("python.program").toString(), "test_teams_server_kerberos")
                        .redirectErrorStream(true).redirectOutput(said.toFile());
                b.environment().putAll(theirs);
                // this test's own list of its runfiles, which another program's library would read before that folder
                b.environment().keySet().removeAll(java.util.Set.of("RUNFILES_MANIFEST_FILE", "RUNFILES_MANIFEST_ONLY"));
                Process python = b.start();
                boolean ended = python.waitFor(12, TimeUnit.MINUTES);
                python.destroyForcibly();
                assertTrue(ended && python.exitValue() == 0, () -> read(said));
            } finally {
                lite.server().stop();
            }
            assertEquals(0, realm.sessions());
        }
    }

    private static String read(Path log) {
        try {
            return Files.readString(log);
        } catch (java.io.IOException e) {
            return e.toString();
        }
    }
}
