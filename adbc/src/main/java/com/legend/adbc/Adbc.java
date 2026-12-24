// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import static java.lang.foreign.ValueLayout.ADDRESS;
import static java.lang.foreign.ValueLayout.JAVA_BYTE;
import static java.lang.foreign.ValueLayout.JAVA_INT;

import com.legend.base.Nullable;
import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.Linker;
import java.lang.foreign.MemorySegment;
import java.lang.invoke.MethodHandle;
import java.nio.charset.StandardCharsets;
import java.util.function.BooleanSupplier;

/**
 * ADBC's C interface through java.lang.foreign: the structures of {@code adbc.h} 1.1.0 and of Arrow's C data and C
 * stream interfaces, the one table of functions every driver fills ({@code struct AdbcDriver}), and the one reading of
 * a failure. It names no database: a driver is a shared library and an entry point ({@link AdbcDriver}), and what is
 * a database's own is an option the caller passes. No JNI, no Arrow library; each handle called by {@code invokeExact}.
 *
 * <p>Offsets are those of a 64-bit platform, on each of which both headers lay their structures out alike.
 */
final class Adbc {

    private Adbc() {
    }

    static final Linker LINKER = Linker.nativeLinker();

    /** {@code ADBC_VERSION_1_1_0}: the interface asked of a driver (1.0.0 has no cancel, which a bounded run needs). */
    static final int VERSION = 1_001_000;

    static final int STATUS_NOT_IMPLEMENTED = 2;
    static final int STATUS_NOT_FOUND = 3;
    static final int STATUS_IO = 10;
    static final int STATUS_CANCELLED = 11;

    /** {@code AdbcDatabase}, {@code AdbcConnection}, {@code AdbcStatement}: the driver's data and the driver. */
    static final long HANDLE_BYTES = 16;

    // struct AdbcError: message 0, vendor_code 8, sqlstate 12..17, release 24, private_data 32, private_driver 40
    private static final long ERROR_BYTES = 48;
    private static final long ERROR_VENDOR_CODE = 8;
    private static final long ERROR_SQLSTATE = 12;
    private static final long ERROR_RELEASE = 24;
    /** {@code ADBC_ERROR_VENDOR_CODE_PRIVATE_DATA}: tells a 1.1.0 driver that the structure has its last two fields. */
    private static final int ERROR_HAS_PRIVATE_DATA = Integer.MIN_VALUE;

    // struct ArrowArrayStream: get_schema 0, get_next 8, get_last_error 16, release 24, private_data 32
    static final long STREAM_BYTES = 40;
    static final long STREAM_GET_SCHEMA = 0;
    static final long STREAM_GET_NEXT = 8;
    static final long STREAM_GET_LAST_ERROR = 16;
    static final long STREAM_RELEASE = 24;

    // struct ArrowSchema: format 0, name 8, metadata 16, flags 24, n_children 32, children 40, dictionary 48,
    // release 56, private_data 64
    static final long SCHEMA_BYTES = 72;
    static final long SCHEMA_FORMAT = 0;
    static final long SCHEMA_NAME = 8;
    static final long SCHEMA_METADATA = 16;
    static final long SCHEMA_FLAGS = 24;
    static final long SCHEMA_CHILD_COUNT = 32;
    static final long SCHEMA_CHILDREN = 40;
    static final long SCHEMA_DICTIONARY = 48;
    static final long SCHEMA_RELEASE = 56;
    static final long FLAG_NULLABLE = 2;

    // struct ArrowArray: length 0, null_count 8, offset 16, n_buffers 24, n_children 32, buffers 40, children 48,
    // dictionary 56, release 64, private_data 72
    static final long ARRAY_BYTES = 80;
    static final long ARRAY_LENGTH = 0;
    static final long ARRAY_NULL_COUNT = 8;
    static final long ARRAY_OFFSET = 16;
    static final long ARRAY_BUFFER_COUNT = 24;
    static final long ARRAY_CHILD_COUNT = 32;
    static final long ARRAY_BUFFERS = 40;
    static final long ARRAY_CHILDREN = 48;
    static final long ARRAY_DICTIONARY = 56;
    static final long ARRAY_RELEASE = 64;

    /** The slots of {@code struct AdbcDriver} 1.1.0, a pointer each, and those this binding calls by their place in it. */
    static final int DRIVER_SLOTS = 58;
    static final int ERROR_FROM_ARRAY_STREAM = 31;
    static final int DATABASE_INIT = 3;
    static final int DATABASE_NEW = 4;
    static final int DATABASE_SET_OPTION = 5;
    static final int DATABASE_RELEASE = 6;
    static final int CONNECTION_COMMIT = 7;
    static final int CONNECTION_INIT = 12;
    static final int CONNECTION_NEW = 13;
    static final int CONNECTION_SET_OPTION = 14;
    static final int CONNECTION_RELEASE = 16;
    static final int CONNECTION_GET_OPTION = 40;
    static final int CONNECTION_ROLLBACK = 17;
    static final int STATEMENT_BIND = 18;
    static final int STATEMENT_EXECUTE_QUERY = 20;
    static final int STATEMENT_GET_PARAMETER_SCHEMA = 22;
    static final int STATEMENT_NEW = 23;
    static final int STATEMENT_PREPARE = 24;
    static final int STATEMENT_RELEASE = 25;
    static final int STATEMENT_SET_OPTION = 26;
    static final int STATEMENT_SET_SQL_QUERY = 27;
    static final int STATEMENT_CANCEL = 49;
    static final int STATEMENT_EXECUTE_SCHEMA = 50;

    /** The signatures of every downcall made, each a C function of pointers answering a status, but the two below. */
    static final FunctionDescriptor ONE = FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS);
    static final FunctionDescriptor TWO = FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS);
    static final FunctionDescriptor THREE = FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS);
    static final FunctionDescriptor FOUR = FunctionDescriptor.of(JAVA_INT, ADDRESS, ADDRESS, ADDRESS, ADDRESS, ADDRESS);
    static final FunctionDescriptor STREAM_ERROR = FunctionDescriptor.of(ADDRESS, ADDRESS, ADDRESS);
    static final FunctionDescriptor INIT = FunctionDescriptor.of(JAVA_INT, JAVA_INT, ADDRESS, ADDRESS);
    private static final FunctionDescriptor RELEASE = FunctionDescriptor.ofVoid(ADDRESS);
    private static final FunctionDescriptor LAST_ERROR = FunctionDescriptor.of(ADDRESS, ADDRESS);

    /** A structure's own callbacks, called through the pointer it holds (the handle's first argument). */
    private static final MethodHandle CALL_RELEASE = LINKER.downcallHandle(RELEASE);
    private static final MethodHandle CALL_NEXT = LINKER.downcallHandle(ONE);
    private static final MethodHandle CALL_LAST_ERROR = LINKER.downcallHandle(LAST_ERROR);

    /** One call of a driver's, handed where to write its error. */
    interface Call {
        int of(MemorySegment error) throws Throwable;
    }

    /** {@code call} made and its status checked: a failure is the driver's message, its SQLSTATE where it gave one,
     *  and its error released. {@code what} names the call where the driver said nothing. */
    static void check(String what, Call call) throws AdbcException {
        check(what, () -> false, call);
    }

    /** {@link #check(String, Call)} of a call a cancel may end: where {@code cancelled} says the caller asked for one,
     *  the failure is that cancel's, whatever status the driver gave it (drivers differ: one answers ADBC's own status
     *  for a cancel, another the one it gives any failed statement). */
    static void check(String what, BooleanSupplier cancelled, Call call) throws AdbcException {
        try (Arena a = Arena.ofConfined()) {
            MemorySegment error = a.allocate(ERROR_BYTES, 8);
            error.set(JAVA_INT, ERROR_VENDOR_CODE, ERROR_HAS_PRIVATE_DATA);
            int status = call.of(error);
            if (status == 0) {
                return;
            }
            String message = text(error.get(ADDRESS, 0));
            String state = sqlState(error);
            release(error, ERROR_RELEASE);
            throw new AdbcException(status, state, message == null || message.isEmpty()
                    ? what + " failed with ADBC status " + status : message, cancelled.getAsBoolean());
        } catch (AdbcException e) {
            throw e;
        } catch (Throwable t) {
            throw fail(t);
        }
    }

    /** The SQLSTATE {@code error} holds; null where the driver gave none. */
    private static @Nullable String sqlState(MemorySegment error) {
        byte[] state = new byte[5];
        MemorySegment.copy(error, JAVA_BYTE, ERROR_SQLSTATE, state, 0, state.length);
        return state[0] == 0 ? null : new String(state, StandardCharsets.US_ASCII);
    }

    /** A structure's {@code release} at {@code offset} called, where it is set: a structure released already, or never
     *  filled, has none. */
    static void release(MemorySegment structure, long offset) {
        MemorySegment f = structure.get(ADDRESS, offset);
        if (f.equals(MemorySegment.NULL)) {
            return;
        }
        try {
            CALL_RELEASE.invokeExact(f, structure);
        } catch (Throwable t) {
            throw fail(t);
        }
    }

    /** A stream's {@code get_schema} or {@code get_next} (its pointer at {@code callback}) writing {@code out}: a
     *  failure is the stream's own last error. A statement cancelled mid-stream ends here, where the interface
     *  answers an errno and no status: {@code cancelled} says whether the caller cancelled it. {@code unsaid} is what
     *  failed, for a stream that gives no reason. {@code reason} is its driver's {@code ErrorFromArrayStream}, where it
     *  has one: the failure's ADBC status and SQLSTATE, which the stream's own callbacks have no place for. */
    static void pull(MemorySegment stream, long callback, MemorySegment out, String unsaid,
            @Nullable MethodHandle reason, BooleanSupplier cancelled) throws AdbcException {
        try {
            int errno = (int) CALL_NEXT.invokeExact(stream.get(ADDRESS, callback), stream, out);
            if (errno == 0) {
                return;
            }
            String message = text((MemorySegment) CALL_LAST_ERROR.invokeExact(
                    stream.get(ADDRESS, STREAM_GET_LAST_ERROR), stream));
            int status = 0;
            String state = null;
            if (reason != null) {
                try (Arena a = Arena.ofConfined()) {
                    MemorySegment said = a.allocate(JAVA_INT);
                    MemorySegment error = (MemorySegment) reason.invokeExact(stream, said);
                    if (!error.equals(MemorySegment.NULL)) {
                        status = said.get(JAVA_INT, 0);
                        state = sqlState(error.reinterpret(ERROR_BYTES));
                    }
                }
            }
            throw new AdbcException(status, state, message == null || message.isEmpty()
                    ? unsaid + " (errno " + errno + ", and the driver gives no reason)" : message, cancelled.getAsBoolean());
        } catch (AdbcException e) {
            throw e;
        } catch (Throwable t) {
            throw fail(t);
        }
    }

    /** {@code text} as the C string an argument is. A C string ends at U+0000, so a text holding one would reach the
     *  driver cut short and nothing would say so: refused by name ({@code what} says which text). */
    static MemorySegment cString(Arena arena, String what, String text) throws AdbcException {
        int nul = text.indexOf('\u0000');
        if (nul >= 0) {
            throw new AdbcException(0, null, what + " holds the character U+0000 (at index " + nul + "), where the C"
                    + " string ADBC takes would end: it is not sent cut short");
        }
        return arena.allocateFrom(text);
    }

    /** A C string the driver owns, as Java text; null for NULL. */
    static @Nullable String text(MemorySegment cString) {
        return cString.equals(MemorySegment.NULL) ? null : cString.reinterpret(Long.MAX_VALUE).getString(0);
    }

    /** A downcall failed in a way no caller handles (a wrong signature, a missing function). */
    static RuntimeException fail(Throwable t) {
        if (t instanceof Error e) {
            throw e;
        }
        if (t instanceof RuntimeException r) {
            return r;
        }
        return new IllegalStateException(t);
    }
}
