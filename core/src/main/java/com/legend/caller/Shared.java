// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.caller;

import com.legend.base.Nullable;

import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

/**
 * A DATABASE INSIDE A SERVER THAT SEVERAL PEOPLE SHARE (docs/designs/2027-01-01-one-duckdb-for-several-people.md): what
 * its server was started with. Its file, the catalogs beside it, the realm of its people, the one account that gives
 * and takes their rights, and where the record of those rights is kept. It holds no right itself: the record is a
 * database's, asked each time. It is configuration, never part of a plan: said once as the server starts and read by
 * every run of the process, whatever way its request came in. A process that said none opens what a model names.
 */
public final class Shared implements AutoCloseable {

    private static final AtomicReference<@Nullable Shared> STARTED = new AtomicReference<>();

    private final Path file;
    private final List<Map.Entry<String, String>> catalogs;
    private final String realm;
    private final String entitlements;
    private final Map<String, String> environment;
    private final AtomicReference<@Nullable Set<String>> needNoGrant = new AtomicReference<>();

    private Shared(Path file, List<Map.Entry<String, String>> catalogs, String realm, String entitlements,
            Map<String, String> environment) {
        this.file = file.toAbsolutePath().normalize();
        this.catalogs = List.copyOf(catalogs);
        if (realm.isEmpty()) {
            throw new IllegalArgumentException("a server that answers several people on one database names the realm of"
                    + " its people");
        }
        this.realm = realm;
        this.entitlements = entitlements;
        this.environment = Collections.unmodifiableMap(new LinkedHashMap<>(environment));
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

    /** The file beside the database's that keeps the record of who was given what. */
    public String record() {
        return file + ".entitlements";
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
}
