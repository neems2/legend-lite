// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

import com.legend.model.ConnectionDefinition.DatabaseType;

import java.util.Properties;

/** Databricks's sessions: a real account's SQL warehouse ({@link CloudBackend}): its {@code hostname} and
 *  {@code httpPath} declared. */
final class DatabricksBackend extends CloudBackend {

    static final DatabricksBackend INSTANCE = new DatabricksBackend();

    private DatabricksBackend() {
    }

    @Override
    public DatabaseType type() {
        return DatabaseType.Databricks;
    }

    @Override
    public String name() {
        return "databricks";
    }

    @Override
    String specificationAndAuth(Properties p) {
        return "specification: Databricks { hostname: " + quoted(p, "hostname") + "; port: '443'; protocol:"
                + " 'https'; httpPath: " + quoted(p, "httpPath") + "; };\n  auth: ApiToken { apiToken:"
                + " 'databricks.token'; }";
    }

    /** {@inheritDoc} The warehouse the file names and its token, each an option of its own: a URI would carry the token.
     *  A setting with no counterpart is refused by name; the JDBC URL says what {@code hostname} and {@code httpPath}
     *  do. */
    @Override
    public java.util.Map<String, String> adbcOptions() {
        java.util.Map<String, String> given = settings();
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        out.put("databricks.auth_type", "pat");
        out.put("databricks.port", "443");
        for (java.util.Map.Entry<String, String> one : given.entrySet()) {
            switch (one.getKey()) {
                case "url" -> { }
                case "hostname" -> out.put("databricks.server_hostname", one.getValue());
                case "httpPath" -> out.put("databricks.http_path", one.getValue());
                case "property.PWD" -> out.put("databricks.access_token", one.getValue());
                case "property.UID" -> {
                    if (!one.getValue().equals("token")) {
                        throw new IllegalStateException("databricks.property.UID is not 'token': its ADBC driver is"
                                + " opened with a token alone");
                    }
                }
                default -> throw new IllegalStateException("databricks." + one.getKey() + " has no ADBC option");
            }
        }
        for (String needed : java.util.List.of("server_hostname", "http_path", "access_token")) {
            if (!out.containsKey("databricks." + needed)) {
                throw new IllegalStateException("the account's file gives no databricks " + needed);
            }
        }
        return out;
    }
}
