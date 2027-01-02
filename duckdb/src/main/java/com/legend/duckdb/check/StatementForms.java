// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.duckdb.check;

import com.legend.base.Nullable;

import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * THE FORMS OF STATEMENT THAT ARE SENT FOR A PERSON ON A DUCKDB THAT SEVERAL PEOPLE SHARE: a closed list, in this one
 * place (docs/designs/2027-01-01-one-duckdb-for-several-people.md, point 5). A
 * statement is a query, or it is one of the fixed forms here, each of which says what it does by its own few words and
 * carries at most one read. The read is checked as a query is, by DuckDB's own parse of its text, and that text,
 * letter for letter, is what runs inside the form; so what is checked is what runs, whatever wrote the statement. A
 * statement in no form of the list is not sent. A form joins the list only when this can say what it reads and the one
 * thing it changes.
 */
public final class StatementForms {

    /** What a statement's form leaves to be checked: the read in it, which is checked as a query is, or null for a
     *  form that reads nothing; and whether it gives or takes a right, which one account alone does. */
    public record Checked(@Nullable String read, boolean changesRights) {
    }

    /** The settings of a session that a plan names: each changes how this connection writes a value, and nothing that
     *  anybody else reads. */
    private static final Set<String> SESSION = Set.of("SET TimeZone='UTC'");

    /** An answer asked before a statement and kept for it, in a variable of this connection's own: a question over
     *  several Iceberg tables asks each one's last batch so. */
    private static final Pattern ASKED = Pattern.compile("SET VARIABLE lite_asked_[0-9]+ = \\((.*)\\)", Pattern.DOTALL);

    /** A right given or taken: one row added to the record of who was given what ({@link Entitlements}), its six
     *  columns named in their order, from one read. The database writes the row's other columns, so who gave the
     *  right is who the connection says is asking. No form changes or removes a row of the record. */
    private static final Pattern CHANGE = Pattern.compile("INSERT INTO " + Pattern.quote('"' + Entitlements.DATABASE
            + "\".\"" + Entitlements.SCHEMA + "\".\"" + Entitlements.TABLE + "\" (" + String.join(", ", Entitlements.GIVEN)
            + ") ") + "(VALUES .*?);?", Pattern.DOTALL);

    private StatementForms() {
    }

    /** What is left to check of {@code sql}: all of it, a query, where it is in no other form of the list. */
    public static Checked of(String sql) {
        if (SESSION.contains(sql)) {
            return new Checked(null, false);
        }
        Matcher asked = ASKED.matcher(sql);
        if (asked.matches()) {
            return new Checked(asked.group(1), false);
        }
        Matcher change = CHANGE.matcher(sql);
        if (change.matches()) {
            return new Checked(change.group(1), true);
        }
        return new Checked(sql, false);
    }
}
