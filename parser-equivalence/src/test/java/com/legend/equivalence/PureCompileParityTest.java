// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.equivalence;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import com.legend.Compiler;
import com.legend.compiler.spec.edition.Edition;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.junit.jupiter.api.Test;

/**
 * LEGEND-PURE COMPILE PARITY (2026-12-21): every model legend-pure's own compile tests compile, asked of lite's
 * legend-pure edition ({@code Compiler.compileFailures(model, Edition.PURE)}), and the two verdicts compared: the
 * measure of the PURE edition's half of the program (lite's edition holds every compile check legend-pure holds), as
 * {@link CompileParityTest} is the ENGINE edition's.
 *
 * <p>The models are the legend-pure compile snapshot's rows ({@code pure-compile-fixtures.jsonl},
 * {@code :gen_pure_fixtures}): legend-pure's published tests-jars of six modules (m3-core's compile tests, the mapping,
 * graph, path and TDS DSLs, the relational store) run under a recording runtime, each model a test compiled recorded
 * with legend-pure's own verdict. THE JUDGE IS THIS TEST against that committed record, never legend-pure live (the
 * reference-checkout tenet: upstream feeds the test its input, and its recorded answer, never the thing judging).
 *
 * <p>A model is its sources, each a file of legend-pure's runtime with its own imports. Lite reads one text: the
 * sources are joined in the order the test created them, each opening a section of its own ({@code ###Pure}, unless it
 * opens one itself), and lite scopes imports by section (each section's imports its own; the section grammars through
 * {@code SectionImports}), so no source sees another's imports, as in legend-pure. Probed 2026-12-21 and held by
 * {@link #eachSourceKeepsItsOwnImports()}: a name one source imports is not defined in the next.
 *
 * <p>The rows the snapshot's rule puts apart are counted apart, never in the ledger or its pins: {@code platform} (a
 * test's own natives, {@code Primitive}s or top-level instances, which only legend-pure's platform dialect writes) and
 * {@code repository} (a source in a code repository, whose verdict may turn on the repositories' visibility rules).
 * Their sizes are pinned; what lite answers on them is written beside the ledger's output
 * ({@code pure-compile-parity-apart.tsv}).
 *
 * <p>A difference on a {@code plain} row is one of three kinds:
 * <ul>
 *   <li>{@code missing-check}: legend-pure refuses the model and lite compiles it;</li>
 *   <li>{@code turned-away}: legend-pure compiles the model and lite refuses it;</li>
 *   <li>{@code crash}: lite throws something not a compile error, whatever legend-pure answers.</li>
 * </ul>
 * Every difference is a row of {@code docs/pure-compile-parity-ledger.tsv} and the ledger holds nothing else, row for
 * row in the measure's order (by test, then id). A row that names a row of {@code docs/register/} in a fifth column is
 * a difference the user ruled; any other row nobody has ruled: a defect to fix, or a difference still to bring to the
 * user. A fix removes its rows (the test fails until it does: "parity reached").
 *
 * <p>The counts are pinned and only go down ({@code tools/guards/shrink_only.py} watches them): one raised needs a dated
 * note here naming the task. It runs in {@code //parser-equivalence:parser_parity} with the other parity classes.
 */
final class PureCompileParityTest {

    /** Models legend-pure refuses and lite compiles, no ruling. Down-only. */
    // 400 (2026-12-21): the measure's first count, the harvest of legend-pure 5.99.0's compile tests (the PURE edition's
    // measure, the user's program: lite's legend-pure edition holds every compile check legend-pure holds)
    // 373 (2026-12-22): main merged with legend-engine's checks (PR #407): 33 leave, and 6 come that lite's own gaps hid
    // (a milestoned property with no date, a body no longer refused for a gap)
    // 221 (2026-12-22): the root package's names are declarations and its functions' bodies typed: 164 leave, 12 come (a
    // body refused before for its name alone, compiled now where legend-pure refuses it for its own reason)
    // 180 (2026-12-22): legend-pure's rules of a milestoned class (a hierarchy's stereotypes, the dates of all() and of a
    // read): its 41 rows leave
    // 158 (2026-12-23): main merged with the rules both upstream compilers hold (PR #440): 22 leave
    private static final int MISSING_CHECKS = 158;

    /** Models legend-pure compiles and lite refuses, no ruling. Down-only. */
    // 142 (2026-12-21): the measure's first count (23 fewer than the first try's 165: the snapshot's platform rule,
    // fixed before the measure landed, now holds a declaration after a closing brace or a ";" and an instance whose
    // parenthesis opens on the next line, PureCompileSnapshot.PLATFORM: they are platform rows)
    // 135 (2026-12-22): the same merge: 8 leave, 1 comes (an aggregation-aware mapping whose function is deleted)
    // 126 (2026-12-22): the same change: 35 leave, 26 come, bodies the typer reads for the first time (a column
    // specification's inferred type, a type parameter an if or a lambda leaves open, getAll of a class in a variable)
    // 124 (2026-12-22): an extent of a class given as a value is a gap of lite's, no error of the model: 2 leave
    private static final int TURNED_AWAY = 124;

    /** Models lite answers with a throw that is no compile error. Down-only. */
    // 0 (2026-12-21): the measure's first count
    private static final int CRASHES = 0;

    /** Rows that are a difference the user ruled, each naming its register row. A row more is a ruling more. */
    // 4 (2026-12-23): a milestoning block's key after a missing comma, which legend-pure's parser drops with no message
    // and lite refuses (milestoning-block-comma, PR #440)
    private static final int RULED = 4;

    /** The fewest plain rows judged: a harvest that lost its compile tests fails here, never reads as parity. */
    // 1,700 (2026-12-21): the first harvest's 1,730 plain rows, less a margin for a bump's small moves
    private static final int JUDGED_FLOOR = 1700;

    /** The rows counted apart, by the snapshot's rule (PureCompileSnapshot): exact, moved only by a re-harvest. */
    // 229 (2026-12-21): the first harvest's; lite answers 141 of them otherwise than legend-pure (140 turned away, 1
    // missing check)
    private static final int PLATFORM_ROWS = 229;
    // 178 (2026-12-21): the first harvest's; lite answers 51 of them otherwise (39 missing checks, 11 turned away, 1
    // crash), and 134 of them legend-pure itself answers otherwise when compiled outside its test's repositories
    private static final int REPOSITORY_ROWS = 178;

    private static final String LEDGER = "pure-compile-parity-ledger";

    /** The first line of the snapshot (PureCompileSnapshot.HEADER_PREFIX, its writer's: the harvest's program is not
     *  on this test's class path). */
    private static final String HEADER_PREFIX = "# legend-pure=";

    /** A source of a model: its id in legend-pure's runtime and its text. */
    record Source(String id, String text) {
    }

    /** A row of the snapshot. */
    record Row(String id, String category, String origin, String verdict, String answer, List<Source> sources) {
    }

    /** A measured difference: the ledger's first four columns. */
    private record Difference(String id, String kind, String origin, String pure) {
        String row() {
            return id + "\t" + kind + "\t" + origin + "\t" + pure;
        }
    }

    /** A committed row: what it says is measured, and the register row that rules it, or none. */
    private record Committed(String measured, String ruling) {
        String line() {
            return ruling.isEmpty() ? measured : measured + "\t" + ruling;
        }
    }

    @Test
    void liteAnswersLegendPuresCompileTestsAsItDoes() throws Exception {
        List<Row> rows = rows();
        List<Difference> measured = new ArrayList<>();
        Map<String, int[]> apart = new TreeMap<>();
        StringBuilder apartRows = new StringBuilder();
        int judged = 0;
        for (Row row : rows) {
            if (!row.category().equals("plain")) {
                int[] counts = apart.computeIfAbsent(row.category(), c -> new int[2]);
                counts[0]++;
                String kind = kind(row);
                if (kind != null) {
                    counts[1]++;
                    apartRows.append(new Difference(row.id(), kind, origin(row.origin()), row.answer()).row())
                            .append('\t').append(row.category()).append('\n');
                }
                continue;
            }
            judged++;
            String kind = kind(row);
            if (kind != null) {
                measured.add(new Difference(row.id(), kind, origin(row.origin()), row.answer()));
            }
        }
        measured.sort(Comparator.comparing(Difference::origin).thenComparing(Difference::id));

        Map<String, Committed> committed = new LinkedHashMap<>();
        List<String> twice = new ArrayList<>();
        for (String line : Files.readAllLines(com.legend.testing.ProgramPaths.file("ledger." + LEDGER))) {
            if (!line.startsWith("#") && !line.isBlank()) {
                String[] columns = line.split("\t", -1);
                Committed row = new Committed(String.join("\t", List.of(columns).subList(0, Math.min(4, columns.length))),
                        columns.length > 4 ? columns[4] : "");
                if (committed.put(columns[0], row) != null) {
                    twice.add(columns[0]);
                }
            }
        }
        Map<String, Difference> now = new LinkedHashMap<>();
        measured.forEach(d -> now.put(d.id(), d));
        // the measured rows, each with the ruling its committed row names: the ledger's rows as they should stand
        Files.writeString(com.legend.testing.TestOutputs.file(LEDGER + ".tsv"),
                measured.stream().map(d -> new Committed(d.row(), ruling(committed, d.id())).line())
                        .reduce("", (text, row) -> text + row + "\n"), StandardCharsets.UTF_8);
        Files.writeString(com.legend.testing.TestOutputs.file("pure-compile-parity-apart.tsv"), apartRows.toString(),
                StandardCharsets.UTF_8);

        List<String> appeared = now.keySet().stream().filter(id -> !committed.containsKey(id))
                .map(id -> now.get(id).row()).toList();
        List<String> fixed = committed.keySet().stream()
                .filter(id -> !now.containsKey(id) && committed.get(id).ruling().isEmpty())
                .map(id -> committed.get(id).line()).sorted().toList();
        List<String> ruledNoMore = committed.keySet().stream()
                .filter(id -> !now.containsKey(id) && !committed.get(id).ruling().isEmpty())
                .map(id -> committed.get(id).line()).sorted().toList();
        List<String> changed = now.keySet().stream()
                .filter(id -> committed.containsKey(id) && !committed.get(id).measured().equals(now.get(id).row()))
                .map(id -> now.get(id).row()).toList();
        List<Difference> unruled = measured.stream().filter(d -> ruling(committed, d.id()).isEmpty()).toList();
        int finalJudged = judged;
        String apartCounts = apart.entrySet().stream()
                .map(e -> e.getKey() + " " + e.getValue()[0] + " rows, " + e.getValue()[1] + " differing")
                .reduce((a, b) -> a + "; " + b).orElse("none");
        assertAll(
                () -> assertTrue(finalJudged >= JUDGED_FLOOR, "only " + finalJudged + " plain models judged: the"
                        + " snapshot lost legend-pure's compile tests"),
                () -> assertEquals(List.of(), twice, "ids with two rows in docs/" + LEDGER + ".tsv"),
                () -> assertEquals(List.of(), appeared, "new differences from legend-pure: fix them, or bring them"
                        + " to the user; one the user rules gets its row of docs/register/, named in a fifth column of"
                        + " its row of docs/" + LEDGER + ".tsv"),
                () -> assertEquals(List.of(), fixed, "parity reached: remove these rows from docs/" + LEDGER
                        + ".tsv and lower the pin"),
                () -> assertEquals(List.of(), ruledNoMore, "a difference the user ruled no longer holds (lite answers"
                        + " these models as legend-pure does): the register row each names has moved, which is the"
                        + " user's to say"),
                () -> assertEquals(List.of(), changed, "rows of docs/" + LEDGER + ".tsv that no longer say what is"
                        + " measured (the kind, the test or legend-pure's answer): rewrite them as below"),
                () -> assertEquals(new ArrayList<>(now.keySet()), new ArrayList<>(committed.keySet()), "the rows of"
                        + " docs/" + LEDGER + ".tsv in the measure's order (by test, then id): the test's output file"
                        + " has them so"),
                () -> assertEquals(MISSING_CHECKS, count(unruled, "missing-check"), "missing checks: re-pin (down"
                        + " only)"),
                () -> assertEquals(TURNED_AWAY, count(unruled, "turned-away"), "valid models turned away: re-pin"
                        + " (down only)"),
                () -> assertEquals(CRASHES, count(unruled, "crash"), "crashes: re-pin (down only)"),
                () -> assertEquals(RULED, measured.size() - unruled.size(), "ruled differences: a row more is a"
                        + " ruling more, the user's"),
                () -> assertEquals(PLATFORM_ROWS, apart.getOrDefault("platform", new int[2])[0], "platform rows ("
                        + apartCounts + "): moved only by a re-harvest"),
                () -> assertEquals(REPOSITORY_ROWS, apart.getOrDefault("repository", new int[2])[0], "repository"
                        + " rows (" + apartCounts + "): moved only by a re-harvest"));
    }

    /**
     * THE JOIN KEEPS EACH SOURCE'S IMPORTS (probed 2026-12-21, before the measure's first count): a model whose second
     * source names a class only the first source's import reaches is refused, as legend-pure refuses it ("has not been
     * defined"); with the import in the second source too, it compiles. If lite's imports ever reached past their
     * section, the join would compile what legend-pure refuses, and this fails before the measure misreads it.
     */
    @Test
    void eachSourceKeepsItsOwnImports() {
        Source declares = new Source("first.pure", lines("import p::*;", "Class p::Thing", "{", "}"));
        Source uses = new Source("second.pure", lines("Class q::User", "{", "  thing: Thing[1];", "}"));
        Source importsToo = new Source("second.pure", lines("import p::*;", "Class q::User", "{", "  thing: Thing[1];",
                "}"));
        String leaking = join(List.of(declares, uses));
        String own = join(List.of(declares, importsToo));
        assertAll(
                () -> assertTrue(!Compiler.compileFailures(leaking, Edition.PURE).isEmpty(), "an import reached the"
                        + " next source's section:\n" + leaking),
                () -> assertEquals(List.of(), messages(Compiler.compileFailures(own, Edition.PURE)), own));
    }

    /** Lite's kind of difference with legend-pure on a row, or null when they agree. A crash is a throw no compile
     *  error: out of the compile, or listed as a body's failure (the body check lists whatever a body's typing throws,
     *  a compiler bug's throw with the model's errors), whatever legend-pure answers. */
    private static String kind(Row row) {
        String lite;
        try {
            List<RuntimeException> failures = Compiler.compileFailures(join(row.sources()), Edition.PURE);
            if (failures.stream().anyMatch(e -> !(e instanceof com.legend.error.LegendCompileException
                    || e instanceof com.legend.error.NotImplementedException))) {
                return "crash";
            }
            lite = failures.isEmpty() ? "compiles" : "refuses";
        } catch (RuntimeException | StackOverflowError e) {
            return "crash";
        }
        return row.verdict().equals("refuses") && lite.equals("compiles") ? "missing-check"
                : row.verdict().equals("compiles") && lite.equals("refuses") ? "turned-away"
                : null;
    }

    /** The model's one text: its sources in order, each opening a section of its own. */
    static String join(List<Source> sources) {
        StringBuilder text = new StringBuilder();
        for (Source source : sources) {
            if (text.length() > 0) {
                text.append('\n');
            }
            if (!source.text().stripLeading().startsWith("###")) {
                text.append("###Pure\n");
            }
            text.append(source.text());
        }
        return text.toString();
    }

    /** The snapshot's rows, as loud as the engine snapshot's reader: absent, or harvested from another release than
     *  the pins name, fails; so do two rows of one id. */
    static List<Row> rows() throws Exception {
        Path p = com.legend.testing.ProgramPaths.file("pe.pure.fixtures");
        List<String> lines = Files.readAllLines(p, StandardCharsets.UTF_8);
        if (lines.isEmpty() || !lines.get(0).startsWith(HEADER_PREFIX)) {
            throw new IllegalStateException("the legend-pure compile snapshot " + p + " has no '" + HEADER_PREFIX
                    + "<release>' header line");
        }
        String harvested = lines.get(0).substring(HEADER_PREFIX.length()).strip();
        if (!harvested.equals(RefereePins.pureRelease())) {
            throw new IllegalStateException("the legend-pure compile snapshot was harvested from legend-pure "
                    + harvested + " but release.MODULE.bazel pins " + RefereePins.pureRelease() + ": re-harvest,"
                    + " bazel run //parser-equivalence:update_generated");
        }
        var json = new com.fasterxml.jackson.databind.ObjectMapper();
        List<Row> out = new ArrayList<>();
        Map<String, String> ids = new LinkedHashMap<>();
        for (String line : lines.subList(1, lines.size())) {
            if (line.isBlank()) {
                continue;
            }
            var node = json.readTree(line);
            List<Source> sources = new ArrayList<>();
            node.get("sources").forEach(s -> sources.add(new Source(s.get("id").asText(), s.get("text").asText())));
            String verdict = node.get("verdict").asText();
            // a refusal's message is the fresh compile's; a row whose verdict turned on its test's runtime has none
            String answer = !node.hasNonNull("exception") ? verdict
                    : oneLine(node.get("exception").asText() + ": " + node.get("info").asText()
                            + (node.hasNonNull("at") ? " (" + node.get("at").asText() + ")" : ""));
            Row row = new Row(node.get("id").asText(), node.get("category").asText(), node.get("origin").asText(),
                    verdict, answer, sources);
            if (ids.put(row.id(), row.origin()) != null) {
                throw new IllegalStateException("two rows of the legend-pure compile snapshot share the id " + row.id());
            }
            out.add(row);
        }
        return out;
    }

    /** The register row the committed ledger names for {@code id}, or none. */
    private static String ruling(Map<String, Committed> committed, String id) {
        Committed row = committed.get(id);
        return row == null ? "" : row.ruling();
    }

    private static int count(List<Difference> differences, String kind) {
        return (int) differences.stream().filter(d -> d.kind().equals(kind)).count();
    }

    /** The legend-pure test a row came from, as {@code Class#method} without its package. */
    private static String origin(String recorded) {
        int hash = recorded.indexOf('#');
        int dot = recorded.lastIndexOf('.', hash < 0 ? recorded.length() : hash);
        return recorded.substring(dot + 1);
    }

    private static List<String> messages(List<RuntimeException> failures) {
        return failures.stream().map(e -> String.valueOf(e.getMessage())).toList();
    }

    private static String lines(String... lines) {
        return String.join("\n", lines) + "\n";
    }

    private static String oneLine(String text) {
        return text.replace('\t', ' ').replace('\r', ' ').replace('\n', ' ');
    }
}
