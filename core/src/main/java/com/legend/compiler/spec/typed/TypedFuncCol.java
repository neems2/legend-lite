package com.legend.compiler.spec.typed;

import java.util.Objects;

/**
 * One mapped column of a {@code ~[alias:x|…]} specification: its output name and
 * its type-checked per-row lambda. A component of {@link TypedFuncColSpec} /
 * {@link TypedFuncColSpecArray} and of the {@link TypedProject}/{@link TypedExtend}
 * constructs that consume them &mdash; not a {@link TypedSpec} itself.
 *
 * @param name the output column name (the colspec alias)
 * @param fn   the type-checked mapping lambda; its body type is the column's type
 * @param argument whether the code wrote {@code fn} as an argument of the project call itself
 *             ({@code project([x|...], ['a'])}), which legend-pure hands its source's date ({@code MilestoningChecks})
 */
public record TypedFuncCol(String name, TypedLambda fn,
        @com.legend.base.Nullable String documentation, boolean argument) {
    public TypedFuncCol {
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(fn, "fn");
    }

    /** The common undocumented column (documentation is col()'s optional
     * third argument — real pure tds.pure:289 metadata). */
    public TypedFuncCol(String name, TypedLambda fn) {
        this(name, fn, null);
    }

    /** A column of a column spec, or of a {@code col()}: its lambda no argument of the project call itself. */
    public TypedFuncCol(String name, TypedLambda fn, @com.legend.base.Nullable String documentation) {
        this(name, fn, documentation, false);
    }
}
