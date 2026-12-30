// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler.spec.typed;

import com.legend.compiler.element.type.ExprType;

import java.util.ArrayList;
import java.util.List;

/**
 * A data product's access point that a class with a business date takes its rows from: one place to that class, so that it is
 * asked for a day of the days it shows, and not of those of what is behind it ({@code BusinessDay}). It stands there from where
 * the class's mapping is brought in until its date is asked, and only where what is behind it keeps business dates
 * ({@code ClassSources}); then its rows stand in its place. Nothing else reads a product through it.
 *
 * <p>With {@code dates}, its second form, {@code #P{product.accessPoint_as_of(known_at)}#}: the access point's rows, with each
 * dataset they are read from as it was known at a time; and, where the access point's query asks {@code asOf(%latest)}, as was
 * true on a day in place of that (docs/designs/2026-12-29-data-products-are-the-public-interface.md, rule 3). The store resolver
 * writes it as the tables' own filters, or as the second form's deployed function, once {@code source} stands on what it
 * reads ({@code DatedReads.asItStood}); no node of this kind is lowered.
 *
 * @param accessPoint the access point's path, {@code product.accessPoint}, or its second form's
 * @param source      the access point's rows, or its read
 * @param dates       the time, then the day where one is given; none where its rows are the access point's as they are, or where
 *                    they have been read so
 * @param info        the read's relation type
 */
public record TypedAsItStood(String accessPoint, TypedSpec source, List<TypedSpec> dates, ExprType info) implements
        TypedRelationOp {

    public TypedAsItStood {
        dates = List.copyOf(dates);
    }

    /** The error the lowering raises where this node reaches it. */
    public IllegalStateException escaped() {
        return new IllegalStateException("#P{" + accessPoint + "}# reached the lowering as it was read");
    }

    /** The access point's read, then the dates. */
    @Override
    public List<TypedSpec> children() {
        List<TypedSpec> kids = new ArrayList<>(dates.size() + 1);
        kids.add(source);
        kids.addAll(dates);
        return kids;
    }

    @Override
    public TypedSpec withChildren(List<TypedSpec> kids) {
        TypedSpec.expectChildren(kids, dates.size() + 1, "TypedAsItStood");
        return new TypedAsItStood(accessPoint, kids.get(0), kids.subList(1, kids.size()), info);
    }

    @Override
    public TypedSpec withInfo(ExprType info) {
        return new TypedAsItStood(accessPoint, source, dates, info);
    }
}
