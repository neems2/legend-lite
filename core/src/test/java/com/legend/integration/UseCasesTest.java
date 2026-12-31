// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.exec.Sessions;
import com.legend.integration.RecordedAnswers.Asked;
import com.legend.integration.RecordedAnswers.Read;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What lite answers today to the queries a user would write and to every query a review has asked, whether the answer
 * is right, wrong or a refusal: a change that moves one is seen here before a reviewer finds it. The files of
 * {@code use-cases/} are {@link RecordedAnswers}'; {@code KNOWN.txt} lists every query whose answer is not the right
 * one, and a query leaves that list by being answered rightly.
 *
 * <p>A lane's floor names a query by its place in {@link #FILES}' order ({@code answers[#N]}), so a new query goes at
 * the end of the last file, or in a new file after it.
 */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class UseCasesTest {

    static final List<String> FILES = List.of("sheet-model-to-model", "sheet-lists",
            "sheet-model-to-model-dirty", "sheet-lists-dirty", "sheet-model-to-model-mixed", "reviews-777",
            "reviews-780", "reviews-789", "reviews-790", "reviews-791");

    private static final Map<String, Read> READ = new LinkedHashMap<>();
    private static final Lean.Held HELD = new Lean.Held();
    private static String open;
    private static Sessions.Session session;

    static Read read(String file) {
        return READ.computeIfAbsent(file, f -> RecordedAnswers.parse("use-cases", f));
    }

    static Stream<Arguments> asked() {
        return FILES.stream().flatMap(f -> read(f).asked().stream()).map(Arguments::of);
    }

    /** One database a model: its tables are made and filled when its first query is asked. */
    private static Sessions.Session sessionOf(Asked a) {
        String key = a.from() + "/" + a.model();
        if (!key.equals(open)) {
            close();
            session = LaneFloor.backend().openSession();
            open = key;
            RecordedAnswers.seed(session, read(a.from()), a.model());
        }
        return session;
    }

    @AfterAll
    static void close() {
        if (session != null) {
            session.close();
            session = null;
            open = null;
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("asked")
    void answers(Asked a) {
        String model = read(a.from()).models().get(a.model());
        String said;
        try {
            Stream<String> rows = HELD.run(model, a.query(), a.runtime(), sessionOf(a)).rows().stream()
                    .map(Object::toString);
            said = (a.inOrder() ? rows : rows.sorted()).collect(Collectors.joining("\n"));
        } catch (com.legend.error.DataError raised) {
            said = "!! DataError: " + statement(String.valueOf(raised.getMessage()).replaceAll("\\s+", " "));
        } catch (RuntimeException refused) {
            said = "!! " + refused.getClass().getSimpleName() + ": "
                    + String.valueOf(refused.getMessage()).replaceAll("\\s+", " ");
        }
        // a lane's floor holds a failure by the start of its message: what was said, before the query
        String told = said;
        assertEquals(a.answer(), said, () -> a + " answers " + (told.length() > 90 ? told.substring(0, 90) : told)
                + " to " + a.query());
    }

    /** {@code message} without the name and size of the statement a database refused: they change with its text. */
    private static String statement(String message) {
        return message.replaceAll("payload [0-9a-f]+ \\(\\d+ characters\\)", "payload");
    }

    @Test
    void theKnownListIsWhatTheFilesSay() {
        String known = FILES.stream().flatMap(f -> read(f).asked().stream()).map(UseCasesTest::known)
                .filter(Objects::nonNull).collect(Collectors.joining("\n"));
        String listed;
        try (InputStream in = UseCasesTest.class.getResourceAsStream("/use-cases/KNOWN.txt")) {
            listed = new String(Objects.requireNonNull(in).readAllBytes(), StandardCharsets.UTF_8).strip();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        assertEquals(listed, known, "use-cases/KNOWN.txt is each query not answered rightly, as the files record it");
    }

    /** The known list's line of {@code a}; null where its answer is the right one. */
    private static String known(Asked a) {
        String kind = a.wrong() != null ? "wrong" : a.answer().startsWith("!! DataError: ") ? "fails inside"
                : a.answer().startsWith("!! ") ? "refused" : null;
        if (kind == null) {
            return null;
        }
        String why = a.wrong() != null ? a.wrong() : a.answer().substring(3);
        return a + "\t" + kind + "\t" + (why.length() > 110 ? why.substring(0, 110) : why);
    }
}
