"""POSTGRESQL_ADBC_COMPATIBLE: the target_compatible_with of a target that reads the embedded Postgres through ADBC."""

load("//tools/platforms:defs.bzl", "compatible_with")
load("//tools/postgres:postgres.bzl", "BUILDS")
load(":drivers.bzl", "DRIVERS")

# where both are pinned: the server, and its driver
POSTGRESQL_ADBC_COMPATIBLE = compatible_with([p for p in BUILDS if p in DRIVERS["postgresql"].archives])
