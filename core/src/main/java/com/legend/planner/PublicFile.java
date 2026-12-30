// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.planner;

import com.legend.Compiler;
import com.legend.base.Nullable;
import com.legend.compiler.DataSpaceIncludes;
import com.legend.compiler.NameResolver;
import com.legend.compiler.NameUniverse;
import com.legend.compiler.element.ModelContext;
import com.legend.compiler.spec.typed.TypedAccessPointRead;
import com.legend.compiler.spec.typed.TypedGetAll;
import com.legend.compiler.spec.typed.TypedSpec;
import com.legend.compiler.spec.typed.TypedTableReference;
import com.legend.error.LegendCompileException;
import com.legend.error.ModelException;
import com.legend.model.AssociationDefinition;
import com.legend.model.ClassDefinition;
import com.legend.model.CleanSheetMappingDefinition;
import com.legend.model.ConnectionDefinition;
import com.legend.model.DataProductDefinition;
import com.legend.model.DataSpaceDefinition;
import com.legend.model.DatabaseDefinition;
import com.legend.model.DeploymentDefinition;
import com.legend.model.EnumDefinition;
import com.legend.model.Function;
import com.legend.model.FunctionDefinition;
import com.legend.model.IngestDefinition;
import com.legend.model.LegacyMappingDefinition;
import com.legend.model.MeasureDefinition;
import com.legend.model.PackageableElement;
import com.legend.model.PrimitiveExtensionDefinition;
import com.legend.model.ProfileDefinition;
import com.legend.model.PublishedColumns;
import com.legend.model.RuntimeDefinition;
import com.legend.model.SignatureMangle;
import com.legend.protocol.ModelComposer;
import com.legend.protocol.Protocol;
import com.legend.protocol.TypeExpression;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Deque;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;

/**
 * THE FILE A TEAM HANDS TO OTHERS (docs/designs/2026-12-29-teams-use-each-others-models.md): its data spaces, the classes and
 * the mappings they reach, each data product behind them by its columns alone ({@link PublishedColumns}), and where that is
 * deployed, with nobody's password. Everything a data space reaches stands on the products: a table, an ingest or a place on
 * the way is refused by name, with the way it was reached by. The file compiles by itself, beside the models that the project
 * depends on, which it names and does not hold.
 */
public final class PublicFile {

    private final ModelContext ctx;
    /** The project's elements in their public form, in its order, and what finds each: its path, a function's signature. */
    private final List<Held> own = new ArrayList<>();
    private final Map<String, List<Held>> byName = new LinkedHashMap<>();
    private final List<Protocol.PSection> sections = new ArrayList<>();
    private final Map<Held, String> reachedBy = new IdentityHashMap<>();
    private final Deque<Held> toRead = new ArrayDeque<>();
    /** The mappings of its model groups that a published data space names, by product. */
    private final Map<String, Set<String>> groups = new LinkedHashMap<>();
    /** What it names of the models the project depends on. */
    private final Set<String> theirs = new LinkedHashSet<>();
    private final List<String> leftOut = new ArrayList<>();

    /** One element: as it is printed, and as its names are resolved. */
    private record Held(Protocol.Element printed, PackageableElement resolved) {
        String name() {
            return resolved.qualifiedName();
        }
    }

    /**
     * The file that publishes {@code dataSpaces} of {@code project}, or its one data space where none is named.
     *
     * @param dependencies the models the project depends on, each another team's own file
     */
    public static String of(List<Compiler.ModelSource> project, List<Compiler.ModelSource> dependencies,
            List<String> dataSpaces) {
        try (var planning = com.legend.base.RunScope.plans("a team's public file")) {
            PublicFile file = new PublicFile(Compiler.compileModel(project, dependencies), project);
            String text = file.text(file.named(dataSpaces));
            String broken = failure(text, dependencies);
            if (broken != null) {
                throw refusal("the public file does not compile by itself: " + broken, file.own.getFirst().name());
            }
            return text;
        }
    }

    private static @Nullable String failure(String text, List<Compiler.ModelSource> dependencies) {
        try {
            return Compiler.compileAllBodies(Compiler.compileModel(List.of(new Compiler.ModelSource("the public file", text)),
                    dependencies)).entrySet().stream().map(e -> e.getKey() + ": " + e.getValue()).findFirst().orElse(null);
        } catch (LegendCompileException e) {
            return String.valueOf(e.getMessage());
        }
    }

    private PublicFile(ModelContext ctx, List<Compiler.ModelSource> project) {
        this.ctx = ctx;
        List<Protocol.Element> elements = new ArrayList<>();
        for (Compiler.ModelSource source : project) {
            for (Protocol.Element e : com.legend.door.Parse.elements(source.text())) {
                if (e instanceof Protocol.PSectionIndex index) {
                    sections.addAll(index.sections());
                } else {
                    elements.add(e.forAnyReader());
                }
            }
        }
        List<PackageableElement> resolved = NameResolver.resolveAlongside(com.legend.door.Parse.model(
                Protocol.PureModelContextData.of(elements, sections)), NameUniverse.of(ctx.resolutionUniverse(), ctx::isFunction), null)
                .elements();
        for (int i = 0; i < elements.size(); i++) {
            Held held = new Held(elements.get(i), resolved.get(i));
            own.add(held);
            byName.computeIfAbsent(held.name(), n -> new ArrayList<>()).add(held);
            if (held.resolved() instanceof Function f) {
                byName.computeIfAbsent(SignatureMangle.mangle(f), n -> new ArrayList<>()).add(held);
            }
        }
    }

    private List<DataSpaceDefinition> named(List<String> dataSpaces) {
        List<DataSpaceDefinition> its = own.stream().map(Held::resolved).filter(DataSpaceDefinition.class::isInstance)
                .map(DataSpaceDefinition.class::cast).toList();
        String all = its.stream().map(DataSpaceDefinition::qualifiedName).collect(Collectors.joining(", "));
        if (dataSpaces.isEmpty()) {
            if (its.size() != 1) {
                throw new IllegalArgumentException(its.isEmpty() ? "the project has no data space, and that is what other teams"
                        + " are given: write one that names a model group of its data product" : "the project has several data"
                        + " spaces (" + all + "): name those to publish");
            }
            return its;
        }
        return new java.util.LinkedHashSet<>(dataSpaces).stream().map(name -> its.stream().filter(d -> d.qualifiedName().equals(name)).findFirst()
                .orElseThrow(() -> new IllegalArgumentException("the project has no data space " + name + (its.isEmpty() ? ""
                        : " (it has " + all + ")")))).toList();
    }

    private String text(List<DataSpaceDefinition> dataSpaces) {
        dataSpaces.forEach(d -> reach(d.qualifiedName(), ""));
        Map<String, Protocol.PDataProduct> products = new LinkedHashMap<>();
        Map<String, Set<String>> deployed = new LinkedHashMap<>();
        while (!toRead.isEmpty()) {
            read(toRead.pop(), products, deployed);
            if (toRead.isEmpty()) {
                associations();
            }
        }
        Map<Protocol.Element, Protocol.Element> printed = new IdentityHashMap<>();
        for (Held held : own) {
            if (reachedBy.containsKey(held)) {
                printed.put(held.printed(), products.getOrDefault(held.name(), null) instanceof Protocol.PDataProduct p ? p
                        : held.printed());
            }
        }
        List<Protocol.Element> beside = new ArrayList<>();
        deployed.forEach((deployment, its) -> place(deployment, its, printed));
        products.values().forEach(p -> beside.add(facts(p)));
        return heading(dataSpaces) + ModelComposer.model(printed(printed, beside)) + "\n";
    }

    private void read(Held held, Map<String, Protocol.PDataProduct> products, Map<String, Set<String>> deployed) {
        for (String name : NameResolver.named(held.resolved())) {
            reach(name, held.name());
        }
        if (held.resolved() instanceof FunctionDefinition f && !NameResolver.islands(f).isEmpty()) {
            inTexts(f).forEach(name -> reach(name, held.name()));
        }
        switch (held.resolved()) {
            case DataSpaceDefinition space -> {
                for (DataSpaceDefinition.ExecutionContext c : space.executionContexts()) {
                    DataSpaceDefinition.MappingProvider by = c.mappingProvider();
                    if (by != null) {
                        String mapping = DataSpaceIncludes.providedMapping(by, ctx::findDataProduct);
                        groups.computeIfAbsent(by.element(), p -> new LinkedHashSet<>()).add(mapping);
                        reach(mapping, by.element());
                    }
                }
                listed(space).forEach(e -> reach(e, space.qualifiedName()));
            }
            case DataProductDefinition product -> products.put(product.qualifiedName(), columns(product.qualifiedName(),
                    (Protocol.PDataProduct) held.printed(), deployed));
            default -> {
            }
        }
    }

    /** What {@code function} reads by a query text of another language, whose names the type-checker alone reads: its stores,
     *  its classes and its products. */
    private List<String> inTexts(FunctionDefinition function) {
        List<String> its = new ArrayList<>();
        if (!(function.body() instanceof com.legend.model.FunctionBody.Statements body) || body.statements().isEmpty()) {
            return its;
        }
        com.legend.model.FunctionId id = com.legend.model.FunctionId.of(function);
        // the type-checker is a query's: this one, never typed itself, is of the function's own statement
        com.legend.compiler.spec.SpecCompiler specs = Compiler.queryResolved(ctx, body.statements().getFirst()).specs();
        for (com.legend.compiler.element.TypedFunction f : ctx.findFunction(function.qualifiedName())) {
            if (id.equals(f.id())) {
                specs.compile(f).body().forEach(statement -> read(statement, its));
            }
        }
        return its;
    }

    /** What {@code node} reads, added to {@code its}: of an access point, the product and what it is given, never what is
     *  behind it. */
    private static void read(TypedSpec node, List<String> its) {
        switch (node) {
            case TypedTableReference table -> its.add(table.store());
            case TypedGetAll all -> its.add(all.classFqn());
            case TypedAccessPointRead product -> {
                its.add(product.product());
                product.values().forEach(value -> read(value, its));
                return;
            }
            default -> {
            }
        }
        node.children().forEach(child -> read(child, its));
    }

    /** The classes, the enumerations and the associations of the packages that {@code space} lists, and all else it lists by
     *  its name. */
    private List<String> listed(DataSpaceDefinition space) {
        List<String> not = space.elements().stream().filter(e -> e.startsWith("-")).map(e -> e.substring(1)).toList();
        List<String> its = new ArrayList<>();
        for (String e : space.elements()) {
            if (byName.containsKey(e) || ctx.otherTeams().have(e)) {
                its.add(e);
            } else if (!e.startsWith("-")) {
                own.stream().filter(h -> h.name().startsWith(e + "::") && (h.resolved() instanceof ClassDefinition
                        || h.resolved() instanceof EnumDefinition || h.resolved() instanceof AssociationDefinition)
                        && not.stream().noneMatch(n -> h.name().equals(n) || h.name().startsWith(n + "::"))).forEach(h ->
                                its.add(h.name()));
            }
        }
        return its;
    }

    private void reach(String name, String by) {
        if (ctx.otherTeams().have(name)) {
            theirs.add(name);
        }
        for (Held held : byName.getOrDefault(name, List.of())) {
            if (reachedBy.containsKey(held)) {
                continue;
            }
            reachedBy.put(held, by);
            String why = whyNot(held);
            if (why != null) {
                throw refusal(why, held.name());
            }
            // its columns are asked for where all else that it reaches is this team's to give
            if (held.resolved() instanceof DataProductDefinition) {
                toRead.addLast(held);
            } else {
                toRead.addFirst(held);
            }
        }
    }

    /** An association between two classes that are given is one more thing to ask of them. */
    private void associations() {
        for (Held held : own) {
            if (held.resolved() instanceof AssociationDefinition a && !reachedBy.containsKey(held)
                    && Stream.of(a.property1(), a.property2()).allMatch(end -> gives(end.targetClassFqn()))) {
                reach(held.name(), a.property1().targetClassFqn());
            }
        }
    }

    private boolean gives(String type) {
        return theirs.contains(type) || byName.getOrDefault(type, List.of()).stream().anyMatch(reachedBy::containsKey);
    }

    /** Why {@code held} is not given to others; null where it is. */
    private @Nullable String whyNot(Held held) {
        String its = String.valueOf(own.stream().map(Held::resolved).filter(DataProductDefinition.class::isInstance).map(
                PackageableElement::qualifiedName).collect(Collectors.joining(" or ")));
        String product = its.isEmpty() ? "a data product" : "the data product " + its;
        return switch (held.resolved()) {
            case ClassDefinition c -> null;
            case EnumDefinition e -> null;
            case AssociationDefinition a -> null;
            case ProfileDefinition p -> null;
            case MeasureDefinition m -> null;
            case PrimitiveExtensionDefinition p -> null;
            case FunctionDefinition f -> null;
            case LegacyMappingDefinition m -> null;
            case CleanSheetMappingDefinition m -> null;
            case DataSpaceDefinition d -> null;
            case DataProductDefinition d -> null;
            case IngestDefinition i -> way(held) + " the ingest " + held.name() + ", which is this team's own: put what is read"
                    + " of it there in an access point of " + product + ", and read that, as in #P{" + (its.isEmpty()
                    ? "desk::Book" : its.split(" ")[0]) + ".positions}#";
            case DatabaseDefinition d -> way(held) + " the store " + held.name() + ", which is this team's own: put what is read"
                    + " of it there in an access point of " + product + ", and read that, as in #P{" + (its.isEmpty()
                    ? "desk::Book" : its.split(" ")[0]) + ".positions}#";
            case DeploymentDefinition d -> aPlace(held);
            case RuntimeDefinition r -> aPlace(held);
            case ConnectionDefinition c -> aPlace(held);
            default -> way(held) + " " + held.name() + ", and what others are given is classes, their mappings and their"
                    + " functions, on a data product: take it out";
        };
    }

    private String aPlace(Held held) {
        return way(held) + " " + held.name() + ", a place where this team's own questions run: take it out, since whoever asks"
                + " says where";
    }

    /** What leads from the data space to {@code held}, for a refusal. */
    private String way(Held held) {
        List<String> path = new ArrayList<>();
        for (String at = reachedBy.get(held); at != null && !at.isEmpty() && !path.contains(at);) {
            path.addFirst(at);
            at = byName.getOrDefault(at, List.of()).stream().map(reachedBy::get).filter(Objects::nonNull).findFirst()
                    .orElse(null);
        }
        return path.getFirst() + " is not published: it reaches" + (path.size() == 1 ? "" : ", by " + String.join(" and ",
                path.subList(1, path.size())) + ",");
    }

    /** {@code product} with the columns of its access points, each deployment that makes them noted in {@code deployed}. */
    private Protocol.PDataProduct columns(String product, Protocol.PDataProduct printed, Map<String, Set<String>> deployed) {
        if (byName.containsKey(PublishedColumns.profileOf(product))) {
            throw refusal("the data product " + product + " is not published: its public file says what its columns do not in a"
                    + " profile of the name " + PublishedColumns.profileOf(product) + ", which this project has already: name"
                    + " that otherwise", PublishedColumns.profileOf(product));
        }
        List<String> on = ctx.deployments().map(DeploymentDefinition::deployment).filter(d -> d.history() != null
                && d.deploys().contains(product) && !ctx.otherTeams().have(d.qualifiedName())).map(
                        Protocol.PDeployment::qualifiedName).toList();
        if (on.isEmpty()) {
            throw refusal("the data product " + product + " is not published: others read it as it is deployed, and no"
                    + " deployment of this project that keeps a history deploys it: name it in the deploys of one, and deploy"
                    + " that", product);
        }
        on.forEach(d -> deployed.computeIfAbsent(d, x -> new LinkedHashSet<>()).add(product));
        Protocol.PDataProduct its = ctx.findDataProduct(product).orElseThrow().dataProduct();
        List<Protocol.PAccessPointGroup> kept = new ArrayList<>();
        for (int g = 0; g < its.accessPointGroups().size(); g++) {
            Protocol.PAccessPointGroup group = its.accessPointGroups().get(g);
            List<Protocol.PLakehouseAccessPoint> points = new ArrayList<>();
            for (int p = 0; p < group.accessPoints().size(); p++) {
                Protocol.PLakehouseAccessPoint made = columns(product, group.accessPoints().get(p), on);
                if (made != null) {
                    points.add(made);
                }
            }
            String mapping = group.mapping() != null && groups.getOrDefault(product, Set.of()).contains(group.mapping())
                    ? group.mapping() : null;
            if (mapping != null || !points.isEmpty()) {
                kept.add(printed.accessPointGroups().get(g).withNames(mapping, points));
            }
        }
        return printed.withGroups(kept);
    }

    private Protocol.@Nullable PLakehouseAccessPoint columns(String product, Protocol.PLakehouseAccessPoint point,
            List<String> on) {
        String path = product + "." + point.id();
        Protocol.PLakehouseAccessPoint made = null;
        String by = null;
        for (String deployment : on) {
            Protocol.PLakehouseAccessPoint its = AccessPointPlanner.withoutItsLogic(ctx, deployment, product, point);
            if (its == null) {
                continue;
            }
            PublishedColumns columns = Objects.requireNonNull(PublishedColumns.of(product, its));
            if (made != null && !columns.equals(PublishedColumns.of(product, made))) {
                throw refusal("the access point " + path + " is not published: " + by + " and " + deployment + " do not make the"
                        + " same of it (" + said(Objects.requireNonNull(PublishedColumns.of(product, made))) + ", and "
                        + said(columns) + "), and the file says one: give its columns their types in its function, as in"
                        + " ->cast(@Numeric(38,4))", path);
            }
            made = its;
            by = deployment;
            for (PublishedColumns.Column c : columns.columns()) {
                if (c.type() instanceof TypeExpression.NameRef type) {
                    reach(type.name(), product);
                }
            }
        }
        if (made == null) {
            leftOut.add(path + ", which is for " + point.targetEnvironment() + ", where no deployment of this team's makes it");
        }
        return made;
    }

    private static String said(PublishedColumns its) {
        return its.columns().stream().map(c -> c.name() + ": " + c.held() + c.filled()).collect(Collectors.joining(", "))
                + its.facts().entrySet().stream().map(f -> " " + f.getKey().said(f.getValue())).collect(Collectors.joining());
    }

    /** Where {@code its}, products of this team's, are deployed: {@code deployment} and its connection, without what else it
     *  lands and how it signs in. */
    private void place(String deployment, Set<String> its, Map<Protocol.Element, Protocol.Element> printed) {
        Protocol.PDeployment d = ctx.findDeployment(deployment).orElseThrow().deployment().forAnyReader();
        String connection = Objects.requireNonNull(d.history()).connection();
        printed.put(printedOf(deployment), d.withNames(d.deploys().stream().filter(its::contains).toList(), List.of(), null,
                d.history()));
        Protocol.PConnection c = (Protocol.PConnection) printedOf(connection);
        if (!(c.value() instanceof Protocol.PRelationalDatabaseConnection)) {
            throw refusal("the deployment " + deployment + " keeps its history on " + connection + ", which is no database's"
                    + " connection", deployment);
        }
        printed.put(c, c);
    }

    private Protocol.Element printedOf(String name) {
        return Objects.requireNonNull(byName.get(name)).getFirst().printed();
    }

    /** The profile that says of {@code product}'s access points what their columns do not. */
    private static Protocol.Element facts(Protocol.PDataProduct product) {
        return Protocol.PProfile.of(product.pkg(), PublishedColumns.profileOf(product.name()), Stream.of(
                PublishedColumns.Fact.values()).flatMap(f -> Stream.of(f.said(true), f.said(false))).toList());
    }

    /** What is printed, each element in its own section, with the imports of that section that something in it needs. */
    private Protocol.PureModelContextData printed(Map<Protocol.Element, Protocol.Element> printed, List<Protocol.Element> beside) {
        List<Protocol.Element> out = new ArrayList<>();
        Map<String, Collection<String>> names = new LinkedHashMap<>();
        for (Held held : own) {
            Protocol.Element its = printed.get(held.printed());
            if (its != null) {
                out.add(its);
                names.put(Protocol.pathOf(its), NameResolver.named(held.resolved()));
            }
        }
        List<Protocol.PSection> kept = new ArrayList<>();
        for (Protocol.PSection s : sections) {
            List<String> its = s.elements().stream().filter(e -> e != null && names.containsKey(e)).toList();
            if (!its.isEmpty()) {
                kept.add(s.keeping(its, s.imports().stream().filter(i -> its.stream().anyMatch(e -> Objects.requireNonNull(
                        names.get(e)).stream().anyMatch(n -> n.startsWith(i + "::")))).toList()));
            }
        }
        out.addAll(beside);
        return Protocol.PureModelContextData.of(out, kept);
    }

    private String heading(List<DataSpaceDefinition> dataSpaces) {
        List<String> lines = new ArrayList<>(List.of("What " + dataSpaces.stream().map(DataSpaceDefinition::qualifiedName)
                .collect(Collectors.joining(" and ")) + (dataSpaces.size() == 1 ? " gives" : " give")
                + " to other teams, as legend-lite wrote it from this team's project. Do not edit it: have it written"
                + " again.", "Hand it over as a dependency, a file beside your own"
                + " text: --dependency FILE in a command, dependencies=[TEXT] in Python."));
        if (!theirs.isEmpty()) {
            lines.add("It needs other teams' files beside it, those that hold " + String.join(", ", theirs) + ".");
        }
        leftOut.forEach(o -> lines.add("Not in it: " + o + "."));
        return lines.stream().map(l -> "// " + l + "\n").collect(Collectors.joining()) + "\n";
    }

    private static ModelException refusal(String why, String element) {
        return new ModelException(LegendCompileException.Phase.MODEL, why, element);
    }
}
