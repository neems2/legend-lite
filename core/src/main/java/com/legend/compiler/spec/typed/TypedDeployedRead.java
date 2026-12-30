// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec.typed;

import com.legend.base.Nullable;
import com.legend.compiler.element.type.ExprType;
import com.legend.protocol.spec.DataProductAccessor;
import com.legend.sql.OutputCol;
import com.legend.sql.SqlType;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * A data product's access point read as a deployment deploys it: its view, or, where it takes parameters, its function
 * called with the read's values (docs/designs/2026-12-29-lite-reads-a-product-as-it-is-deployed.md). It stands where
 * Phase G&frac12; met a {@link TypedAccessPointRead} of it, whose function it never holds: a reader with a right on the
 * view alone is asked for none on what the function reads.
 *
 * @param accessPoint the access point's path, {@code product.accessPoint}
 * @param deployment  the deployment that deploys it, which the read runs on
 * @param schema      the schema it is deployed in, a bare name
 * @param name        the view's or the function's name there, a bare one
 * @param asksItsReader whether its text asks who reads it, which a statement over it does not show
 * @param asKnownNow  whether its rows are those its datasets have as they are known now
 * @param periods     what its rows say of the business dates its datasets keep
 * @param days        the columns that say a day of a row, where it shows {@code LAKE_FROM} and {@code LAKE_THRU}: those that say
 *                    when it starts to hold, and from {@code LAKE_THRU} on those that say when it ends
 * @param asksOneDay  whether its text asks {@code asOf(%latest)}: its second form takes a day to ask in place of that
 * @param taken       the type each of the function's parameters was made with, in their order; none for a view
 * @param values      a value for each of them
 * @param columns     its columns, as the deploy says them
 * @param asOf        its second form
 * @param asked       the dates it is asked with, which its {@code values} end in
 * @param info        the access point's relation type
 */
public record TypedDeployedRead(String accessPoint, String deployment, String schema, String name, boolean asksItsReader,
        boolean asKnownNow, Periods periods, List<String> days, boolean asksOneDay, List<SqlType> taken, List<TypedSpec> values,
        List<OutputCol> columns, AsOf asOf, Asked asked, ExprType info) implements TypedSpec {

    /** What an access point's rows say of the days they hold on. */
    public enum Periods {
        /** Nothing it reads keeps business dates. */
        NONE,
        /** Each row shows from when until when it holds, {@code LAKE_FROM} and {@code LAKE_THRU}. */
        SHOWN,
        /** Its rows are those of one day, since whatever it reads that keeps business dates it asks {@code asOf(%latest)}. */
        ONE_DAY,
        /** Its rows are of several days, or worked out from the rows of several, and do not say which. */
        HIDDEN
    }

    /** The dates a read has given. */
    public enum Asked { NOTHING, KNOWN, KNOWN_AND_DAY }

    /**
     * The function a deploy makes beside an access point, of its rows as its datasets were known at a time. {@code name}: its
     * bare name in the same schema; null where there is none, for the reason {@code none}. {@code taken}: its parameters'
     * types, the access point's own and then the dates; {@code columns}: its columns.
     */
    public record AsOf(@Nullable String name, @Nullable String none, List<SqlType> taken, List<OutputCol> columns) {
        public AsOf {
            taken = List.copyOf(taken);
            columns = List.copyOf(columns);
        }
    }

    public TypedDeployedRead {
        days = List.copyOf(days);
        taken = List.copyOf(taken);
        values = List.copyOf(values);
        columns = List.copyOf(columns);
        if (taken.size() != values.size()) {
            throw new IllegalArgumentException(accessPoint + " takes " + taken.size() + " values, and is given "
                    + values.size());
        }
    }

    /** The access point its rows are of, whichever of its forms is read. */
    public String of() {
        return asked == Asked.NOTHING ? accessPoint : accessPoint.substring(0, accessPoint.length()
                - DataProductAccessor.AS_OF.length());
    }

    /** Its second form, asked for its rows as they were known at {@code time}; and, where it takes one, true on {@code day}. */
    public TypedDeployedRead knownAt(TypedSpec time, TypedSpec day) {
        List<TypedSpec> given = new ArrayList<>(values);
        given.add(time);
        if (asksOneDay) {
            given.add(day);
        }
        return new TypedDeployedRead(accessPoint + DataProductAccessor.AS_OF, deployment, schema,
                Objects.requireNonNull(asOf.name()), false, true, periods, days, asksOneDay, asOf.taken(), given, asOf.columns(), asOf,
                Asked.KNOWN, info);
    }

    /** This read of a second form, asked for {@code day} in place of the day it has. */
    public TypedDeployedRead trueOn(TypedSpec day) {
        List<TypedSpec> given = new ArrayList<>(values);
        given.set(given.size() - 1, day);
        return new TypedDeployedRead(accessPoint, deployment, schema, name, asksItsReader, asKnownNow, periods, days, asksOneDay, taken, given,
                columns, asOf, Asked.KNOWN_AND_DAY, info);
    }

    @Override
    public List<TypedSpec> children() {
        return values;
    }

    @Override
    public TypedSpec withChildren(List<TypedSpec> kids) {
        TypedSpec.expectChildren(kids, values.size(), "TypedDeployedRead");
        return new TypedDeployedRead(accessPoint, deployment, schema, name, asksItsReader, asKnownNow, periods, days, asksOneDay, taken, kids,
                columns, asOf, asked, info);
    }

    @Override
    public TypedSpec withInfo(ExprType info) {
        return new TypedDeployedRead(accessPoint, deployment, schema, name, asksItsReader, asKnownNow, periods, days, asksOneDay, taken, values,
                columns, asOf, asked, info);
    }
}
