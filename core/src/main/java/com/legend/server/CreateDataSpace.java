// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import static com.legend.server.ModelChanges.arrOf;
import static com.legend.server.ModelChanges.element;
import static com.legend.server.ModelChanges.isIdentifier;
import static com.legend.server.ModelChanges.literal;
import static com.legend.server.ModelChanges.quotedIfNeeded;
import static com.legend.server.ModelChanges.refused;

import com.legend.base.Nullable;
import com.legend.compiler.element.MappingIncludes;
import com.legend.compiler.element.ModelContext;
import com.legend.json.Json;
import com.legend.model.MappingDefinition;
import com.legend.protocol.Protocol;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/**
 * CREATE A DATA SPACE (docs/DATACUBE_MODEL_DESIGN_2026_10_10.md §15.1, §15.6a; an action of {@link ModelChanges}): the
 * page's model as one front door, as Legend Query lists models -- {@code <pkg>::<Name>}, its one execution context the
 * place's (the model's mapping and the one runtime that names it; named after the runtime, {@code Browser}), its
 * classes the ones named or, none named, every class of the package's domain; a title and a description when given. One over a
 * data product names that product, by its model group, and no place: of a product with no classes yet the first of them are
 * made too, from its columns, and the model group is put in the product.
 */
final class CreateDataSpace {

    private static final String GROUP_DESCRIPTION = "Its classes";

    private CreateDataSpace() {
    }

    /** {@code spec}: {@code {"name", "title"?, "description"?, "classes"?, "product"?}}; the data space's path. */
    static String apply(ModelChanges m, String pkg, Json.Obj spec, @Nullable ModelContext before) {
        ModelChanges.only(spec, "a data space to make", "name", "title", "description", "classes", "product");
        String name = spec.getString("name");
        if (!isIdentifier(name)) {
            throw refused("a data space's name is a Pure name: '" + name + "'");
        }
        String path = pkg + "::" + name;
        String mapping = pkg + "::mapping::Model";
        if (before != null) {
            return overAProduct(m, pkg, path, spec, before);
        }
        if (m.get(mapping) == null) {
            throw refused("the model has no mapping yet (" + mapping + "): make its classes first");
        }
        // one there already over another mapping -- written in Studio, say -- is not written over
        Json.Obj existing = m.get(path);
        if (existing != null && "dataSpace".equals(existing.getStringOr("_type", "")) && !over(existing, mapping)) {
            throw refused("'" + path + "' is already in the project, not made here: name this data space otherwise");
        }
        String runtime = m.runtimeNaming(mapping);
        Json.Obj rt = m.get(runtime);
        String context = rt == null ? runtime : rt.getString("name");
        List<String> classes = new ArrayList<>();
        for (Json.Node n : arrOf(spec, "classes").items()) {
            String cls = ((Json.Str) n).value();
            Json.Obj c = m.get(cls);
            if (c == null || !"class".equals(c.getStringOr("_type", ""))) {
                throw refused("the project has no class " + cls);
            }
            classes.add(cls);
        }
        if (classes.isEmpty()) {
            classes.addAll(m.classesOf(pkg));
        }
        if (classes.isEmpty()) {
            throw refused("a data space shows a model's classes, and " + pkg + " has none yet");
        }
        m.put(written(path, spec, context, "mapping: " + mapping + ";\n      defaultRuntime: " + runtime + ";", classes));
        return path;
    }

    /** The data space {@code path} over the data product that {@code spec} names, by its model group: its own, or the one put in
     *  it for the classes just made in {@code pkg}. */
    private static String overAProduct(ModelChanges m, String pkg, String path, Json.Obj spec, ModelContext before) {
        String product = spec.getString("product");
        if (m.get(path) != null) {
            throw refused("'" + path + "' is already in the project: name this data space otherwise");
        }
        List<String> classes = new ArrayList<>();
        Protocol.PAccessPointGroup its = modelGroupOf(product, before);
        String group;
        if (its != null) {
            group = its.id();
            MappingIncludes.bindings(before, before.findMapping(Objects.requireNonNull(its.mapping())).orElseThrow()).stream()
                    .map(MappingDefinition.ClassBinding::classFqn).distinct().forEach(classes::add);
            m.notes.add(product + " has the model group " + group + " already, over " + its.mapping() + ": the data space is on"
                    + " that, and no class is made");
        } else {
            group = modelGroupId(product, before);
            String mapping = pkg + "::mapping::Model";
            classes.addAll(m.classesOf(pkg));
            m.addModelGroup(product, group, GROUP_DESCRIPTION, mapping);
            m.notes.add("put in " + product + ", and nothing else of its text changed: the access point group " + group + " ('"
                    + GROUP_DESCRIPTION + "') Model { mapping: " + mapping + "; } [ ]");
        }
        m.put(written(path, spec, "model", "mappingProvider: " + product + "." + quotedIfNeeded(group) + ";", classes));
        return path;
    }

    /** The one model group of {@code product}, whose classes its readers ask; null where it has none. */
    static Protocol.@Nullable PAccessPointGroup modelGroupOf(String product, ModelContext before) {
        List<Protocol.PAccessPointGroup> its = groupsOf(product, before).stream().filter(g -> g.mapping() != null).toList();
        if (its.size() > 1) {
            throw refused("the data product " + product + " has the model groups " + String.join(" and ", its.stream().map(
                    Protocol.PAccessPointGroup::id).toList()) + ": write the data space on the one you mean, mappingProvider: "
                    + product + "." + quotedIfNeeded(its.getFirst().id()));
        }
        return its.isEmpty() ? null : its.getFirst();
    }

    private static List<Protocol.PAccessPointGroup> groupsOf(String product, ModelContext before) {
        return before.findDataProduct(product).orElseThrow().dataProduct().accessPointGroups();
    }

    private static String modelGroupId(String product, ModelContext before) {
        List<String> taken = groupsOf(product, before).stream().map(Protocol.PAccessPointGroup::id).toList();
        String id = "model";
        for (int i = 2; taken.contains(id); i++) {
            id = "model" + i;
        }
        return id;
    }

    /** The data space {@code path} of one context, which names {@code by} what its classes are filled. */
    private static Json.Obj written(String path, Json.Obj spec, String context, String by, List<String> classes) {
        StringBuilder text = new StringBuilder("###DataSpace\nDataSpace " + path + "\n{\n  executionContexts:\n  [\n"
                + "    {\n      name: " + literal(context) + ";\n      " + by + "\n    }\n  ];\n  defaultExecutionContext: "
                + literal(context) + ";\n");
        String title = spec.getStringOr("title", null);
        if (title != null && !title.strip().isEmpty()) {
            text.append("  title: ").append(literal(title.strip())).append(";\n");
        }
        String description = spec.getStringOr("description", null);
        if (description != null && !description.strip().isEmpty()) {
            text.append("  description: ").append(literal(description.strip())).append(";\n");
        }
        text.append("  elements:\n  [\n    ").append(String.join(",\n    ", classes)).append("\n  ];\n}\n");
        return element(text.toString());
    }

    /** A class for each access point of the data product {@code product} that takes no parameters, each column a property. */
    static List<CreateClass.Made> classesOf(ModelChanges m, String pkg, String product, ModelContext before) {
        List<CreateClass.Made> made = new ArrayList<>();
        for (Protocol.PAccessPointGroup group : groupsOf(product, before)) {
            for (Protocol.PLakehouseAccessPoint point : group.accessPoints()) {
                if (point.func().parameters().isEmpty()) {
                    made.add(CreateClass.ofAProduct(m, pkg, ModelChanges.identifier(ModelChanges.camelCase(point.id(), true)),
                            point.description(), product, point.id(), before));
                } else {
                    m.notes.add(product + "." + point.id() + " makes no class: a class is made of rows asked for with no"
                            + " parameters");
                }
            }
        }
        if (made.isEmpty()) {
            throw refused("the data product " + product + " has no access point that gives rows without parameters, so no class"
                    + " is made of it");
        }
        return made;
    }

    /** Whether each execution context of the data space {@code e} is over {@code mapping}. */
    private static boolean over(Json.Obj e, String mapping) {
        List<Json.Node> contexts = arrOf(e, "executionContexts").items();
        for (Json.Node n : contexts) {
            if (!mapping.equals(ModelChanges.objOf((Json.Obj) n, "mapping").getStringOr("path", ""))) {
                return false;
            }
        }
        return !contexts.isEmpty();
    }
}
