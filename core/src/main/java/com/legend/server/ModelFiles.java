// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.server;

import com.legend.Compiler;
import com.legend.compiler.element.ModelContext;

import java.io.IOException;
import java.nio.charset.CharacterCodingException;
import java.nio.file.FileVisitOption;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

/** The model that a command line names, by its files: the project's own, and those that other teams gave it. */
final class ModelFiles {

    private static final String MODEL = "--model";
    private static final String DEPENDENCY = "--dependency";

    /** What a command that names a model says of {@code --dependency}. */
    static final String DEPENDENCY_USAGE =
            "  --dependency PATH    what another team gave this project to use (legend-lite publish): a .pure file, or a\n"
            + "                       folder of them. The model reads it and holds none of it; repeatable\n";

    private final List<String> models = new ArrayList<>();
    private final List<String> dependencies = new ArrayList<>();

    /** Whether {@code option} names a part of the model. */
    static boolean names(String option) {
        return option.equals(MODEL) || option.equals(DEPENDENCY);
    }

    /** {@code path} taken, where {@code option} names a part of the model; else false. */
    boolean take(String option, String path) {
        return names(option) && (option.equals(MODEL) ? models : dependencies).add(path);
    }

    /** These, which {@code command} cannot do without. */
    ModelFiles neededBy(String command) {
        if (models.isEmpty()) {
            throw new IllegalArgumentException(command + " needs a --model");
        }
        return this;
    }

    ModelContext compiled() throws IOException {
        return Compiler.compileModel(project(), others());
    }

    List<Compiler.ModelSource> project() throws IOException {
        return sources(MODEL, models);
    }

    List<Compiler.ModelSource> others() throws IOException {
        return sources(DEPENDENCY, dependencies);
    }

    /** The files of {@code paths}, each a .pure file or a folder of them, in the order they are named and sorted under
     *  each. */
    private static List<Compiler.ModelSource> sources(String option, List<String> paths) throws IOException {
        List<Compiler.ModelSource> sources = new ArrayList<>();
        for (String path : paths) {
            Path at = Path.of(path);
            if (!Files.exists(at)) {
                throw new IllegalArgumentException(option + " " + path + ": no such file or folder");
            }
            List<Path> files;
            try (Stream<Path> under = Files.walk(at, FileVisitOption.FOLLOW_LINKS)) {
                files = under.filter(f -> Files.isRegularFile(f) && (f.equals(at) || f.toString().endsWith(".pure")))
                        .sorted().toList();
            }
            if (files.isEmpty()) {
                throw new IllegalArgumentException(option + " " + path + ": no .pure file is under it");
            }
            for (Path file : files) {
                try {
                    sources.add(new Compiler.ModelSource(file.toString(), Files.readString(file)));
                } catch (CharacterCodingException e) {
                    throw new IllegalArgumentException("the model file " + file + " is no UTF-8 text", e);
                }
            }
        }
        return sources;
    }
}
