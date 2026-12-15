package com.legend.edge.wasm;

import com.legend.executionplan.ExecutionPlan;
import com.legend.json.Json;
import org.teavm.jso.JSBody;
import org.teavm.jso.JSExport;
import org.teavm.jso.JSObject;
import planner.Folded;

import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;

/**
 * A SPIKE (2026-12-15), not for merging: legend-engine's answer writer as a module of its own, with no planner in it.
 * Its exports take the plan half's answer (data) and the rows the host's database answered, and write the answer: the
 * two the engine module has, and one that takes the host's COLUMNS as they are (arrays of cells), not as JSON text.
 */
public final class WriterExports {

    private WriterExports() {
    }

    @JSExport
    public static String executeJsonAnswerOrError(String plan, String rows) {
        return Folded.http(() -> com.legend.edge.HostAnswers.jsonAnswer(plan, rows));
    }

    @JSExport
    public static String executeArrowAnswerOrError(String plan, String rows) {
        return Folded.http(() -> com.legend.edge.HostAnswers.arrowAnswer(plan, rows));
    }

    /**
     * The answer of rows handed as columns: {@code columns[i]} is the cells of the plan's i-th result column, and
     * {@code kinds} one letter a column for what its cells are in the host (n: a number, s: a text, b: a boolean,
     * i: an integer's digits as text, a 64-bit one). Each cell is read by the same rule the text's is
     * (RowDecode#cells), so the answer is the same.
     */
    @JSExport
    public static String executeJsonAnswerColumnsOrError(String plan, JSObject columns, String kinds, int rowCount) {
        return Folded.http(() -> com.legend.edge.HostAnswers.jsonAnswer(plan, (planColumns, sink) -> {
            int n = planColumns.size();
            JSObject[] cells = new JSObject[n];
            String[] names = new String[n];
            for (int i = 0; i < n; i++) {
                cells[i] = at(columns, i);
                names[i] = planColumns.get(i).name();
            }
            com.legend.result.HostRows.stream(new Iterator<Json.Node>() {
                private int r;

                @Override
                public boolean hasNext() {
                    return r < rowCount;
                }

                @Override
                public Json.Node next() {
                    LinkedHashMap<String, Json.Node> row = new LinkedHashMap<>();
                    for (int i = 0; i < n; i++) {
                        row.put(names[i], node(cells[i], r, kinds.charAt(i)));
                    }
                    r++;
                    return new Json.Obj(row);
                }
            }, planColumns, sink);
        }));
    }

    /** Where the time goes (a probe, never committed for merging): each stage alone, in milliseconds. */
    @JSExport
    public static String profile(String plan, JSObject columns, String kinds, int rowCount) {
        StringBuilder report = new StringBuilder();
        Json.Obj planned = Json.parseObject(plan);
        List<ExecutionPlan.Column> planColumns = com.legend.executionplan.PlanJson.readColumns(
                Json.toCompact(planned.get("resultColumns")));
        int n = planColumns.size();
        JSObject[] cells = new JSObject[n];
        String[] names = new String[n];
        for (int i = 0; i < n; i++) {
            cells[i] = at(columns, i);
            names[i] = planColumns.get(i).name();
        }
        long t = System.nanoTime();
        java.util.ArrayList<Json.Obj> rows = new java.util.ArrayList<>(rowCount);
        for (int r = 0; r < rowCount; r++) {
            LinkedHashMap<String, Json.Node> row = new LinkedHashMap<>();
            for (int i = 0; i < n; i++) {
                row.put(names[i], node(cells[i], r, kinds.charAt(i)));
            }
            rows.add(new Json.Obj(row));
        }
        t = lap(report, "cells out of JavaScript into row objects", t);
        double sum = 0;
        int chars = 0;
        for (int r = 0; r < rowCount; r++) {
            for (int i = 0; i < n; i++) {
                if (!isNull(cells[i], r)) {
                    if (kinds.charAt(i) == 'n') {
                        sum += number(cells[i], r);
                    } else {
                        chars += text(cells[i], r).length();
                    }
                }
            }
        }
        t = lap(report, "cells out of JavaScript, nothing built (" + (long) sum + chars + ")", t);
        int held = 0;
        for (Json.Obj row : rows) {
            held += com.legend.result.RowDecode.cells(row, planColumns).size();
        }
        t = lap(report, "RowDecode.cells of every row (" + held + ")", t);
        String answer = com.legend.edge.HostAnswers.jsonAnswer(plan,
                (cs, sink) -> com.legend.result.HostRows.stream(rows.iterator(), cs, sink)).json();
        t = lap(report, "decode, batch and write the answer (" + answer.length() + " chars)", t);
        java.util.ArrayList<String> digits = new java.util.ArrayList<>();
        int len = 0;
        for (int r = 0; r < rowCount; r++) {
            for (int i = 0; i < n; i++) {
                if (kinds.charAt(i) == 'n' && !isNull(cells[i], r)) {
                    len += Double.toString(number(cells[i], r)).length();
                }
            }
        }
        t = lap(report, "Double.toString of every number cell (" + len + " chars)", t);
        java.io.StringWriter out = new java.io.StringWriter();
        for (int r = 0; r < rowCount; r++) {
            for (int i = 0; i < n; i++) {
                out.write("{\"values\": [");
                out.write(',');
            }
        }
        int wrote = out.toString().length();
        t = lap(report, "StringWriter: two writes a cell (" + wrote + " chars)", t);
        StringBuilder sb = new StringBuilder();
        for (int r = 0; r < rowCount; r++) {
            for (int i = 0; i < n; i++) {
                sb.append("{\"values\": [");
                sb.append(',');
            }
        }
        wrote = sb.toString().length();
        t = lap(report, "StringBuilder: two appends a cell (" + wrote + " chars)", t);
        return report.toString();
    }

    /** The real writer's stages, each alone (a probe). */
    @JSExport
    public static String profile2(String plan, JSObject columns, String kinds, int rowCount) {
        StringBuilder report = new StringBuilder();
        try {
            Json.Obj planned = Json.parseObject(plan);
            List<ExecutionPlan.Column> planColumns = com.legend.executionplan.PlanJson.readColumns(
                    Json.toCompact(planned.get("resultColumns")));
            int n = planColumns.size();
            JSObject[] cells = new JSObject[n];
            String[] names = new String[n];
            for (int i = 0; i < n; i++) {
                cells[i] = at(columns, i);
                names[i] = planColumns.get(i).name();
            }
            java.util.ArrayList<List<Object>> decoded = new java.util.ArrayList<>(rowCount);
            for (int r = 0; r < rowCount; r++) {
                LinkedHashMap<String, Json.Node> row = new LinkedHashMap<>();
                for (int i = 0; i < n; i++) {
                    row.put(names[i], node(cells[i], r, kinds.charAt(i)));
                }
                decoded.add(com.legend.result.RowDecode.cells(new Json.Obj(row), planColumns));
            }
            long t = System.nanoTime();
            java.util.ArrayList<com.legend.result.Batch> batches = new java.util.ArrayList<>();
            com.legend.result.Batcher batcher = new com.legend.result.Batcher(planColumns, new com.legend.result.ResultSink() {
                @Override
                public void columns(List<ExecutionPlan.Column> cs) {
                }

                @Override
                public void batch(com.legend.result.Batch b) {
                    batches.add(b);
                }

                @Override
                public void end() {
                }
            }, com.legend.result.Batcher.DEFAULT_CAPACITY);
            batcher.start();
            for (List<Object> row : decoded) {
                batcher.row(row);
            }
            batcher.end();
            t = lap(report, "fill: decoded rows into " + batches.size() + " batches", t);
            String answer = com.legend.edge.HostAnswers.jsonAnswer(plan, (cs, sink) -> {
                sink.columns(cs);
                for (com.legend.result.Batch b : batches) {
                    sink.batch(b);
                }
                sink.end();
            }).json();
            t = lap(report, "write: the batches through the real writer (" + answer.length() + " chars)", t);
            int held = 0;
            for (com.legend.result.Batch b : batches) {
                for (int r = 0; r < b.size(); r++) {
                    for (int i = 0; i < n; i++) {
                        if (b.get(r, i) != null) {
                            held++;
                        }
                    }
                }
            }
            t = lap(report, "batch.get of every cell (" + held + " not null)", t);
            for (int i = 0; i < n; i++) {
                StringBuilder sb = new StringBuilder();
                Json.Writer w = Json.compactWriter(sb);
                ExecutionPlan.Column c = planColumns.get(i);
                w.beginArray();
                for (com.legend.result.Batch b : batches) {
                    for (int r = 0; r < b.size(); r++) {
                        com.legend.edge.Presenter.writeEngine(w, b.get(r, i), c);
                    }
                }
                w.endArray();
                t = lap(report, "writeEngine of column " + c.name() + " (" + c.type() + "; " + sb.length() + " chars)", t);
            }
            StringBuilder sb = new StringBuilder();
            for (int r = 0; r < rowCount; r++) {
                sb.append((long) r * 7919L).append(',');
            }
            t = lap(report, "StringBuilder.append(long) x" + rowCount + " (" + sb.length() + " chars)", t);
            sb = new StringBuilder();
            for (int r = 0; r < rowCount; r++) {
                sb.append(Long.toString((long) r * 7919L)).append(',');
            }
            t = lap(report, "Long.toString then append x" + rowCount + " (" + sb.length() + " chars)", t);
            sb = new StringBuilder();
            for (List<Object> row : decoded) {
                if (row.get(1) instanceof String text) {
                    sb.append('"');
                    Json.escapeTo(sb, text, false);
                    sb.append('"');
                }
            }
            t = lap(report, "Json.escapeTo of one text column (" + sb.length() + " chars)", t);
            sb = new StringBuilder();
            for (List<Object> row : decoded) {
                if (row.get(1) instanceof String text) {
                    sb.append('"').append(text).append('"');
                }
            }
            t = lap(report, "plain append of the same text column (" + sb.length() + " chars)", t);
            double sum = 0;
            for (List<Object> row : decoded) {
                if (row.get(3) instanceof Double d) {
                    sum += d;
                }
            }
            t = lap(report, "instanceof Double and unbox, one column (" + (long) sum + ")", t);
        } catch (java.io.IOException | RuntimeException e) {
            report.append("FAILED: ").append(e);
        }
        return report.toString();
    }

    /** PARK-23's measure: {@code count} random doubles (random bits, all of 16 or 17 digits) written, in milliseconds;
     *  then the same count of short ones (a whole number over 100). */
    @JSExport
    public static String doubles(int count) {
        long state = 1;
        double[] values = new double[count];
        for (int i = 0; i < count; ) {
            long z = state += 0x9E3779B97F4A7C15L;
            z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
            z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
            double v = Double.longBitsToDouble(z ^ (z >>> 31));
            if (!Double.isNaN(v) && !Double.isInfinite(v)) {
                values[i++] = v;
            }
        }
        long t = System.nanoTime();
        int chars = 0;
        for (double v : values) {
            chars += Double.toString(v).length();
        }
        long random = System.nanoTime() - t;
        t = System.nanoTime();
        for (int i = 0; i < count; i++) {
            chars += Double.toString((i * 7919 % 1000003) / 100.0).length();
        }
        long shortOnes = System.nanoTime() - t;
        return count + " random doubles " + random / 1_000_000 + " ms; " + count + " short ones "
                + shortOnes / 1_000_000 + " ms (" + chars + " chars)";
    }

    /** What handing a text back to JavaScript costs: a text of {@code chars} characters. */
    @JSExport
    public static String bigText(int chars) {
        StringBuilder sb = new StringBuilder(chars);
        for (int i = 0; i < chars; i++) {
            sb.append((char) ('a' + i % 26));
        }
        return sb.toString();
    }

    /** {@link #bigText} made and dropped: its length alone crosses. */
    @JSExport
    public static int bigTextLength(int chars) {
        return bigText(chars).length();
    }

    private static long lap(StringBuilder report, String what, long since) {
        long now = System.nanoTime();
        report.append(what).append(": ").append((now - since) / 1_000_000).append(" ms\n");
        return now;
    }

    private static Json.Node node(JSObject column, int r, char kind) {
        if (isNull(column, r)) {
            return Json.Null.INSTANCE;
        }
        switch (kind) {
            case 'n': {
                double d = number(column, r);
                if (Double.isNaN(d) || Double.isInfinite(d)) {
                    return new Json.Str(Double.isNaN(d) ? "NaN" : d > 0 ? "Infinity" : "-Infinity");
                }
                boolean whole = d == Math.rint(d) && Math.abs(d) < 9.007199254740992E15
                        && !(d == 0 && 1 / d < 0);
                return new Json.Num((long) d, d, whole);
            }
            case 'i': {
                long l = Long.parseLong(text(column, r));
                return new Json.Num(l, (double) l, true);
            }
            case 'b':
                return new Json.Bool(bool(column, r));
            default:
                return new Json.Str(text(column, r));
        }
    }

    @JSBody(params = {"a", "i"}, script = "return a[i];")
    private static native JSObject at(JSObject a, int i);

    @JSBody(params = {"a", "i"}, script = "return a[i] == null;")
    private static native boolean isNull(JSObject a, int i);

    @JSBody(params = {"a", "i"}, script = "return a[i];")
    private static native double number(JSObject a, int i);

    @JSBody(params = {"a", "i"}, script = "return a[i];")
    private static native String text(JSObject a, int i);

    @JSBody(params = {"a", "i"}, script = "return a[i] === true;")
    private static native boolean bool(JSObject a, int i);

    public static void main(String[] args) {
        // nothing: the module's exports are its API
    }
}
