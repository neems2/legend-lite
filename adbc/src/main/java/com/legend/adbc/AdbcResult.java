// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import static java.lang.foreign.ValueLayout.ADDRESS;

import com.legend.base.Nullable;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.util.List;

/**
 * A statement's answer: an Arrow C stream, read a chunk at a time as the driver fills it, so an answer is held no
 * larger than the chunk the driver makes. A failure the database meets after the first chunk ends the read with it.
 */
public final class AdbcResult implements AutoCloseable {

    private final AdbcStatement statement;
    private final MemorySegment stream;
    /** The one array the stream writes each chunk into: a chunk is closed before the next is read. */
    private final MemorySegment array;
    private final List<ArrowField> fields;
    private @Nullable ArrowChunk open;
    private boolean closed;

    AdbcResult(Arena arena, MemorySegment stream, AdbcStatement statement) throws AdbcException {
        this.stream = stream;
        this.statement = statement;
        this.array = arena.allocate(Adbc.ARRAY_BYTES, 8);
        // a driver that had nothing to run answers a stream it did not fill
        this.fields = stream.get(ADDRESS, Adbc.STREAM_RELEASE).equals(MemorySegment.NULL) ? List.of() : read(arena);
    }

    private List<ArrowField> read(Arena arena) throws AdbcException {
        MemorySegment schema = arena.allocate(Adbc.SCHEMA_BYTES, 8);
        boolean read = false;
        try {
            // (DuckDB 1.5.6 drops its reason here: a VARIANT column, which its driver does not write as Arrow)
            Adbc.pull(stream, Adbc.STREAM_GET_SCHEMA, schema, "the driver does not describe its answer: a column is of a"
                    + " type it does not give as Arrow", statement.reason(), statement::cancelled);
            List<ArrowField> columns = ArrowField.of(schema).children();
            read = true;
            return columns;
        } finally {
            Adbc.release(schema, Adbc.SCHEMA_RELEASE);
            if (!read) {
                Adbc.release(stream, Adbc.STREAM_RELEASE);
            }
        }
    }

    /** Its columns, in order; none where the statement answered none. */
    public List<ArrowField> fields() {
        return fields;
    }

    /** The next chunk, the caller's to close before it asks for another; null once the answer has ended. */
    public @Nullable ArrowChunk next() throws AdbcException {
        if (closed || fields.isEmpty()) {
            return null;
        }
        if (open != null && !open.closed()) {
            throw new IllegalStateException("the chunk before is still open");
        }
        array.set(ADDRESS, Adbc.ARRAY_RELEASE, MemorySegment.NULL);
        Adbc.pull(stream, Adbc.STREAM_GET_NEXT, array, "the driver's answer ended in a failure", statement.reason(), statement::cancelled);
        if (array.get(ADDRESS, Adbc.ARRAY_RELEASE).equals(MemorySegment.NULL)) {
            return null;   // the stream's end
        }
        ArrowChunk chunk = new ArrowChunk(array, fields);
        open = chunk;
        return chunk;
    }

    /** The stream released, once, with the chunk still open: the rest of the answer is never read. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        statement.answered(this);
        if (open != null) {
            open.close();
        }
        Adbc.release(stream, Adbc.STREAM_RELEASE);
    }
}
