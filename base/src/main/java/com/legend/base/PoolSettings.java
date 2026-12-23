// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.base;

import java.time.Duration;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;

/**
 * WHAT A PROCESS KEEPS OPEN TO ITS DATABASES, and for how long: the most connections to one server database at once
 * ({@code connections}), how long what no request uses stays open ({@code idle}), how long a connection is lent for
 * ({@code lifetime}), how often what has expired is looked for ({@code evictEvery}; never: zero), and the most database
 * files and in-memory databases kept ({@code databases}). A server's settings, set once where it starts and read where
 * exec makes its pool ({@code exec.ConnectionPool}), at the first run; {@link #DEFAULT} in a process that sets none.
 * They change no value an answer holds.
 */
public record PoolSettings(int connections, Duration idle, Duration lifetime, Duration evictEvery, int databases) {

    /** 100 connections (legend-engine's pool size, {@code legend.relational.maxPoolSize}), 10 minutes idle, 30 minutes
     *  a connection (HikariCP's), looked for every minute, 64 databases (each holds an engine's threads and memory). */
    public static final PoolSettings DEFAULT = new PoolSettings(100, Duration.ofMinutes(10), Duration.ofMinutes(30),
            Duration.ofMinutes(1), 64);

    private static final AtomicReference<PoolSettings> IN_FORCE = new AtomicReference<>(DEFAULT);

    public PoolSettings {
        if (connections < 1 || databases < 1 || idle.isNegative() || lifetime.isNegative() || evictEvery.isNegative()) {
            throw new IllegalArgumentException("a pool's settings: one connection a database and one database kept at"
                    + " least, and no duration less than none; not " + connections + ", " + databases + ", " + idle
                    + ", " + lifetime + ", " + evictEvery);
        }
    }

    /** {@code settings} in force from now on, for the pool this process has yet to make, and those they replace. */
    public static PoolSettings set(PoolSettings settings) {
        return IN_FORCE.getAndSet(Objects.requireNonNull(settings, "settings"));
    }

    /** The settings in force. */
    public static PoolSettings inForce() {
        return IN_FORCE.get();
    }
}
