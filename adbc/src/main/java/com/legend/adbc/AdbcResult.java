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
    /** Whether its last chunk was read. */
    private boolean ended;

    /** The count the driver gave with it ({@link #whole}), and the rows read of it so far. */
    private final long told;
    private long read;

    AdbcResult(Arena arena, MemorySegment stream, AdbcStatement statement, long told) throws AdbcException {
        this.told = told;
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

    /** Read to its end, it must have had the rows the driver counted as it ran: one that ended short fails, never
     *  answers short. For a driver whose count is of a query's rows, as ADBC does not say it is: another's is of the rows
     *  a change touched. A count of -1 is none. */
    public void whole() throws AdbcException {
        if (told >= 0 && told != read) {
            throw new AdbcException(0, null, "the driver counted " + told + " rows in its answer and gave " + read);
        }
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
            ended = true;
            return null;
        }
        ArrowChunk chunk = new ArrowChunk(array, fields);
        open = chunk;
        read += chunk.size();
        return chunk;
    }

    /** The stream released, once, with the chunk still open: the rest of the answer is never read. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        statement.answered(this, ended);
        if (open != null) {
            open.close();
        }
        Adbc.release(stream, Adbc.STREAM_RELEASE);
    }
}
