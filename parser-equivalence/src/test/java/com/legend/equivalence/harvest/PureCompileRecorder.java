// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.equivalence.harvest;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.finos.legend.pure.m4.coreinstance.SourceInformation;
import org.finos.legend.pure.m4.exception.PureException;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Map;
import java.util.Objects;
import java.util.function.Supplier;

/**
 * The sink behind the legend-pure compile harvest's runtime ({@code RecordingPureRuntime}, 2026-12-21): one JSON line a
 * compile a legend-pure test asks for -- the test JUnit was running ({@link #running}), the model (its sources, id and
 * text, in the order the test created them) and legend-pure's own outcome: {@code compiles}; {@code refuses} with the
 * {@code PureException}'s class, info and position (a parser's or a compiler's error, the cause chain searched as
 * upstream's assertions search it); or {@code crashes} when the throw holds no {@code PureException}. The dump is
 * {@link PureCompileHarvest}'s, named before any shim loads; {@link PureCompileSnapshot} makes the snapshot of it.
 */
public final class PureCompileRecorder
{
    private PureCompileRecorder()
    {
    }

    /** The dump, NAMED by the harvest program before any shim runs; a run that does not name it is not a harvest. */
    private static final Path OUT = Path.of(Objects.requireNonNull(System.getProperty("pure.fixture.dump"),
            "-Dpure.fixture.dump names the harvest's dump"));
    private static final ObjectMapper JSON = new ObjectMapper();

    /** The test JUnit runs now ({@code Class#method}, or {@code Class#(class)} around a class's own set-up). */
    private static String running = "?";
    private static int compiles;

    /** The test JUnit runs from now on: {@link PureCompileHarvest}'s listener, as JUnit starts and finishes each. */
    public static void running(String test)
    {
        running = test;
    }

    /** The compiles recorded so far (the harvest's receipt). */
    public static int compiles()
    {
        return compiles;
    }

    /** Runs {@code compile}, records {@code model} with what it did, and returns or throws what it did. */
    public static <T> T observe(Map<String, String> model, Supplier<T> compile)
    {
        T result;
        try
        {
            result = compile.get();
        }
        catch (RuntimeException | Error e)
        {
            write(model, e);
            throw e;
        }
        write(model, null);
        return result;
    }

    private static void write(Map<String, String> model, Throwable thrown)
    {
        ObjectNode row = JSON.createObjectNode();
        row.put("test", running);
        ArrayNode sources = row.putArray("sources");
        model.forEach((id, text) -> sources.addObject().put("id", id).put("text", text));
        if (thrown == null)
        {
            row.put("verdict", "compiles");
        }
        else
        {
            PureException pure = PureException.findPureException(thrown);
            row.put("verdict", pure == null ? "crashes" : "refuses");
            Throwable shown = pure == null ? thrown : pure;
            row.put("exception", shown.getClass().getSimpleName());
            row.put("info", pure == null ? String.valueOf(thrown.getMessage()) : pure.getInfo());
            SourceInformation at = pure == null ? null : pure.getSourceInformation();
            if (at != null)
            {
                row.put("at", at.getSourceId() + ":" + at.getLine() + ":" + at.getColumn());
            }
        }
        compiles++;
        try
        {
            Files.writeString(OUT, JSON.writeValueAsString(row) + "\n", StandardCharsets.UTF_8,
                    StandardOpenOption.CREATE, StandardOpenOption.APPEND);
        }
        catch (IOException e)
        {
            throw new UncheckedIOException(e);
        }
    }
}
