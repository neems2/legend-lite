// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.adbc;

import com.legend.base.Nullable;
import static java.lang.foreign.ValueLayout.ADDRESS;

import java.lang.foreign.Arena;
import java.lang.foreign.FunctionDescriptor;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.SymbolLookup;
import java.lang.invoke.MethodHandle;
import java.nio.file.Path;
import java.util.Map;

/**
 * One database's ADBC driver: a shared library whose entry point fills ADBC's table of functions. Every driver is
 * loaded, opened and read the same way; which library, which entry point and which options are the caller's to say.
 * A driver stays loaded for the life of the process: some run threads of their own, which no unloading ends.
 */
public final class AdbcDriver {

    private final String name;

    final MethodHandle databaseNew;
    final MethodHandle databaseSetOption;
    final MethodHandle databaseInit;
    final MethodHandle databaseRelease;
    final MethodHandle connectionNew;
    final MethodHandle connectionSetOption;
    final MethodHandle connectionGetOption;
    final MethodHandle connectionInit;
    final MethodHandle connectionRelease;
    final MethodHandle connectionCommit;
    final MethodHandle connectionRollback;
    final MethodHandle statementNew;
    final MethodHandle statementSetOption;
    final MethodHandle statementSetSqlQuery;
    final MethodHandle statementPrepare;
    final MethodHandle statementBind;
    final MethodHandle statementExecuteQuery;
    final MethodHandle statementExecuteSchema;
    final MethodHandle statementGetParameterSchema;
    final MethodHandle statementCancel;
    final MethodHandle statementRelease;
    /** Null where the driver has none (it is ADBC 1.1.0's, and optional). */
    final @Nullable MethodHandle errorFromArrayStream;

    private AdbcDriver(String name, MemorySegment table) throws AdbcException {
        this.name = name;
        this.databaseNew = function(table, Adbc.DATABASE_NEW, "DatabaseNew", Adbc.ONE);
        this.databaseSetOption = function(table, Adbc.DATABASE_SET_OPTION, "DatabaseSetOption", Adbc.THREE);
        this.databaseInit = function(table, Adbc.DATABASE_INIT, "DatabaseInit", Adbc.ONE);
        this.databaseRelease = function(table, Adbc.DATABASE_RELEASE, "DatabaseRelease", Adbc.ONE);
        this.connectionNew = function(table, Adbc.CONNECTION_NEW, "ConnectionNew", Adbc.ONE);
        this.connectionSetOption = function(table, Adbc.CONNECTION_SET_OPTION, "ConnectionSetOption", Adbc.THREE);
        this.connectionGetOption = function(table, Adbc.CONNECTION_GET_OPTION, "ConnectionGetOption", Adbc.FOUR);
        this.connectionInit = function(table, Adbc.CONNECTION_INIT, "ConnectionInit", Adbc.TWO);
        this.connectionRelease = function(table, Adbc.CONNECTION_RELEASE, "ConnectionRelease", Adbc.ONE);
        this.connectionCommit = function(table, Adbc.CONNECTION_COMMIT, "ConnectionCommit", Adbc.ONE);
        this.connectionRollback = function(table, Adbc.CONNECTION_ROLLBACK, "ConnectionRollback", Adbc.ONE);
        this.statementNew = function(table, Adbc.STATEMENT_NEW, "StatementNew", Adbc.TWO);
        this.statementSetOption = function(table, Adbc.STATEMENT_SET_OPTION, "StatementSetOption", Adbc.THREE);
        this.statementSetSqlQuery = function(table, Adbc.STATEMENT_SET_SQL_QUERY, "StatementSetSqlQuery", Adbc.TWO);
        this.statementPrepare = function(table, Adbc.STATEMENT_PREPARE, "StatementPrepare", Adbc.ONE);
        this.statementBind = function(table, Adbc.STATEMENT_BIND, "StatementBind", Adbc.THREE);
        this.statementExecuteQuery = function(table, Adbc.STATEMENT_EXECUTE_QUERY, "StatementExecuteQuery",
                Adbc.THREE);
        this.statementExecuteSchema = function(table, Adbc.STATEMENT_EXECUTE_SCHEMA, "StatementExecuteSchema",
                Adbc.TWO);
        this.statementGetParameterSchema = function(table, Adbc.STATEMENT_GET_PARAMETER_SCHEMA,
                "StatementGetParameterSchema", Adbc.TWO);
        this.statementCancel = function(table, Adbc.STATEMENT_CANCEL, "StatementCancel", Adbc.ONE);
        this.statementRelease = function(table, Adbc.STATEMENT_RELEASE, "StatementRelease", Adbc.ONE);
        MemorySegment streamError = table.getAtIndex(ADDRESS, Adbc.ERROR_FROM_ARRAY_STREAM);
        this.errorFromArrayStream = streamError.equals(MemorySegment.NULL) ? null
                : Adbc.LINKER.downcallHandle(streamError, Adbc.STREAM_ERROR);
    }

    /** The driver in {@code library}, its table filled by {@code entryPoint}; one that does not speak ADBC 1.1.0, or
     *  leaves out a function this binding calls, is refused by name. */
    public static AdbcDriver load(Path library, String entryPoint) throws AdbcException {
        SymbolLookup symbols = SymbolLookup.libraryLookup(library, Arena.global());
        MemorySegment init = symbols.find(entryPoint).orElseThrow(() -> new AdbcException(0, null,
                "the library " + library.getFileName() + " has no ADBC entry point " + entryPoint));
        MethodHandle call = Adbc.LINKER.downcallHandle(init, Adbc.INIT);
        MemorySegment table = Arena.global().allocate(ADDRESS, Adbc.DRIVER_SLOTS);
        Adbc.check(entryPoint, error -> (int) call.invokeExact(Adbc.VERSION, table, error));
        return new AdbcDriver(entryPoint, table);
    }

    private MethodHandle function(MemorySegment table, int slot, String function, FunctionDescriptor signature)
            throws AdbcException {
        MemorySegment f = table.getAtIndex(ADDRESS, slot);
        if (f.equals(MemorySegment.NULL)) {
            throw new AdbcException(Adbc.STATUS_NOT_IMPLEMENTED, null,
                    "the ADBC driver " + name + " has no " + function);
        }
        return Adbc.LINKER.downcallHandle(f, signature);
    }

    /** A database opened with {@code options}, the driver's own names for them, in their order; the caller's to
     *  close, after its connections. */
    public AdbcDatabase open(Map<String, String> options) throws AdbcException {
        return AdbcDatabase.open(this, options);
    }
}
