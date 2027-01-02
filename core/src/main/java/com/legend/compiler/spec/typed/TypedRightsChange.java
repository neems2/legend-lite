// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec.typed;

import com.legend.compiler.element.type.ExprType;

import java.util.List;

/**
 * A RIGHT GIVEN OR TAKEN (docs/designs/2027-01-01-one-duckdb-for-several-people.md, "Entitlements"): a {@code GRANT}
 * or a {@code REVOKE} of lite's SQL that is a query's whole body. It is a statement of the database's, which no Pure
 * says, so it is typed as itself and planned as itself: one row added to the record of who was given what, on a
 * database whose rights lite's server keeps. It never stands inside another expression and is never lowered.
 *
 * @param gives   it gives the right; else it takes it
 * @param right   which right it is
 * @param thing   the thing's name, its parts as the database names it: a schema's for the right to make things in one
 * @param account who holds the right, by their exact name: as SQL reads it, in lower case unless it was quoted
 * @param info    the type of its answer, the statement's word
 */
public record TypedRightsChange(boolean gives, Right right, List<String> thing, String account, ExprType info)
        implements TypedSpec {

    /** A right: to read what a table or a view answers, to call a function, to add rows to a table, to change them or
     *  to remove them, or to make things in a schema. */
    public enum Right {
        SELECT, EXECUTE, INSERT, UPDATE, DELETE, CREATE
    }

    public TypedRightsChange {
        thing = List.copyOf(thing);
    }

    /** The statement's first word. */
    public String word() {
        return gives ? "GRANT" : "REVOKE";
    }

    @Override
    public List<TypedSpec> children() {
        return List.of();
    }

    @Override
    public TypedSpec withChildren(List<TypedSpec> kids) {
        TypedSpec.expectChildren(kids, 0, "TypedRightsChange");
        return this;
    }

    @Override
    public TypedSpec withInfo(ExprType info) {
        return new TypedRightsChange(gives, right, thing, account, info);
    }
}
