// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.caller;

import com.legend.base.Nullable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A DATABASE INSIDE A SERVER THAT SEVERAL PEOPLE SHARE (docs/designs/2027-01-01-one-duckdb-for-several-people.md): its
 * file, the catalogs beside it that the server was started with, the realm of its people, the one account that gives
 * and takes their rights, and what each of them was given. The database has no accounts of its own, so the server
 * keeps them: a right given or taken is one line added to a text file beside the database's, and the lines in their
 * order say what everybody has. It is configuration, never part of a plan: said once as the server starts and read by
 * every run of the process, whatever way its request came in. A process that said none opens what a model names.
 */
public final class Shared implements AutoCloseable {

    private static final AtomicReference<@Nullable Shared> STARTED = new AtomicReference<>();

    /** The one right kept: to read what a name answers. */
    private static final String READ = "read";

    private final Path file;
    private final String own;
    private final List<Map.Entry<String, String>> catalogs;
    private final String realm;
    private final String entitlements;
    private final Map<String, String> environment;
    private final Path given;
    /** How many lines of {@link #given} were read, and the rights they leave given. */
    private final AtomicReference<Map.Entry<Integer, Set<String>>> held;
    private final AtomicReference<@Nullable Set<String>> needNoGrant = new AtomicReference<>();

    private Shared(Path file, List<Map.Entry<String, String>> catalogs, String realm, String entitlements,
            Map<String, String> environment) {
        this.file = file.toAbsolutePath().normalize();
        String name = String.valueOf(this.file.getFileName());
        int dot = name.indexOf('.');
        this.own = lower(dot < 0 ? name : name.substring(0, dot));
        this.catalogs = List.copyOf(catalogs);
        if (realm.isEmpty()) {
            throw new IllegalArgumentException("a server that answers several people on one database names the realm of"
                    + " its people");
        }
        this.realm = realm;
        this.entitlements = entitlements;
        this.environment = Collections.unmodifiableMap(new LinkedHashMap<>(environment));
        this.given = Path.of(this.file + ".entitlements");
        this.held = new AtomicReference<>(read(true));
    }

    /**
     * This process is a server that answers several people on the database in {@code file}, from now until what this
     * returns is closed.
     *
     * @param file         the database's file
     * @param catalogs     the catalogs the server was started with, each its address and its warehouse there: the
     *                     only ones it signs in to
     * @param realm        the Kerberos realm whose people the server answers, each by their name without it
     * @param entitlements the account that gives and takes rights, and nobody else does
     * @param environment  the server's own environment, which holds the catalogs' keys under the names a model gives
     */
    public static Shared start(Path file, List<Map.Entry<String, String>> catalogs, String realm, String entitlements,
            Map<String, String> environment) {
        Shared shared = new Shared(file, catalogs, realm, entitlements, environment);
        if (!STARTED.compareAndSet(null, shared)) {
            throw new IllegalStateException("this server already has its database for several people");
        }
        return shared;
    }

    /** The database this process keeps for several people, or null in one started without it. */
    public static @Nullable Shared started() {
        return STARTED.get();
    }

    /** As a process started without one, from now on: a test's, which starts its own. */
    @Override
    public void close() {
        STARTED.compareAndSet(this, null);
    }

    /** The Kerberos realm of the people the server answers. */
    public String realm() {
        return realm;
    }

    /** The server's own environment, which holds its catalogs' keys. */
    public Map<String, String> environment() {
        return environment;
    }

    /** The database's file, as the server opens it whatever a model writes. */
    public String file() {
        return file.toString();
    }

    /** Whether {@code account} is the one that gives and takes rights. */
    public boolean entitles(String account) {
        return entitlements.equals(account);
    }

    /** Whether {@code path}, as a model writes it, is the database's file. */
    public boolean isItsFile(String path) {
        try {
            return file.equals(Path.of(path).toAbsolutePath().normalize());
        } catch (InvalidPathException e) {
            return false;
        }
    }

    /** Whether the server was started with the catalog at {@code uri}, warehouse {@code warehouse}. */
    public boolean has(String uri, String warehouse) {
        return catalogs.contains(Map.entry(uri, warehouse));
    }

    /** The database's own functions, which need no grant, as it listed them the once it was asked; null before. */
    public @Nullable Set<String> needNoGrant() {
        return needNoGrant.get();
    }

    /** {@link #needNoGrant()} from now on, where none was kept yet. */
    public void needNoGrant(Set<String> listed) {
        needNoGrant.compareAndSet(null, Collections.unmodifiableSet(new LinkedHashSet<>(listed)));
    }

    /** Whether {@code account} was given the right to read {@code name} of {@code schema}, each as a statement writes
     *  it: {@code catalog} is empty, or the file's own name, for a thing of the database's file, and the catalog's
     *  name for a table there. An account is one by its exact name, as its ticket has it. */
    public boolean reads(String account, String catalog, String schema, String name) {
        return held.get().getValue().contains(right(account, catalog, schema, name));
    }

    /**
     * {@code account} reads {@code name} of {@code schema} in {@code catalog} from now on, or no longer does. The
     * change is on the disk before this returns.
     */
    public void change(boolean gives, String account, String catalog, String schema, String name) {
        for (String part : List.of(account, catalog, schema, name)) {
            if (part.indexOf('\t') >= 0 || part.indexOf('\n') >= 0 || part.indexOf('\r') >= 0) {
                throw new IllegalArgumentException("a name with a tab or a line break in it is given no right");
            }
        }
        if (account.isEmpty() || schema.isEmpty() || name.isEmpty()) {
            throw new IllegalArgumentException("a right is given to an account, on a thing named by its schema and its"
                    + " name");
        }
        String line = (gives ? "+" : "-") + "\t" + right(account, catalog, schema, name) + "\n";
        try {
            // one write of one whole line at the file's end: two changes at once never mix
            Files.write(given, line.getBytes(StandardCharsets.UTF_8), StandardOpenOption.CREATE,
                    StandardOpenOption.APPEND, StandardOpenOption.DSYNC);
        } catch (IOException e) {
            throw new UncheckedIOException("the record of who was given what (" + given + ") did not take the change", e);
        }
        // the file's order is the order: whoever read more of its lines knows what is given now
        held.accumulateAndGet(read(false), (a, b) -> a.getKey() >= b.getKey() ? a : b);
    }

    private String right(String account, String catalog, String schema, String name) {
        String in = lower(catalog);
        return READ + "\t" + (in.equals(own) ? "" : in) + "\t" + lower(schema) + "\t" + lower(name) + "\t" + account;
    }

    /** What {@link #given} holds now. A last line with no end is another change on its way, left for whoever wrote it;
     *  in a file read {@code whole}, as the server starts, it is a change that was cut short, refused by name. */
    private Map.Entry<Integer, Set<String>> read(boolean whole) {
        String text;
        try {
            text = Files.exists(given) ? Files.readString(given, StandardCharsets.UTF_8) : "";
        } catch (IOException e) {
            throw new UncheckedIOException("the record of who was given what (" + given + ") could not be read", e);
        }
        int end = text.lastIndexOf('\n') + 1;
        if (whole && end != text.length()) {
            throw new IllegalStateException("the record of who was given what (" + given + ") ends in a line that was"
                    + " cut short: mend or remove that line");
        }
        Set<String> rights = new LinkedHashSet<>();
        int lines = 0;
        for (int at = 0; at < end; lines++) {
            int next = text.indexOf('\n', at);
            String line = text.substring(at, next);
            at = next + 1;
            boolean gives = line.startsWith("+\t");
            if (!gives && !line.startsWith("-\t") || line.split("\t", -1).length != 6
                    || !line.startsWith(READ + "\t", 2)) {
                throw new IllegalStateException("line " + (lines + 1) + " of the record of who was given what (" + given
                        + ") is no right given or taken: mend or remove that line");
            }
            if (gives) {
                rights.add(line.substring(2));
            } else {
                rights.remove(line.substring(2));
            }
        }
        return Map.entry(lines, Collections.unmodifiableSet(rights));
    }

    /** A thing's name as it is kept and compared: the database tells no case apart. */
    private static String lower(String name) {
        return name.toLowerCase(Locale.ROOT);
    }

    @Override
    public String toString() {
        return "Shared";
    }
}
