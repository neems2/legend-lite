// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.compiler;

import com.legend.base.Nullable;
import com.legend.error.LegendCompileException;
import com.legend.error.MappingResolutionException;
import com.legend.error.ModelException;
import com.legend.model.CleanSheetMappingDefinition;
import com.legend.model.ConnectionDefinition;
import com.legend.model.DataProductDefinition;
import com.legend.model.DataSpaceDefinition;
import com.legend.model.DatabaseDefinition;
import com.legend.model.DeploymentDefinition;
import com.legend.model.Function;
import com.legend.model.IngestDefinition;
import com.legend.model.LegacyMappingDefinition;
import com.legend.model.MappingDefinition;
import com.legend.model.ModelChainConnectionDefinition;
import com.legend.model.ModelConnectionDefinition;
import com.legend.model.PackageableElement;
import com.legend.model.ParsedModel;
import com.legend.model.RuntimeDefinition;
import com.legend.model.SignatureMangle;
import com.legend.protocol.spec.SqlIsland;
import com.legend.protocol.spec.ValueSpecification;

import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * What a project's text and its queries name of the models it depends on, held to what another team gives: its data spaces,
 * and by them its classes, its functions and its data products (docs/designs/2026-12-29-teams-use-each-others-models.md).
 * Its mappings, its tables and the places it runs are its own, and each is refused by the way through. Whose an element is,
 * is told by the text it was handed over in, never by its package.
 */
public final class OtherTeams {

    /** Of a model that depends on none. */
    public static final OtherTeams NONE = new OtherTeams(Map.of(), Set.of(), Set.of());

    private final Map<String, PackageableElement> theirs;
    /** The query texts of other languages that they wrote, each by its identity: this team may write the same. */
    private final Set<SqlIsland> texts;
    /** Those that the project's own elements hold: what it builds, held as its elements are. */
    private final Set<SqlIsland> built;

    private OtherTeams(Map<String, PackageableElement> theirs, Set<SqlIsland> texts, Set<SqlIsland> built) {
        this.theirs = theirs;
        this.texts = texts;
        this.built = built;
    }

    /** {@code theirs}: the elements of the models a project depends on; {@code own}: the project's; all resolved. Refuses the
     *  first of {@code own} that names what another team does not give. */
    public static OtherTeams of(Collection<PackageableElement> theirs, Collection<PackageableElement> own) {
        Map<String, PackageableElement> byName = new HashMap<>();
        for (PackageableElement el : theirs) {
            byName.put(el.qualifiedName(), el);
            if (el instanceof Function f) {
                byName.put(SignatureMangle.mangle(f), el);
            }
        }
        OtherTeams held = new OtherTeams(byName, texts(theirs), texts(own));
        for (PackageableElement el : own) {
            String why = held.refused(el);
            if (why != null) {
                throw refusal(why, el.qualifiedName());
            }
        }
        return held;
    }

    private static Set<SqlIsland> texts(Collection<PackageableElement> of) {
        Set<SqlIsland> texts = Collections.newSetFromMap(new IdentityHashMap<>());
        of.forEach(el -> texts.addAll(NameResolver.islands(el)));
        return texts;
    }

    /** Whether {@code name}, an element's path or a function's signature, is another team's. */
    public boolean have(String name) {
        return theirs.containsKey(name);
    }

    /** Refuses an element of {@code dependency}, a model that a project depends on, that {@code held}, the project or another
     *  that it depends on, has too: whose it is could not be told. */
    public static void requireOnce(ParsedModel held, ParsedModel dependency) {
        Set<String> has = new HashSet<>();
        held.elements().forEach(el -> has.add(ParsedModel.keyOf(el)));
        for (PackageableElement el : dependency.elements()) {
            String key = ParsedModel.keyOf(el);
            if (has.contains(key)) {
                throw refusal(el.qualifiedName() + " is in " + held.elementSources().get(key) + " and in " + dependency
                        .elementSources().get(key) + ", which the project depends on: it is one team's, so keep it in one (a team"
                        + " publishes several data spaces in one file)", el.qualifiedName());
            }
        }
    }

    private static ModelException refusal(String why, String element) {
        return new ModelException(LegendCompileException.Phase.MODEL, why, element);
    }

    private @Nullable String refused(PackageableElement own) {
        String what = own.qualifiedName();
        for (String name : theirs.isEmpty() ? List.<String>of() : List.copyOf(NameResolver.named(own))) {
            PackageableElement its = theirs.get(name);
            String why = its == null ? null : own instanceof DeploymentDefinition d && d.deployment().deploys().contains(name)
                    ? "deploys " + theirs(its) + ", which that team deploys: leave it out of the deploys, and read it as it is"
                    : whyNot(its);
            if (why != null) {
                return what + " " + why;
            }
        }
        return null;
    }

    /** Refuses {@code query}, resolved, where it names what is another team's own. The place it runs on is its asker's to
     *  pick, and so is a data product that they have a right on. */
    public void refuse(ValueSpecification query) {
        refuse(query, "the query", false);
    }

    /** {@link #refuse(ValueSpecification)} of {@code meant}, what {@code text}, written {@code at} its place, means, names
     *  resolved: the text itself tells no name. What another team wrote is theirs to say; a text of the project's own
     *  elements builds on what it reads, so a data product that no data space publishes is refused there as in the
     *  element. */
    public void refuse(SqlIsland text, ValueSpecification meant, String at) {
        if (!texts.contains(text)) {
            refuse(meant, text.opening() + "...}# at " + at, built.contains(text));
        }
    }

    private void refuse(ValueSpecification asked, String what, boolean builds) {
        for (String name : theirs.isEmpty() ? List.<String>of() : List.copyOf(NameResolver.named(asked))) {
            PackageableElement its = theirs.get(name);
            String why = its == null || isAPlace(its) || !builds && its instanceof DataProductDefinition ? null
                    : whyNot(its);
            if (why != null) {
                throw new MappingResolutionException(what + " " + why, name);
            }
        }
    }

    private @Nullable String whyNot(PackageableElement its) {
        return switch (its) {
            case LegacyMappingDefinition m -> aMapping(m);
            case CleanSheetMappingDefinition m -> aMapping(m);
            case MappingDefinition m -> aMapping(m);
            case IngestDefinition i -> aTable(i);
            case DatabaseDefinition d -> aTable(d);
            case DataProductDefinition p when spacesOf(p).isEmpty() -> "reads " + theirs(p) + ", which none of its data spaces"
                    + " publishes: ask its owner for a data space";
            default -> isAPlace(its) ? "names " + theirs(its) + ": what you build runs on a deployment of your own, which reads"
                    + " another team's data product as that team deployed it" : null;
        };
    }

    private String aMapping(PackageableElement mapping) {
        List<String> by = theirs.values().stream().filter(DataSpaceDefinition.class::isInstance)
                .map(DataSpaceDefinition.class::cast).filter(s -> s.executionContexts().stream().anyMatch(c ->
                        mapping.qualifiedName().equals(mappingOf(c)))).map(DataSpaceDefinition::qualifiedName).distinct()
                .sorted().toList();
        return "names " + theirs(mapping) + ", which may change as that team likes: name its data space instead, "
                + (by.isEmpty() ? "and ask its owner for one where it has none" : String.join(" or ", by) + ": include dataspace "
                        + by.get(0) + " in a mapping, ->from(" + by.get(0) + ") in a query");
    }

    private String aTable(PackageableElement holder) {
        List<String> products = theirs.values().stream().filter(p -> p instanceof DataProductDefinition d
                && !spacesOf(d).isEmpty()).map(PackageableElement::qualifiedName).distinct().sorted().toList();
        return "reads " + theirs(holder) + ", which may change as that team likes: read its data product instead"
                + (products.isEmpty() ? ", and ask its owner for one where it has none" : ", " + String.join(" or ", products));
    }

    /** The data spaces of its team's that name {@code product}, or a mapping of its. */
    private List<String> spacesOf(DataProductDefinition product) {
        return theirs.values().stream().filter(DataSpaceDefinition.class::isInstance).map(DataSpaceDefinition.class::cast)
                .filter(s -> reaches(s, product)).map(DataSpaceDefinition::qualifiedName).sorted().toList();
    }

    /** Whether {@code space} leads to {@code product}: by a context that names it, or by what a context's mapping reads. */
    private boolean reaches(DataSpaceDefinition space, DataProductDefinition product) {
        java.util.Deque<String> next = new java.util.ArrayDeque<>(List.of(space.qualifiedName()));
        Set<String> met = new HashSet<>(next);
        while (!next.isEmpty()) {
            String name = next.pop();
            if (name.equals(product.qualifiedName())) {
                return true;
            }
            for (String more : NameResolver.named(Objects.requireNonNull(theirs.get(name)))) {
                if (theirs.containsKey(more) && met.add(more)) {
                    next.push(more);
                }
            }
        }
        return false;
    }

    private @Nullable String mappingOf(DataSpaceDefinition.ExecutionContext c) {
        DataSpaceDefinition.MappingProvider by = c.mappingProvider();
        return by == null ? c.mapping() : theirs.get(by.element()) instanceof DataProductDefinition p && by.keys().size() == 1
                ? p.mappingOf(by.keys().get(0)) : null;
    }

    private static boolean isAPlace(PackageableElement its) {
        return its instanceof DeploymentDefinition || its instanceof RuntimeDefinition || its instanceof ConnectionDefinition
                || its instanceof ModelConnectionDefinition || its instanceof ModelChainConnectionDefinition;
    }

    private static String theirs(PackageableElement its) {
        String kind = switch (its) {
            case IngestDefinition i -> "the ingest ";
            case DatabaseDefinition d -> "the store ";
            case DataProductDefinition p -> "the data product ";
            case DeploymentDefinition d -> "the deployment ";
            case RuntimeDefinition r -> "the runtime ";
            case LegacyMappingDefinition m -> "the mapping ";
            case CleanSheetMappingDefinition m -> "the mapping ";
            case MappingDefinition m -> "the mapping ";
            case ConnectionDefinition c -> "the connection ";
            case ModelConnectionDefinition c -> "the connection ";
            case ModelChainConnectionDefinition c -> "the connection ";
            default -> throw new IllegalStateException(its.qualifiedName() + " is nothing that another team keeps to itself");
        };
        return kind + its.qualifiedName() + " of another team's";
    }
}
