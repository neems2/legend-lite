// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.compiler.spec.typed.TypedRightsChange;
import com.legend.database.Target;
import com.legend.executionplan.ExecutionPlan;
import com.legend.model.AuthenticationSpec;
import com.legend.sql.dialect.AccountRights;
import com.legend.sql.dialect.RenderedStatement;
import com.legend.sql.dialect.SqlDialect;

import java.util.List;

/**
 * THE PLAN OF A RIGHT GIVEN OR TAKEN (docs/designs/2027-01-01-one-duckdb-for-several-people.md, "Entitlements"): a
 * {@code GRANT} or a {@code REVOKE} of lite's SQL, on a database whose rights lite's server keeps. It is one
 * statement, which adds one row to the database's record of who was given what; the database decides who may send
 * it. On a database whose own tools give its rights there is no such plan.
 */
final class RightsChange {

    private RightsChange() {
    }

    /** The plan of {@code change} on {@code decided}, the database its query runs on, whose statements {@code dialect}
     *  writes for {@code target}. */
    static ExecutionPlan plan(TypedRightsChange change, Target decided, SqlDialect dialect, ExecutionPlan.Target target) {
        AccountRights rights = dialect.accountRights();
        // a database with no accounts that a connection opens as the person asking is one lite's server keeps them for
        boolean servers = !dialect.hasAccounts() && decided instanceof Target.Declared declared
                && declared.connections().stream().allMatch(c -> c.authentication() instanceof AuthenticationSpec.DelegatedKerberos);
        RenderedStatement recorded = !servers || rights == null ? null : rights.records(new AccountRights.Change(change.gives(),
                change.right().name(), change.thing(), change.account()));
        if (recorded == null) {
            throw new IllegalArgumentException("a " + change.word() + " is sent to lite's server only where it keeps the"
                    + " database's rights itself, on the DuckDB it was started with, by a connection that says auth:"
                    + " DelegatedKerberos: on " + (decided instanceof Target.Declared declared
                            ? String.join(", ", declared.connections().stream().map(c -> c.qualifiedName() + " ("
                                    + c.databaseType() + ")").toList()) : "a database of lite's own")
                    + " the database's own tools give and take rights");
        }
        // a statement that changes its database answers no rows: the plan answers the statement's word, as a
        // database does
        ExecutionPlan.Node done = new ExecutionPlan.Constant(List.of(new ExecutionPlan.Column("value", "String",
                new ExecutionPlan.Multiplicity(1, 1), null, null, null)), List.of(List.of(change.word())));
        return ExecutionPlan.writing(List.of(), new ExecutionPlan.Sequence(List.of(), List.of(
                new ExecutionPlan.Update(PlanMaker.sql(recorded, dialect, target), null), done), List.of()));
    }
}
