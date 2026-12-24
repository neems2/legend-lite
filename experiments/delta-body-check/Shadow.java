// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

import com.legend.Compiler;
import com.legend.compiler.spec.edition.Edition;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.TreeMap;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * SPIKE: the shadow check of the edit-time delta of the body check. A stream of random single edits of a model's
 * text; after each, the delta check (state kept from the check before) and the full check, their failures compared
 * exactly as the door words them. Usage: Shadow <model.pure> <edits> <seed> [kind,kind...]
 */
public final class Shadow {

    record Block(String kind, int from, int to) {
    }

    static final Pattern TOP = Pattern.compile("^(Class|Association|Enum|function|Mapping|Database|Profile)\\b.*");
    static final Pattern PROPERTY = Pattern.compile("^(\\s+)(\\w+)(\\s*:\\s*)([\\w:]+)\\[([^\\]]+)\\];\\s*$");
    static final Pattern IDENT = Pattern.compile("[A-Za-z_]\\w{2,}");
    static final Pattern INT = Pattern.compile("(?<![\\w.'])\\d+(?![\\w.'])");
    static final Pattern STR = Pattern.compile("'[^']*'");
    static final String[] PRIMITIVES = {"String", "Integer", "Float", "Boolean", "StrictDate", "Decimal", "DateTime"};
    static final String[] MULTS = {"1", "0..1", "*", "1..*"};

    final Random rnd;
    int fresh;

    Shadow(long seed) {
        rnd = new Random(seed);
    }

    static List<Block> blocks(List<String> lines) {
        List<Block> out = new ArrayList<>();
        String kind = null;
        int from = -1;
        for (int i = 0; i <= lines.size(); i++) {
            String l = i < lines.size() ? lines.get(i) : "###end";
            Matcher m = TOP.matcher(l);
            boolean top = m.matches();
            if (top || l.startsWith("###")) {
                if (kind != null) {
                    int to = i;
                    // comments and blanks above the next element are the next element's
                    while (to > from + 1 && (lines.get(to - 1).isBlank() || lines.get(to - 1).startsWith("//"))) {
                        to--;
                    }
                    out.add(new Block(kind, from, to));
                }
                kind = top ? m.group(1) : null;
                from = i;
            }
        }
        return out;
    }

    Block pick(List<Block> blocks, String kind) {
        List<Block> of = blocks.stream().filter(b -> b.kind.equals(kind)).toList();
        return of.isEmpty() ? null : of.get(rnd.nextInt(of.size()));
    }

    static String nameOf(List<String> lines, Block b) {
        Matcher m = Pattern.compile("^\\w+\\s+([\\w:]+)").matcher(lines.get(b.from));
        return m.find() ? m.group(1) : null;
    }

    /** A line of {@code b} matching {@code p}, or -1. */
    int line(List<String> lines, Block b, Pattern p) {
        List<Integer> hits = new ArrayList<>();
        for (int i = b.from + 1; i < b.to; i++) {
            if (p.matcher(lines.get(i)).find() && !lines.get(i).trim().startsWith("//")) {
                hits.add(i);
            }
        }
        return hits.isEmpty() ? -1 : hits.get(rnd.nextInt(hits.size()));
    }

    /** One token of the line changed: a name broken, a number or a string changed, an operator swapped. */
    String mutateTokens(String l) {
        for (int tries = 0; tries < 6; tries++) {
            int how = rnd.nextInt(5);
            if (how == 0) {
                List<int[]> ids = spans(IDENT, l);
                if (!ids.isEmpty()) {
                    int[] s = ids.get(rnd.nextInt(ids.size()));
                    return l.substring(0, s[1]) + "Qz" + l.substring(s[1]);
                }
            } else if (how == 1) {
                List<int[]> ns = spans(INT, l);
                if (!ns.isEmpty()) {
                    int[] s = ns.get(rnd.nextInt(ns.size()));
                    return l.substring(0, s[0]) + (Long.parseLong(l.substring(s[0], s[1])) + 1) + l.substring(s[1]);
                }
            } else if (how == 2) {
                List<int[]> ss = spans(STR, l);
                if (!ss.isEmpty()) {
                    int[] s = ss.get(rnd.nextInt(ss.size()));
                    return l.substring(0, s[1] - 1) + "x" + l.substring(s[1] - 1);
                }
            } else if (how == 3) {
                String[][] swaps = {{" == ", " != "}, {" + ", " - "}, {" && ", " || "}, {" > ", " < "}, {" and ", " or "},
                        {" = ", " <> "}};
                String[] sw = swaps[rnd.nextInt(swaps.length)];
                if (l.contains(sw[0])) {
                    return l.replaceFirst(Pattern.quote(sw[0]), Matcher.quoteReplacement(sw[1]));
                }
            } else {
                // two names of the line swapped: both exist, the meaning differs
                List<int[]> ids = spans(IDENT, l);
                if (ids.size() >= 2) {
                    int a = rnd.nextInt(ids.size());
                    int b = rnd.nextInt(ids.size());
                    if (a != b) {
                        int[] x = ids.get(Math.min(a, b));
                        int[] y = ids.get(Math.max(a, b));
                        return l.substring(0, x[0]) + l.substring(y[0], y[1]) + l.substring(x[1], y[0])
                                + l.substring(x[0], x[1]) + l.substring(y[1]);
                    }
                }
            }
        }
        return l + " ";
    }

    static List<int[]> spans(Pattern p, String l) {
        List<int[]> out = new ArrayList<>();
        int comment = l.indexOf("//");
        Matcher m = p.matcher(l);
        while (m.find()) {
            if (comment < 0 || m.start() < comment) {
                out.add(new int[] {m.start(), m.end()});
            }
        }
        return out;
    }

    static final String[] KINDS = {"renameProperty", "propertyType", "propertyMultiplicity", "deleteClass", "addClass",
            "addClassSameSimpleName", "renameClass", "superclass", "deleteAssociation", "addAssociation",
            "associationEnd", "mappingLine", "mappingDeleteLine", "mappingJoinRef", "mappingFilter", "mappingInclude",
            "mappingMainTable", "dbJoin", "dbFilter", "dbColumn", "dbDeleteJoin", "dbInclude", "functionBody",
            "functionSignature", "addOverload", "deleteFunction", "enumValue", "classBodyLine", "positionOnly",
            "deleteMapping", "enumMappingLine"};

    /** {@code lines} with one edit of {@code kind}; null when the model has nowhere to make it. */
    List<String> edit(List<String> lines, String kind) {
        List<String> out = new ArrayList<>(lines);
        List<Block> bs = blocks(lines);
        switch (kind) {
            case "renameProperty", "propertyType", "propertyMultiplicity" -> {
                Block b = pick(bs, "Class");
                int i = b == null ? -1 : line(lines, b, PROPERTY);
                if (i < 0) {
                    return null;
                }
                Matcher m = PROPERTY.matcher(lines.get(i));
                m.matches();
                String name = m.group(2);
                String type = m.group(4);
                String mult = m.group(5);
                if (kind.equals("renameProperty")) {
                    name = name + "Zz";
                } else if (kind.equals("propertyType")) {
                    String t;
                    do {
                        t = rnd.nextInt(4) == 0 ? nameOf(lines, pick(bs, rnd.nextBoolean() ? "Class" : "Enum"))
                                : PRIMITIVES[rnd.nextInt(PRIMITIVES.length)];
                    } while (t == null || t.equals(type));
                    type = t;
                } else {
                    String mu;
                    do {
                        mu = MULTS[rnd.nextInt(MULTS.length)];
                    } while (mu.equals(mult));
                    mult = mu;
                }
                out.set(i, m.group(1) + name + m.group(3) + type + "[" + mult + "];");
            }
            case "deleteClass", "deleteAssociation", "deleteFunction", "deleteMapping" -> {
                Block b = pick(bs, kind.equals("deleteClass") ? "Class" : kind.equals("deleteAssociation")
                        ? "Association" : kind.equals("deleteFunction") ? "function" : "Mapping");
                if (b == null) {
                    return null;
                }
                for (int i = b.to - 1; i >= b.from; i--) {
                    out.remove(i);
                }
            }
            case "addClass", "addClassSameSimpleName" -> {
                Block at = pick(bs, "Class");
                Block other = pick(bs, "Class");
                if (at == null) {
                    return null;
                }
                String pkg = nameOf(lines, at).replaceFirst("::[^:]+$", "");
                String otherName = nameOf(lines, other);
                String simple = kind.equals("addClass") ? "FuzzNew" + (fresh++)
                        : otherName.substring(otherName.lastIndexOf(':') + 1);
                if ((pkg + "::" + simple).equals(otherName)) {
                    return null;
                }
                out.addAll(at.from, List.of("Class " + pkg + "::" + simple, "{", "   fuzzA: String[1];",
                        "   fuzzB: " + otherName + "[0..1];", "}", ""));
            }
            case "renameClass" -> {
                Block b = pick(bs, "Class");
                if (b == null) {
                    return null;
                }
                String n = nameOf(lines, b);
                out.set(b.from, lines.get(b.from).replaceFirst(Pattern.quote(n), n + "Rn"));
            }
            case "superclass" -> {
                Block b = pick(bs, "Class");
                Block sup = pick(bs, "Class");
                if (b == null || b == sup) {
                    return null;
                }
                String l = lines.get(b.from);
                if (l.contains(" extends ")) {
                    out.set(b.from, rnd.nextBoolean() ? l.replaceFirst(" extends .*$", "")
                            : l.replaceFirst(" extends .*$", " extends " + nameOf(lines, sup)));
                } else {
                    out.set(b.from, l.replaceFirst("\\s*$", "") + " extends " + nameOf(lines, sup));
                }
            }
            case "addAssociation" -> {
                Block a = pick(bs, "Class");
                Block c = pick(bs, "Class");
                Block at = pick(bs, "Association");
                if (a == null || at == null) {
                    return null;
                }
                String pkg = nameOf(lines, at).replaceFirst("::[^:]+$", "");
                int n = fresh++;
                out.addAll(at.from, List.of("Association " + pkg + "::FuzzAssoc" + n, "{",
                        "   fuzzLeft" + n + ": " + nameOf(lines, a) + "[*];",
                        "   fuzzRight" + n + ": " + nameOf(lines, c) + "[0..1];", "}", ""));
            }
            case "associationEnd" -> {
                Block b = pick(bs, "Association");
                int i = b == null ? -1 : line(lines, b, PROPERTY);
                if (i < 0) {
                    return null;
                }
                Matcher m = PROPERTY.matcher(lines.get(i));
                m.matches();
                int how = rnd.nextInt(3);
                String name = how == 0 ? m.group(2) + "Zz" : m.group(2);
                String type = how == 1 ? nameOf(lines, pick(bs, "Class")) : m.group(4);
                String mult = how == 2 ? (m.group(5).equals("*") ? "0..1" : "*") : m.group(5);
                out.set(i, m.group(1) + name + m.group(3) + type + "[" + mult + "];");
            }
            case "mappingLine", "mappingDeleteLine", "enumMappingLine" -> {
                Block b = pick(bs, "Mapping");
                int i = b == null ? -1 : line(lines, b, kind.equals("enumMappingLine")
                        ? Pattern.compile("^\\s+\\w+\\s*:\\s*\\[") : Pattern.compile("^\\s+\\w+\\s*:.*[A-Z_]{2,}\\."));
                if (i < 0) {
                    return null;
                }
                if (kind.equals("mappingDeleteLine")) {
                    // the line before loses its comma when the last property goes: left as written, both checks see it
                    out.remove(i);
                } else {
                    out.set(i, mutateTokens(lines.get(i)));
                }
            }
            case "mappingJoinRef" -> {
                Block b = pick(bs, "Mapping");
                int i = b == null ? -1 : line(lines, b, Pattern.compile("@\\w+"));
                int j = b == null ? -1 : line(lines, b, Pattern.compile("@\\w+"));
                if (i < 0) {
                    return null;
                }
                Matcher mi = Pattern.compile("@(\\w+)").matcher(lines.get(i));
                Matcher mj = Pattern.compile("@(\\w+)").matcher(lines.get(j));
                mi.find();
                mj.find();
                String to = rnd.nextBoolean() || i == j ? mi.group(1) + "Qz" : mj.group(1);
                out.set(i, lines.get(i).substring(0, mi.start(1)) + to + lines.get(i).substring(mi.end(1)));
            }
            case "mappingFilter", "mappingMainTable", "mappingInclude" -> {
                Block b = pick(bs, "Mapping");
                Pattern p = Pattern.compile(kind.equals("mappingFilter") ? "~filter|~distinct|~groupBy"
                        : kind.equals("mappingMainTable") ? "~mainTable|~primaryKey" : "^\\s+include ");
                int i = -1;
                for (int tries = 0; tries < 20 && i < 0; tries++) {
                    b = pick(bs, "Mapping");
                    i = b == null ? -1 : line(lines, b, p);
                }
                if (i < 0) {
                    return null;
                }
                if (kind.equals("mappingInclude") && rnd.nextBoolean()) {
                    Block other = pick(bs, "Mapping");
                    out.add(i, "   include " + nameOf(lines, other));
                } else if (rnd.nextInt(3) == 0) {
                    out.remove(i);
                } else {
                    out.set(i, mutateTokens(lines.get(i)));
                }
            }
            case "dbJoin", "dbFilter", "dbColumn", "dbDeleteJoin", "dbInclude" -> {
                Pattern p = Pattern.compile(kind.equals("dbJoin") || kind.equals("dbDeleteJoin") ? "^\\s+Join \\w+\\("
                        : kind.equals("dbFilter") ? "^\\s+Filter \\w+\\(" : kind.equals("dbInclude") ? "^\\s+include "
                        : "^\\s+\\w+\\s+(VARCHAR|INTEGER|INT|BIGINT|DATE|TIMESTAMP|DECIMAL|DOUBLE|FLOAT|BOOLEAN|BIT|CHAR|NUMERIC|SMALLINT|TINYINT)\\b");
                int i = -1;
                for (int tries = 0; tries < 20 && i < 0; tries++) {
                    Block b = pick(bs, "Database");
                    i = b == null ? -1 : line(lines, b, p);
                }
                if (i < 0) {
                    return null;
                }
                if (kind.equals("dbDeleteJoin") || (kind.equals("dbColumn") && rnd.nextInt(4) == 0)) {
                    out.remove(i);
                } else {
                    out.set(i, mutateTokens(lines.get(i)));
                }
            }
            case "functionBody" -> {
                Block b = pick(bs, "function");
                if (b == null || b.to - b.from < 4) {
                    return null;
                }
                int i = b.from + 2 + rnd.nextInt(b.to - b.from - 3);
                out.set(i, mutateTokens(lines.get(i)));
            }
            case "functionSignature" -> {
                Block b = pick(bs, "function");
                if (b == null) {
                    return null;
                }
                String l = lines.get(b.from);
                int how = rnd.nextInt(3);
                Matcher m = Pattern.compile("\\[([^\\]]+)\\]").matcher(l);
                List<int[]> ms = new ArrayList<>();
                while (m.find()) {
                    ms.add(new int[] {m.start(1), m.end(1)});
                }
                if (ms.isEmpty()) {
                    return null;
                }
                if (how == 0) {
                    int[] s = ms.get(rnd.nextInt(ms.size()));
                    String mu = l.substring(s[0], s[1]).equals("1") ? "*" : "1";
                    out.set(b.from, l.substring(0, s[0]) + mu + l.substring(s[1]));
                } else if (how == 1) {
                    Matcher t = Pattern.compile(":\\s*([\\w:]+)\\[").matcher(l);
                    if (!t.find()) {
                        return null;
                    }
                    String ty = PRIMITIVES[rnd.nextInt(PRIMITIVES.length)];
                    out.set(b.from, l.substring(0, t.start(1)) + ty + l.substring(t.end(1)));
                } else {
                    String n = nameOf(lines, b);
                    out.set(b.from, l.replaceFirst(Pattern.quote(n), n + "Rn"));
                }
            }
            case "addOverload" -> {
                Block b = pick(bs, "function");
                if (b == null || !lines.get(b.from).contains("(")) {
                    return null;
                }
                List<String> copy = new ArrayList<>(lines.subList(b.from, b.to));
                String l = copy.get(0);
                int open = l.indexOf('(');
                boolean none = l.charAt(open + 1) == ')';
                copy.set(0, l.substring(0, open + 1) + "fuzzExtra: String[1]" + (none ? "" : ", ") + l.substring(open + 1));
                copy.add("");
                out.addAll(b.from, copy);
            }
            case "enumValue" -> {
                Block b = pick(bs, "Enum");
                if (b == null || b.to - b.from < 4) {
                    return null;
                }
                int i = b.from + 2 + rnd.nextInt(b.to - b.from - 3);
                int how = rnd.nextInt(3);
                String l = lines.get(i);
                if (!l.matches("^\\s+\\w+,?\\s*$")) {
                    return null;
                }
                if (how == 0) {
                    out.set(i, l.replaceFirst("(\\w+)", "$1_ZZ"));
                } else if (how == 1) {
                    out.add(i, "   FUZZ_ADDED_" + (fresh++) + ",");
                } else if (l.trim().endsWith(",")) {
                    out.remove(i);
                } else {
                    return null;
                }
            }
            case "classBodyLine" -> {
                // a derived property's or a constraint's line: any line of a class that is no plain property
                Block b = null;
                int i = -1;
                Pattern body = Pattern.compile("\\$this|->|==|\\|");
                for (int tries = 0; tries < 60 && i < 0; tries++) {
                    b = pick(bs, "Class");
                    i = b == null ? -1 : line(lines, b, body);
                }
                if (i < 0) {
                    return null;
                }
                out.set(i, mutateTokens(lines.get(i)));
            }
            case "positionOnly" -> {
                Block b = bs.get(rnd.nextInt(bs.size()));
                out.addAll(b.from, List.of("// a comment the fuzzer wrote", ""));
            }
            default -> throw new IllegalArgumentException(kind);
        }
        return out.equals(lines) ? null : out;
    }

    static List<String> worded(List<RuntimeException> failures) {
        return failures.stream().map(e -> com.legend.server.LiteV1Api.refusal(e).json()).toList();
    }

    static final class Tally {
        int edits;
        int differences;
        int bothRaised;
        long fullNanos;
        long deltaNanos;
        long deltaCheckNanos;
        long units;
        long reused;
        int withFailures;
        int reachedBodies;
        long fast;
        int crossViolations;
        int bodyFailures;
        long failures;
    }

    public static void main(String[] args) throws Exception {
        String pristineText = Files.readString(Path.of(args[0]));
        int edits = Integer.parseInt(args[1]);
        long seed = Long.parseLong(args[2]);
        String[] kinds = args.length > 3 && !args[3].isEmpty() ? args[3].split(",") : KINDS;
        Path outDir = Path.of(args.length > 4 ? args[4] : "shadow-out");
        Files.createDirectories(outDir);
        Shadow fuzz = new Shadow(seed);
        List<String> pristine = List.of(pristineText.split("\n", -1));
        // warm both paths
        for (int i = 0; i < 6; i++) {
            Compiler.compileFailures(pristineText, Edition.LITE);
            Compiler.compileFailuresDelta(pristineText, Edition.LITE, new Compiler.DeltaCheck());
        }
        Compiler.DeltaCheck held = new Compiler.DeltaCheck();
        Compiler.compileFailuresDelta(pristineText, Edition.LITE, held);
        Map<String, Tally> tallies = new TreeMap<>();
        List<String> current = pristine;
        int differences = 0;
        int crossTotal = 0;
        Map<String, Integer> slow = new TreeMap<>();
        for (int n = 0; n < edits; n++) {
            String kind;
            List<String> next;
            // every other step goes back to the pristine text: the revert is an edit too
            if (current != pristine && fuzz.rnd.nextInt(3) != 0) {
                kind = "revert";
                next = pristine;
            } else {
                kind = kinds[fuzz.rnd.nextInt(kinds.length)];
                try {
                    next = fuzz.edit(current, kind);
                } catch (RuntimeException e) {
                    // an edit the text has no place for, after earlier edits: another is tried
                    next = null;
                }
                if (next == null) {
                    n--;
                    continue;
                }
            }
            String text = String.join("\n", next);
            Tally t = tallies.computeIfAbsent(kind, k -> new Tally());
            t.edits++;
            List<String> delta = null;
            List<String> full = null;
            String deltaRaised = null;
            String fullRaised = null;
            long t0 = System.nanoTime();
            try {
                delta = worded(Compiler.compileFailuresDelta(text, Edition.LITE, held));
            } catch (RuntimeException | StackOverflowError e) {
                deltaRaised = String.valueOf(e);
            }
            long t1 = System.nanoTime();
            try {
                full = worded(Compiler.compileFailures(text, Edition.LITE));
            } catch (RuntimeException | StackOverflowError e) {
                fullRaised = String.valueOf(e);
            }
            long t2 = System.nanoTime();
            t.deltaNanos += t1 - t0;
            t.fullNanos += t2 - t1;
            t.deltaCheckNanos += held.checkNanos;
            if (held.last != null && deltaRaised == null && held.checkNanos > 0) {
                t.units += held.last.unitsSeen;
                t.reused += held.last.unitsReused;
                t.fast += held.last.unitsFast;
                t.crossViolations += held.last.crossViolations.size();
                held.last.slowBecause.forEach((why, c) -> slow.merge(kind + ": " + why, c, Integer::sum));
                if (!held.last.crossViolations.isEmpty()) {
                    crossTotal += held.last.crossViolations.size();
                    System.out.println("CROSS-CHECK at edit " + n + " (" + kind + "): the fast path let "
                            + held.last.crossViolations.size() + " units stand that the answers say changed, e.g. "
                            + held.last.crossViolations.subList(0, Math.min(3, held.last.crossViolations.size())));
                    Path p = outDir.resolve("cross-" + seed + "-" + n + "-" + kind);
                    Files.createDirectories(p);
                    Files.writeString(p.resolve("model.pure"), text);
                    Files.writeString(p.resolve("before.pure"), String.join("\n", current));
                    Files.writeString(p.resolve("violations.txt"), String.join("\n", held.last.crossViolations));
                }
            }
            if (deltaRaised == null && held.checkNanos > 0) {
                t.reachedBodies++;
                if (delta != null && !delta.isEmpty()) {
                    t.bodyFailures++;
                }
            }
            if (full != null && !full.isEmpty()) {
                t.withFailures++;
                t.failures += full.size();
            }
            boolean same = deltaRaised != null || fullRaised != null
                    ? java.util.Objects.equals(deltaRaised, fullRaised) : delta.equals(full);
            if (deltaRaised != null && fullRaised != null) {
                t.bothRaised++;
            }
            if (!same) {
                t.differences++;
                differences++;
                Path p = outDir.resolve("diff-" + seed + "-" + n + "-" + kind);
                Files.createDirectories(p);
                Files.writeString(p.resolve("model.pure"), text);
                Files.writeString(p.resolve("before.pure"), String.join("\n", current));
                Files.writeString(p.resolve("delta.txt"), deltaRaised != null ? deltaRaised : String.join("\n", delta));
                Files.writeString(p.resolve("full.txt"), fullRaised != null ? fullRaised : String.join("\n", full));
                System.out.println("DIFFERENCE at edit " + n + " (" + kind + "): delta "
                        + (delta == null ? deltaRaised : delta.size() + " failures") + ", full "
                        + (full == null ? fullRaised : full.size() + " failures") + " -> " + p);
                // what the delta now holds may be wrong: start again from a full recording of this text
                held = new Compiler.DeltaCheck();
                try {
                    Compiler.compileFailuresDelta(text, Edition.LITE, held);
                } catch (RuntimeException | StackOverflowError e) {
                    // nothing held
                }
            }
            current = next;
            if ((n + 1) % 50 == 0) {
                System.out.println("... " + (n + 1) + " edits, " + differences + " differences, " + crossTotal
                        + " cross-check violations");
            }
        }
        System.out.println("kind | edits | differences | both raised | reached the body check | of those with body failures | with failures (mean count) | full ms | delta ms"
                + " | delta's check ms | units re-checked % | units stood by the fast path % | cross-check violations");
        Tally all = new Tally();
        for (Map.Entry<String, Tally> e : tallies.entrySet()) {
            Tally t = e.getValue();
            row(e.getKey(), t);
            all.edits += t.edits;
            all.differences += t.differences;
            all.bothRaised += t.bothRaised;
            all.fullNanos += t.fullNanos;
            all.deltaNanos += t.deltaNanos;
            all.deltaCheckNanos += t.deltaCheckNanos;
            all.units += t.units;
            all.reused += t.reused;
            all.withFailures += t.withFailures;
            all.reachedBodies += t.reachedBodies;
            all.fast += t.fast;
            all.crossViolations += t.crossViolations;
            all.bodyFailures += t.bodyFailures;
            all.failures += t.failures;
        }
        row("ALL", all);
        System.out.println("why units went the slow way (kind of edit: reason = units):");
        slow.forEach((why, c) -> System.out.println("   " + why + " = " + c));
        System.out.println("state held: " + (held.state == null ? 0 : held.state.units.size()) + " units");
    }

    static void row(String kind, Tally t) {
        System.out.printf("%s | %d | %d | %d | %d | %d | %d (%.1f) | %.0f | %.0f | %.0f | %.1f | %.1f | %d%n", kind, t.edits,
                t.differences, t.bothRaised, t.reachedBodies, t.bodyFailures, t.withFailures, t.withFailures == 0 ? 0.0 : (double) t.failures / t.withFailures,
                t.fullNanos / 1e6 / t.edits, t.deltaNanos / 1e6 / t.edits, t.deltaCheckNanos / 1e6 / t.edits,
                t.units == 0 ? 0.0 : 100.0 * (t.units - t.reused) / t.units,
                t.units == 0 ? 0.0 : 100.0 * t.fast / t.units, t.crossViolations);
    }
}
