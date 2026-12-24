// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compat;

import com.legend.edge.Presenter;

import com.legend.executionplan.ExecutionPlan;
import com.legend.json.Json;
import com.legend.result.Batch;
import com.legend.result.ResultSink;

import java.io.IOException;
import java.io.Writer;
import java.util.List;

/**
 * A relation's rows as legend-engine's default serialization holds them under {@code result.rows}: a JSON array, each row
 * {@code {"values":[...]}}, its cells in column order and in legend-engine's tokens ({@link Presenter#engine}). What a
 * mapping's legacy test compares with the rows it expects. A writer: it spells, decides nothing.
 */
public final class TdsRowValuesWriter implements ResultSink {

    private final Writer out;
    private List<ExecutionPlan.Column> columns = List.of();
    private long rows;

    public TdsRowValuesWriter(Writer out) {
        this.out = out;
    }

    @Override
    public void columns(List<ExecutionPlan.Column> columns, List<Batch.Unit> units) throws IOException {
        this.columns = List.copyOf(columns);
        out.write('[');
    }

    @Override
    public void batch(Batch batch) throws IOException {
        StringBuilder b = new StringBuilder();
        for (int r = 0; r < batch.size(); r++) {
            b.append(rows == 0 ? "" : ",").append("{\"values\":[");
            for (int i = 0; i < columns.size(); i++) {
                b.append(i == 0 ? "" : ",").append(Json.toCompact(Presenter.engine(batch.get(r, i), columns.get(i))));
            }
            b.append("]}");
            rows++;
        }
        out.write(b.toString());
        out.flush();
    }

    @Override
    public void end() throws IOException {
        out.write(']');
        out.flush();
    }
}
