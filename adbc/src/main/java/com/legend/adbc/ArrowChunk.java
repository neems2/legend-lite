// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_LONG;

import java.lang.foreign.MemorySegment;
import java.util.List;

/** One chunk of an answer (a struct's {@code ArrowArray}): its rows, a vector a column, the driver's memory until it
 *  is closed. A vector is read only while its chunk is open. */
public final class ArrowChunk implements AutoCloseable {

    private final MemorySegment array;
    private final List<ArrowField> fields;
    private final int size;
    private boolean closed;

    ArrowChunk(MemorySegment array, List<ArrowField> fields) {
        this.array = array;
        this.fields = fields;
        long length = array.get(JAVA_LONG, Adbc.ARRAY_LENGTH);
        long children = array.get(JAVA_LONG, Adbc.ARRAY_CHILD_COUNT);
        if (children != fields.size() || length < 0 || length > Integer.MAX_VALUE - 64) {
            close();
            throw new IllegalStateException("the driver's chunk holds " + length + " rows of " + children
                    + " columns, and its answer has " + fields.size());
        }
        this.size = (int) length;
    }

    /** How many rows it holds. */
    public int size() {
        return size;
    }

    /** Column {@code index}'s cells. */
    public ArrowVector column(int index) {
        if (closed) {
            throw new IllegalStateException("the chunk is closed");
        }
        MemorySegment children = array.get(ADDRESS, Adbc.ARRAY_CHILDREN).reinterpret(8L * fields.size());
        return new ArrowVector(children.getAtIndex(ADDRESS, index), fields.get(index),
                array.get(JAVA_LONG, Adbc.ARRAY_OFFSET));
    }

    boolean closed() {
        return closed;
    }

    /** Released, once: the driver's memory for it is the driver's again. */
    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        Adbc.release(array, Adbc.ARRAY_RELEASE);
    }
}
