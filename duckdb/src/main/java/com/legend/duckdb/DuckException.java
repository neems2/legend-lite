package com.legend.duckdb;

/** A statement DuckDB refused or failed: its message, and DuckDB's kind for it (duckdb_error_type). The warehouse's
 *  until the serving path's step 8 (8c, PR #276), the binding's since. */
public final class DuckException extends Exception {

    private final int kind;

    public DuckException(int kind, String message) {
        super(message);
        this.kind = kind;
    }

    /** A statement stopped before it began (a cancel or a timeout while it waited). */
    public static DuckException cancelledBeforeStart() {
        return new DuckException(Duck.ERROR_INTERRUPT, "INTERRUPT Error: cancelled before start");
    }

    /** A statement DuckDB could not parse. A statement refused while it was prepared carries no kind, only DuckDB's
     *  message, which leads with it ({@code Parser Error: ...}). */
    public boolean parse() {
        return kind == Duck.ERROR_PARSER || leadsWith("Parser Error");
    }

    /** A binder or catalog error: the statement names something that is not there. */
    public boolean bind() {
        return kind == Duck.ERROR_BINDER || kind == Duck.ERROR_CATALOG
                || leadsWith("Binder Error") || leadsWith("Catalog Error");
    }

    private boolean leadsWith(String kindName) {
        return String.valueOf(getMessage()).startsWith(kindName);
    }

    /** DuckDB's kind for the failure ({@code duckdb_error_type}); 0 where DuckDB gave none (a refusal while
     *  preparing). */
    public int kind() {
        return kind;
    }

    /** DuckDB's quotation of the statement, which it appends to a message where it knows the failing token
     *  ({@code QueryErrorContext::Format}): a blank line, {@code LINE n: } and the statement's line, a line of carets
     *  under the token. */
    private static final java.util.regex.Pattern QUOTATION =
            java.util.regex.Pattern.compile("\n\nLINE [0-9]+: [^\n]*\n *\\^+\\z");

    /** DuckDB's message without its quotation of the statement: the failure in DuckDB's own words. The statement is
     *  the caller's SQL, whose text differs by plan (a test's two judges send one literal in two statements, so one
     *  refusal was quoted from line 1 under one judge and line 3 under the other), so the quotation is no part of
     *  what failed; DuckDB 2 quotes a conversion error's statement too, where DuckDB 1 quoted a binder's and a
     *  catalog's alone (measured 2026-12-20). The message whole where it ends in no quotation. */
    public String words() {
        String message = String.valueOf(getMessage());
        return QUOTATION.matcher(message).replaceFirst("");
    }

    public boolean interrupted() {
        return kind == Duck.ERROR_INTERRUPT;
    }
}
