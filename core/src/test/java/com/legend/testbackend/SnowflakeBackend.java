// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

import com.legend.model.ConnectionDefinition.DatabaseType;

import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Proxy;
import java.sql.Connection;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.Locale;
import java.util.Properties;
import java.util.UUID;

/** Snowflake's sessions: a real account's warehouse ({@link CloudBackend}): its {@code account}, {@code warehouse},
 *  {@code region} and {@code database} declared; the system connection's {@code schema}, where its temporary tables
 *  live. */
final class SnowflakeBackend extends CloudBackend {

    static final SnowflakeBackend INSTANCE = new SnowflakeBackend();

    private SnowflakeBackend() {
    }

    @Override
    public DatabaseType type() {
        return DatabaseType.Snowflake;
    }

    @Override
    public String name() {
        return "snowflake";
    }

    @Override
    String specificationAndAuth(Properties p) {
        return "specification: Snowflake { name: " + quoted(p, "database") + "; account: "
                + quoted(p, "account") + "; warehouse: " + quoted(p, "warehouse") + "; region: "
                + quoted(p, "region") + "; };\n  auth: SnowflakePublic { publicUserName: 'snowflake.user';"
                + " privateKeyVaultReference: 'snowflake.privateKey'; passPhraseVaultReference:"
                + " 'snowflake.passPhrase'; }";
    }

    private static final String URL = "jdbc:snowflake://";
    private static final String HOST = ".snowflakecomputing.com";

    /** {@inheritDoc} What the JDBC URL and its driver properties say, under the ADBC driver's names: the host as the URL
     *  has it (an account's region or private link is in it), and the key DECRYPTED here: given the encrypted key and
     *  its passphrase, the driver (1.11.0) sends the passphrase to the server among its login's session parameters
     *  ({@code SetOptionInternal} has no case for that option, and an unknown one is a session parameter). A setting
     *  with no counterpart is refused by name. */
    @Override
    public java.util.Map<String, String> adbcOptions() {
        java.util.Map<String, String> given = settings();
        java.util.Map<String, String> out = new java.util.LinkedHashMap<>();
        String url = java.util.Objects.requireNonNull(given.get("url"), "snowflake.url");
        int query = url.indexOf('?');
        String host = (query < 0 ? url : url.substring(0, query)).replaceAll("/+$", "");
        if (!host.startsWith(URL) || !host.endsWith(HOST)) {
            throw new IllegalStateException("snowflake.url is not " + URL + "<account>" + HOST + "/?<settings>");
        }
        host = host.substring(URL.length());
        out.put("adbc.snowflake.sql.uri.host", host);
        out.put("adbc.snowflake.sql.uri.port", "443");
        out.put("adbc.snowflake.sql.uri.protocol", "https");
        out.put("adbc.snowflake.sql.account", host.substring(0, host.length() - HOST.length()));
        for (String setting : query < 0 ? new String[0] : url.substring(query + 1).split("&")) {
            int at = setting.indexOf('=');
            String name = setting.substring(0, at).toLowerCase(Locale.ROOT);
            out.put("adbc.snowflake.sql." + switch (name) {
                case "warehouse", "db", "role", "schema" -> name;
                default -> throw new IllegalStateException("snowflake.url's setting " + name + " has no ADBC option");
            }, java.net.URLDecoder.decode(setting.substring(at + 1), java.nio.charset.StandardCharsets.UTF_8));
        }
        String key = null;
        String phrase = null;
        for (java.util.Map.Entry<String, String> one : given.entrySet()) {
            if (one.getKey().startsWith("property.")) {
                switch (one.getKey().substring("property.".length())) {
                    case "user" -> out.put("username", one.getValue());
                    case "private_key_file" -> key = one.getValue();
                    case "private_key_file_pwd" -> phrase = one.getValue();
                    default -> throw new IllegalStateException("snowflake." + one.getKey() + " has no ADBC option");
                }
            }
        }
        String schema = given.get("system.property.schema");
        if (schema != null) {
            out.put("adbc.snowflake.sql.schema", schema);   // as openSystem's session: where a temporary table may be
        }
        if (key != null) {
            out.put("adbc.snowflake.sql.auth_type", "auth_jwt");
            out.put("adbc.snowflake.sql.client_option.jwt_private_key_pkcs8_value",
                    decrypted(java.nio.file.Path.of(key), phrase));
        }
        return out;
    }

    /** The PKCS#8 key of {@code file}, opened by {@code phrase} where it is encrypted, as an unencrypted PEM text. */
    private static String decrypted(java.nio.file.Path file, @com.legend.base.Nullable String phrase) {
        try {
            String pem = java.nio.file.Files.readString(file);
            if (!pem.contains("BEGIN ENCRYPTED PRIVATE KEY")) {
                return pem;
            }
            var info = new javax.crypto.EncryptedPrivateKeyInfo(java.util.Base64.getMimeDecoder().decode(
                    pem.replaceAll("-----[A-Z ]+-----", "")));
            char[] secret = java.util.Objects.requireNonNull(phrase, "snowflake.property.private_key_file_pwd")
                    .toCharArray();
            // (PBES2's parameters name the scheme a factory knows; an older scheme names itself)
            String scheme = info.getAlgName().equals("PBES2") || info.getAlgName().equals("1.2.840.113549.1.5.13")
                    ? info.getAlgParameters().toString() : info.getAlgName();
            byte[] der = info.getKeySpec(javax.crypto.SecretKeyFactory.getInstance(scheme)
                    .generateSecret(new javax.crypto.spec.PBEKeySpec(secret))).getEncoded();
            return "-----BEGIN PRIVATE KEY-----\n" + java.util.Base64.getMimeEncoder(64, new byte[] {'\n'})
                    .encodeToString(der) + "\n-----END PRIVATE KEY-----\n";
        } catch (java.io.IOException | java.security.GeneralSecurityException e) {
            throw new IllegalStateException("snowflake.property.private_key_file is not read: "
                    + e.getClass().getSimpleName(), e);
        }
    }

    /** {@inheritDoc} A NEW session ({@link #openSystem}'s) in a schema made for it in the account's database, named
     *  {@code LITE_WS_<a random UUID>}: a test's tables are its own, beside other workspaces; closing the workspace drops
     *  the schema with everything in it, then closes the session (docs/TS_DECISIONS_2026_11_07.md item 10, 2026-11-07:
     *  the #TS island on Snowflake). */
    @Override
    public Connection openWorkspace() throws SQLException {
        Connection session = openSystem();
        String schema = "LITE_WS_" + UUID.randomUUID().toString().replace('-', '_').toUpperCase(Locale.ROOT);
        try (Statement st = session.createStatement()) {
            com.legend.exec.StatementOrigin.count(com.legend.exec.StatementOrigin.SESSION);
            st.execute("CREATE SCHEMA " + schema);
            com.legend.exec.StatementOrigin.count(com.legend.exec.StatementOrigin.SESSION);
            st.execute("USE SCHEMA " + schema);
        } catch (SQLException e) {
            try (Statement st = session.createStatement()) {
                st.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
            } catch (SQLException dropped) {
                e.addSuppressed(dropped);
            } finally {
                session.close();
            }
            throw e;
        }
        return (Connection) Proxy.newProxyInstance(Connection.class.getClassLoader(),
                new Class<?>[] {Connection.class}, (proxy, method, args) -> {
                    if (method.getName().equals("close") && method.getParameterCount() == 0) {
                        if (!session.isClosed()) {
                            try (Statement st = session.createStatement()) {
                                com.legend.exec.StatementOrigin.count(com.legend.exec.StatementOrigin.SESSION);
                                st.execute("DROP SCHEMA IF EXISTS " + schema + " CASCADE");
                            } finally {
                                session.close();
                            }
                        }
                        return null;
                    }
                    try {
                        return method.invoke(session, args);
                    } catch (InvocationTargetException e) {
                        throw e.getCause();
                    }
                });
    }
}
