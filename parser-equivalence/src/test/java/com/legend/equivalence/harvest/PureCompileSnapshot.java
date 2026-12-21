// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.equivalence.harvest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.legend.equivalence.RefereePins;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * GENERATES the legend-pure compile snapshot (parser-equivalence's {@code pure-compile-fixtures.jsonl}, 2026-12-21)
 * from the modules' harvest dumps ({@link PureCompileHarvest}), in the order given: a header naming legend-pure's
 * release, then one row a distinct model, in the order the harvest first compiled it.
 *
 * <pre>
 *   PureCompileSnapshot &lt;output&gt; &lt;dump&gt;...      -Doracle.pins  the pins the header is stamped with
 * </pre>
 *
 * <p>A row: {@code id} ({@code pure-fixture#} and the first 12 hex digits of the SHA-256 of its sources, each id and
 * text, in id order), {@code category}, {@code origin} (the test that first compiled it, {@code Class#method}),
 * {@code verdict} (legend-pure's in that test: {@code compiles} or {@code refuses}), and for a refusal the
 * {@code PureException}'s {@code exception} class, {@code info} and position ({@code at}: source id, line, column), then
 * {@code sources}, each id and text in the order the test created them.
 *
 * <p>THE ANSWER IS THE LEAST OF THE MODEL'S COMPILES ALONE ({@link PureCompileHarvest}'s replays): legend-pure reports
 * the first of a model's errors it meets, and which one can change from run to run; compiled again, alone, a model
 * answers the same every run but where two errors are met in an order of chance, and the least of its replays'
 * answers (by exception, info, position) settles those. Where some replay gives the test's verdict, the row's
 * exception, info and position are the least such answer's; where none does (the verdict turned on the test's runtime:
 * its code repositories, its extra source, what an earlier step left), the row keeps the test's verdict, names the
 * least verdict its replays gave ({@code replayed}) and carries no message.
 *
 * <p>THE CATEGORY, by a stated rule over the model's text and ids, never by lite's answer:
 * <ul>
 *   <li>{@code platform}: a source declares what only legend-pure's platform dialect writes: a declaration that
 *       starts a line, or follows the end of the one before it on the same line (after a {@code ;} or a closing
 *       brace, then blanks: legend-pure's tests join their texts without a line break), with {@code native function} or
 *       {@code native Class} (a test's own natives, which lite's platform declares itself), a {@code Primitive}
 *       declaration, or a top-level instance ({@code ^pkg::Type name (}, or {@code @} after the name, line breaks
 *       allowed before either);</li>
 *   <li>{@code repository}: otherwise, a source's id is a path in a code repository ({@code /test/model.pure}): its
 *       verdict may turn on the repositories' visibility rules, which lite's models do not have;</li>
 *   <li>{@code plain}: every other model.</li>
 * </ul>
 *
 * <p>DETERMINISTIC (two runs, the same bytes; docs/GENERATORS.md): a source id or text that holds a random UUID
 * ({@code compileTestSource(String)}'s {@code testSource_<uuid>.pure}, a test's random function name) has each of a
 * row's UUIDs rewritten, in the order they first appear, to a fixed token of the same length
 * ({@code uuid0001_0000_0000_0000_000000000000}), in its ids, texts, info and position alike (a column after it keeps
 * its place). A model the harvest saw legend-pure answer two ways (compiled once and refused once: a verdict that
 * turned on what an earlier test left in the runtime) is left out and named in the receipt: it has no one verdict.
 * A model with no source (a clean-up's compile after every source was deleted) is no model.
 */
public final class PureCompileSnapshot
{
    private PureCompileSnapshot()
    {
    }

    /** The first line of the snapshot: the legend-pure release it was harvested from (checked on every read). */
    public static final String HEADER_PREFIX = "# legend-pure=";

    private static final Pattern UUID = Pattern.compile(
            "[0-9a-f]{8}_[0-9a-f]{4}_[0-9a-f]{4}_[0-9a-f]{4}_[0-9a-f]{12}");

    /** The platform dialect's declarations, at the start of a line or after the end of the one before it (the
     *  category's rule above). The rule first held a line's start alone and an instance's name and parenthesis on
     *  one line, and 26 models were not platform rows: 25 whose natives, Primitive or instance follow a closing brace
     *  or a ";" (TestRelationTypeInference's, mostly; 24 counted plain, 1 repository), 1 whose instance opens its
     *  parenthesis on the next line (both fixed 2026-12-21, before the measure's first count landed). */
    private static final Pattern PLATFORM = Pattern.compile(
            "(?m)(?:^|[;}])[ \\t]*(?:native[ \\t]+(?:function|Class)\\b|Primitive[ \\t]+[\\w:]+|\\^[\\w:]+(?:[ \\t]*<[^>\\n]*>)?[ \\t]+\\w+\\s*[@(])");

    private record Row(String key, String origin, String verdict, String exception, String info, String at,
                       List<String[]> sources) {
    }

    /** The order a model's answers are told apart by: exception, info, position, each compared as text. */
    private static final Comparator<Row> LEAST = Comparator
            .comparing((Row r) -> String.valueOf(r.exception()))
            .thenComparing(r -> String.valueOf(r.info()))
            .thenComparing(r -> String.valueOf(r.at()));

    public static void main(String[] args) throws IOException
    {
        if (args.length < 2)
        {
            throw new IllegalArgumentException("usage: PureCompileSnapshot <output> <dump>...");
        }
        ObjectMapper json = new ObjectMapper();
        Map<String, Row> rows = new LinkedHashMap<>();
        Map<String, List<Row>> fresh = new LinkedHashMap<>();
        Map<String, String> unsteady = new TreeMap<>();
        int compiles = 0;
        int empty = 0;
        for (String dump : List.of(args).subList(1, args.length))
        {
            for (String line : Files.readAllLines(Path.of(dump), StandardCharsets.UTF_8))
            {
                if (line.isBlank())
                {
                    continue;
                }
                compiles++;
                Row row = normalized(json.readTree(line));
                if (row.sources().isEmpty())
                {
                    empty++;
                    continue;
                }
                if (row.origin().equals("(replay)"))
                {
                    fresh.computeIfAbsent(row.key(), k -> new ArrayList<>()).add(row);
                    continue;
                }
                Row first = rows.putIfAbsent(row.key(), row);
                if (first != null && !first.verdict().equals(row.verdict()))
                {
                    unsteady.put(row.key(), first.origin() + " " + first.verdict() + ", " + row.origin() + " "
                            + row.verdict());
                }
            }
        }
        StringBuilder out = new StringBuilder(HEADER_PREFIX + RefereePins.pureRelease() + "\n");
        Map<String, Integer> categories = new TreeMap<>();
        Map<String, Integer> verdicts = new TreeMap<>();
        int otherwise = 0;
        for (Row row : rows.values())
        {
            if (unsteady.containsKey(row.key()))
            {
                continue;
            }
            String category = category(row);
            categories.merge(category, 1, Integer::sum);
            verdicts.merge(row.verdict(), 1, Integer::sum);
            ObjectNode node = json.createObjectNode();
            node.put("id", id(row.key()));
            node.put("category", category);
            node.put("origin", row.origin());
            node.put("verdict", row.verdict());
            List<Row> replays = fresh.getOrDefault(row.key(), List.of());
            Row answer = replays.stream().filter(r -> r.verdict().equals(row.verdict())).min(LEAST).orElse(null);
            if (answer == null)
            {
                // the verdict turned on the test's runtime: the least of its replays' verdicts, named, and no message
                otherwise++;
                node.put("replayed", replays.stream().map(Row::verdict).min(Comparator.naturalOrder()).orElse("none"));
            }
            else if (answer.exception() != null)
            {
                node.put("exception", answer.exception());
                node.put("info", answer.info());
                if (answer.at() != null)
                {
                    node.put("at", answer.at());
                }
            }
            ArrayNode sources = node.putArray("sources");
            for (String[] source : row.sources())
            {
                sources.addObject().put("id", source[0]).put("text", source[1]);
            }
            out.append(json.writeValueAsString(node)).append('\n');
        }
        Files.writeString(Path.of(args[0]), out.toString(), StandardCharsets.UTF_8);
        System.out.printf(Locale.ROOT, "@@ %d compiles recorded, %d with no source; %d distinct models, %d answered"
                + " two ways and left out; written: %s, %s; %d answered otherwise when compiled fresh%n", compiles,
                empty, rows.size(), unsteady.size(), categories, verdicts, otherwise);
        unsteady.forEach((key, how) -> System.out.println("   two ways, left out: " + id(key) + " (" + how + ")"));
    }

    /** A dump line as a row: its UUIDs rewritten (see the class), its key the sources in id order. */
    private static Row normalized(JsonNode line)
    {
        Map<String, String> tokens = new LinkedHashMap<>();
        List<String[]> sources = new ArrayList<>();
        for (JsonNode source : line.get("sources"))
        {
            sources.add(new String[] {
                    fixed(source.get("id").asText(), tokens), fixed(source.get("text").asText(), tokens)});
        }
        String verdict = line.get("verdict").asText();
        String exception = text(line, "exception");
        String info = text(line, "info");
        String at = text(line, "at");
        TreeMap<String, String> byId = new TreeMap<>();
        for (String[] source : sources)
        {
            byId.put(source[0], source[1]);
        }
        StringBuilder key = new StringBuilder();
        byId.forEach((id, text) -> key.append(id.length()).append(':').append(id).append(text.length()).append(':')
                .append(text));
        return new Row(key.toString(), line.get("test").asText(), verdict, exception,
                info == null ? null : fixed(info, tokens), at == null ? null : fixed(at, tokens), sources);
    }

    private static String text(JsonNode line, String field)
    {
        JsonNode node = line.get(field);
        return node == null || node.isNull() ? null : node.asText();
    }

    /** {@code s} with each UUID rewritten to its row's fixed token (a UUID first seen gets the next one). */
    private static String fixed(String s, Map<String, String> tokens)
    {
        Matcher m = UUID.matcher(s);
        StringBuilder out = new StringBuilder();
        while (m.find())
        {
            String token = tokens.computeIfAbsent(m.group(), u -> String.format(Locale.ROOT,
                    "uuid%04d_0000_0000_0000_000000000000", tokens.size() + 1));
            m.appendReplacement(out, token);
        }
        m.appendTail(out);
        return out.toString();
    }

    private static String category(Row row)
    {
        for (String[] source : row.sources())
        {
            if (PLATFORM.matcher(source[1]).find())
            {
                return "platform";
            }
        }
        for (String[] source : row.sources())
        {
            if (source[0].startsWith("/"))
            {
                return "repository";
            }
        }
        return "plain";
    }

    /** A row's id: {@code pure-fixture#} and the first 12 hex digits of its key's SHA-256. */
    static String id(String key)
    {
        try
        {
            byte[] h = MessageDigest.getInstance("SHA-256").digest(key.getBytes(StandardCharsets.UTF_8));
            return "pure-fixture#" + HexFormat.of().formatHex(h).substring(0, 12);
        }
        catch (NoSuchAlgorithmException e)
        {
            throw new IllegalStateException(e);
        }
    }
}
