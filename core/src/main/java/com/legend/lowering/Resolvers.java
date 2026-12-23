// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.lowering;

import com.legend.sql.SqlExpr;

import java.util.Objects;
import java.util.function.Supplier;

/**
 * The Lowerer's resolve-or-fold PROTOCOL, extracted whole (file-size
 * seam): a {@link ColumnResolver} maps (lambda variable, property) to a
 * SQL expression; an unresolvable reference throws the
 * {@link UnfoldableRef} SIGNAL; try boundaries convert it to a
 * {@link Resolution} via {@link Resolution#attempt} or retry after
 * isolation ({@code Lowerer.foldOrIsolate}) — never caught anywhere else.
 */
final class Resolvers {

    private Resolvers() {
    }

    /**
     * Resolves (lambda variable, property) to a SQL expression in scope.
     * {@code propOrNull == null} means a bare {@code $var} reference;
     * {@code var == null} means a bare-name read. Returning null =
     * "not this scope's read"; may throw {@link UnfoldableRef}.
     */
    @FunctionalInterface
    interface ColumnResolver {
        @com.legend.base.Nullable SqlExpr resolve(@com.legend.base.Nullable String var,
                @com.legend.base.Nullable String propOrNull);
    }

    /** The resolve-or-fold outcome at a try boundary. */
    sealed interface Resolution {
        record Resolved(SqlExpr expr) implements Resolution { }

        /** {@code own}: the scope asked owns the variable, so that no other scope has it. {@code enclosing}: the miss is
         *  an enclosing row's read, the enclosing boundary's to cure. */
        record Unfoldable(String column, boolean own, boolean enclosing) implements Resolution { }

        /** The EXPRESSION-LEVEL {@link UnfoldableRef} catch site: run
         * the attempt, name the outcome. */
        static Resolution attempt(Supplier<SqlExpr> attemptFn) {
            try {
                return new Resolved(attemptFn.get());
            } catch (UnfoldableRef e) {
                return new Unfoldable(Objects.requireNonNull(
                        e.getMessage(), "UnfoldableRef column"), e.own(), e.enclosing());
            }
        }
    }

    /**
     * The resolve-or-fold SIGNAL (not an error): thrown per unresolvable
     * reference. Stack traces are suppressed — this is control flow in a
     * hot path, pending the sealed-Resolution redesign
     * (docs/DESIGN_DEBT.md).
     */
    static final class UnfoldableRef extends RuntimeException {
        private final boolean own;

        /** An enclosing row's read missed (2026-10-16, the landing's review: told apart by the signal itself, where
         *  a count of misses also counted the ones a nested attempt had cured). */
        private final boolean enclosing;

        /** {@code column} of the scope's own row, which it cannot give in place. */
        UnfoldableRef(String column) {
            this(column, true, false);
        }

        private UnfoldableRef(String column, boolean own, boolean enclosing) {
            super(column);
            this.own = own;
            this.enclosing = enclosing;
        }

        /** {@code column} of a row around the scope's, the {@code enclosing} boundary's to cure where there is one. */
        static UnfoldableRef ofAnother(String column, boolean enclosing) {
            return new UnfoldableRef(column, false, enclosing);
        }

        boolean own() {
            return own;
        }

        boolean enclosing() {
            return enclosing;
        }

        @Override
        public synchronized Throwable fillInStackTrace() {
            return this;
        }
    }

}
