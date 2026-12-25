// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.integration;

import com.legend.Compiler;
import com.legend.exec.Sessions;
import com.legend.testbackend.Fixture;
import com.legend.testing.LaneFloor;
import com.legend.testing.Lean;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * What a query over a class mapped in Pure answers, shape by shape. Each file of {@code model-to-model/} holds models
 * ({@code @@model <name>}), the rows of their tables ({@code @@seed <name>}: a table, then a row's cells, {@code |}
 * between them), and queries ({@code @@q <model> <name> <runtime>}) each with its answer ({@code @@a}): the rows as
 * {@code Lean} prints them, or {@code !!} and the class of the refusal, with the words of an error Pure raises as the
 * query runs.
 *
 * <p>A lane's floor names a query by its place in {@link #FILES}' order ({@code answers[#N]}), so a new query goes at
 * the end of the last file, or in a new file after it.
 */
@org.junit.jupiter.api.extension.ExtendWith(LaneFloor.class)
class ModelToModelShapesTest {

    private static final List<String> FILES = List.of("keys", "dated", "unions", "unions-more", "checked", "chains",
            "lists", "kinds", "more", "unmapped", "once-refused",
            "unions-own", "sets-linked", "computed", "unions-many", "read-on", "json-lists", "nested-objects");

    private record Asked(String file, String model, String name, String runtime, String query, String answer) {
        @Override
        public String toString() {
            return file + ": " + model + "/" + name;
        }
    }

    private record Read(Map<String, String> models, Map<String, Map<String, List<List<String>>>> seeds,
            List<Asked> asked) {}

    private static final Map<String, Read> READ = new LinkedHashMap<>();
    private static String open;
    private static Sessions.Session session;

    private static Read read(String file) {
        return READ.computeIfAbsent(file, ModelToModelShapesTest::parse);
    }

    private static Read parse(String file) {
        Map<String, String> models = new LinkedHashMap<>();
        Map<String, Map<String, List<List<String>>>> seeds = new LinkedHashMap<>();
        List<Asked> asked = new ArrayList<>();
        List<String> lines = new ArrayList<>();
        try (InputStream in = ModelToModelShapesTest.class.getResourceAsStream("/model-to-model/" + file + ".txt")) {
            new BufferedReader(new InputStreamReader(java.util.Objects.requireNonNull(in, file),
                    StandardCharsets.UTF_8)).lines().forEach(lines::add);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        lines.add("@@end");
        String[] head = null;
        String[] query = null;
        String text = null;
        StringBuilder body = new StringBuilder();
        for (String line : lines) {
            if (!line.startsWith("@@")) {
                body.append(line).append('\n');
                continue;
            }
            if (head != null) {
                switch (head[0]) {
                    case "model" -> models.put(head[1], body.toString());
                    case "seed" -> seeds.put(head[1], rows(body.toString()));
                    case "q" -> {
                        query = head;
                        text = body.toString().trim();
                    }
                    case "a" -> asked.add(new Asked(file, java.util.Objects.requireNonNull(query)[1], query[2],
                            query[3], text, body.toString().trim()));
                    default -> throw new IllegalStateException(file + ": @@" + head[0]);
                }
            }
            body.setLength(0);
            head = line.substring(2).split(" +");
        }
        return new Read(models, seeds, asked);
    }

    private static Map<String, List<List<String>>> rows(String text) {
        Map<String, List<List<String>>> rows = new LinkedHashMap<>();
        for (String row : text.split("\n")) {
            if (row.isBlank()) {
                continue;
            }
            String[] cells = row.split("\\|", -1);
            List<List<String>> of = rows.computeIfAbsent(cells[0].trim(), k -> new ArrayList<>());
            if (cells.length > 1) {
                List<String> values = new ArrayList<>();
                for (int i = 1; i < cells.length; i++) {
                    String c = cells[i].trim();
                    values.add(c.equals("null") ? null : c);
                }
                of.add(values);
            }
        }
        return rows;
    }

    static Stream<Arguments> asked() {
        return FILES.stream().flatMap(f -> read(f).asked().stream()).map(Arguments::of);
    }

    /** One database a model: its tables are made and filled when its first query is asked. */
    private static Sessions.Session sessionOf(Asked a) {
        String key = a.file() + "/" + a.model();
        if (!key.equals(open)) {
            close();
            session = LaneFloor.backend().openSession();
            open = key;
            Read read = read(a.file());
            Map<String, List<List<String>>> rows = read.seeds().get(a.model());
            if (rows != null) {
                String model = read.models().get(a.model());
                String store = model.substring(model.indexOf("###Relational"));
                int end = store.indexOf("###", 5);
                try (Fixture f = Fixture.on(session)) {
                    f.seed(Compiler.parseModel(end < 0 ? store : store.substring(0, end)).elements(), rows);
                }
            }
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
        String model = read(a.file()).models().get(a.model());
        String said;
        try {
            said = Lean.run(model, a.query(), a.runtime(), sessionOf(a)).rows().toString();
        } catch (com.legend.error.DataError raised) {
            said = "!! DataError: " + String.valueOf(raised.getMessage()).replaceAll("\\s+", " ");
        } catch (RuntimeException refused) {
            said = "!! " + refused.getClass().getSimpleName();
        }
        // a lane's floor holds a failure by the start of its message: what was said, before the query
        String told = said;
        assertEquals(a.answer(), said, () -> a + " answers " + (told.length() > 60 ? told.substring(0, 60) : told)
                + " to " + a.query());
    }
}
