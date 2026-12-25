import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.File;
import java.net.*;
import java.net.http.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.sql.*;
import java.util.*;
import java.util.concurrent.TimeUnit;
import javax.security.auth.Subject;
import javax.security.auth.callback.*;
import javax.security.auth.login.*;
import org.apache.kerby.kerberos.kerb.server.SimpleKdcServer;
import org.ietf.jgss.*;

/** One request end to end: a Kerberos server in this process, the JDK's own client, Postgres as the caller. */
public class KerbyTrial {
    static final String REALM = "LITE.TEST";
    static int pgPort;
    static final List<Double> ACCEPTS = Collections.synchronizedList(new ArrayList<>());
    static final List<Double> HANDLED = Collections.synchronizedList(new ArrayList<>());
    static Path dir;

    static int freePort() throws Exception { try (ServerSocket s = new ServerSocket(0)) { return s.getLocalPort(); } }
    static double ms(long t0) { return Math.round((System.nanoTime() - t0) / 1e4) / 100.0; }
    static void say(String s) { System.out.println(s); System.out.flush(); }

    static Subject login(String who, char[] password, Map<String, String> more) throws Exception {
        Map<String, String> o = new HashMap<>(more);
        o.put("principal", who + "@" + REALM);
        o.put("refreshKrb5Config", "true");
        Configuration c = new Configuration() {
            public AppConfigurationEntry[] getAppConfigurationEntry(String n) {
                return new AppConfigurationEntry[] {new AppConfigurationEntry("com.sun.security.auth.module.Krb5LoginModule",
                        AppConfigurationEntry.LoginModuleControlFlag.REQUIRED, o)};
            }
        };
        LoginContext lc = new LoginContext("x", new Subject(), cbs -> {
            for (Callback cb : cbs) {
                if (cb instanceof PasswordCallback p) p.setPassword(password);
                if (cb instanceof NameCallback n) n.setName(who);
            }
        }, c);
        lc.login();
        return lc.getSubject();
    }

    static Oid spnego() throws GSSException { return new Oid("1.3.6.1.5.5.2"); }

    /** The caller's side: the header one request carries. */
    static String header(Subject caller, boolean hand) throws Exception {
        return Subject.callAs(caller, () -> {
            GSSManager m = GSSManager.getInstance();
            GSSContext x = m.createContext(m.createName("HTTP@localhost", GSSName.NT_HOSTBASED_SERVICE), spnego(), null,
                    GSSContext.DEFAULT_LIFETIME);
            x.requestMutualAuth(true);
            x.requestCredDeleg(hand);
            return "Negotiate " + Base64.getEncoder().encodeToString(x.initSecContext(new byte[0], 0, 0));
        });
    }

    /** The server's side: who is calling, and Postgres opened with what the caller handed on. */
    static String[] serve(Subject server, String authorization, String asUser) throws Exception {
        byte[] token = Base64.getDecoder().decode(authorization.substring("Negotiate ".length()));
        long began = System.nanoTime();
        GSSContext x = Subject.callAs(server, () -> {
            GSSManager m = GSSManager.getInstance();
            GSSContext c = m.createContext(m.createCredential(null, GSSCredential.DEFAULT_LIFETIME, spnego(),
                    server.getPrivateCredentials(javax.security.auth.kerberos.KerberosTicket.class).isEmpty()
                            ? GSSCredential.ACCEPT_ONLY : GSSCredential.INITIATE_AND_ACCEPT));
            c.acceptSecContext(token, 0, token.length);
            return c;
        });
        ACCEPTS.add(ms(began));
        String caller = x.getSrcName().toString();
        boolean handed = x.getCredDelegState();
        if (!handed) return new String[] {caller, "no ticket handed on"};
        Subject asCaller = new Subject();
        asCaller.getPrivateCredentials().add(x.getDelegCred());
        String user = asUser != null ? asUser : caller.substring(0, caller.indexOf('@'));
        try {
            return Subject.callAs(asCaller, () -> {
                long t = System.nanoTime();
                try (Connection c = DriverManager.getConnection("jdbc:postgresql://localhost:" + pgPort
                             + "/postgres?gssEncMode=disable&user=" + user);
                     Statement s = c.createStatement()) {
                    double in = ms(t);
                    ResultSet r = s.executeQuery("select session_user, string_agg(item, ',' order by item) from deals");
                    r.next();
                    return new String[] {caller, "Postgres says " + r.getString(1) + ", rows " + r.getString(2), "" + in};
                }
            });
        } catch (Exception e) {
            Throwable c = e; while (c.getCause() != null && !(c instanceof SQLException)) c = c.getCause();
            StringBuilder why = new StringBuilder();
            for (Throwable w = c; w != null; w = w.getCause()) why.append(" <- ").append(w);
            return new String[] {caller, "refused: " + why.substring(4)};
        }
    }

    static Process run(Map<String, String> env, Path log, String... cmd) throws Exception {
        List<String> l = new ArrayList<>(List.of("setpriv", "--reuid=postgres", "--regid=postgres", "--init-groups"));
        l.addAll(List.of(cmd));
        ProcessBuilder b = new ProcessBuilder(l).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.appendTo(log.toFile()));
        b.directory(dir.toFile());
        b.environment().putAll(env);
        return b.start();
    }

    public static void main(String[] a) throws Exception {
        try { trial(a); } catch (Throwable e) { e.printStackTrace(System.out); System.out.flush(); System.exit(1); }
    }

    static void trial(String[] a) throws Exception {
        dir = Path.of(a[0]);
        String bin = a[1];
        Path log = Path.of(a[2]);
        long t = System.nanoTime();
        int kdcPort = freePort();
        SimpleKdcServer kdc = new SimpleKdcServer();
        File work = Files.createTempDirectory(Path.of(a[3]), "kdc").toFile();
        kdc.setWorkDir(work);
        kdc.setKdcHost("localhost");
        kdc.setKdcRealm(REALM);
        kdc.setAllowUdp(false);
        kdc.setAllowTcp(true);
        kdc.setKdcTcpPort(kdcPort);
        kdc.getBackendConfig().setString("kdc_identity_backend", "ForwardingBackend");
        kdc.init();
        kdc.start();
        say("Kerberos server up in this process: " + ms(t) + " ms");
        t = System.nanoTime();
        kdc.createPrincipal("alice", "alice-pw");
        kdc.createPrincipal("bob", "bob-pw");
        kdc.createPrincipals("HTTP/localhost", "postgres/localhost");
        File lite = new File(work, "lite.keytab");
        kdc.exportPrincipal("HTTP/localhost", lite);
        File pg = dir.resolve("postgres.keytab").toFile();
        kdc.exportPrincipal("postgres/localhost", pg);
        say("two people and two services made: " + ms(t) + " ms");
        Path conf = dir.resolve("krb5.conf");
        Files.writeString(conf, "[libdefaults]\n default_realm = " + REALM + "\n forwardable = true\n udp_preference_limit = 1\n"
                + " dns_lookup_kdc = false\n dns_lookup_realm = false\n rdns = false\n dns_canonicalize_hostname = false\n"
                + "[realms]\n " + REALM + " = {\n  kdc = localhost:" + kdcPort + "\n }\n[domain_realm]\n localhost = " + REALM + "\n");
        System.setProperty("java.security.krb5.conf", conf.toString());

        pgPort = freePort();
        Path data = dir.resolve("data");
        new ProcessBuilder("chown", "-R", "postgres:postgres", dir.toString()).start().waitFor();
        t = System.nanoTime();
        if (run(Map.of(), log, bin + "/initdb", "-D", data.toString(), "-A", "trust", "-U", "postgres", "--no-sync").waitFor() != 0)
            throw new IllegalStateException("initdb: " + Files.readString(log));
        Files.writeString(data.resolve("postgresql.conf"), "\nlisten_addresses='127.0.0.1'\nport=" + pgPort + "\nfsync=off\n"
                + "unix_socket_directories='" + dir + "'\nkrb_server_keyfile='" + pg + "'\n", StandardOpenOption.APPEND);
        Files.writeString(data.resolve("pg_hba.conf"), "host all postgres 127.0.0.1/32 trust\n"
                + "host all all 127.0.0.1/32 gss include_realm=0 krb_realm=" + REALM + "\n");
        Process server = run(Map.of("KRB5_CONFIG", conf.toString(), "KRB5RCACHEDIR", dir.toString()), log, bin + "/postgres", "-D", data.toString());
        try {
            Connection su = null;
            for (int i = 0; i < 100 && su == null; i++) {
                try { su = DriverManager.getConnection("jdbc:postgresql://localhost:" + pgPort + "/postgres?user=postgres"); }
                catch (SQLException e) { if (!server.isAlive()) throw new IllegalStateException(Files.readString(log)); Thread.sleep(100); }
            }
            try (Statement s = su.createStatement()) {
                s.execute("create role alice login; create role bob login; create table deals(owner text, item text);"
                        + "insert into deals values ('alice','a1'),('alice','a2'),('bob','b1'); alter table deals enable row level security;"
                        + "create policy own on deals using (owner = current_user); grant select on deals to alice, bob");
            }
            su.close();
            say("Postgres up, no password on either account: " + ms(t) + " ms");

            Subject liteServer = login("HTTP/localhost", null, Map.of("useKeyTab", "true", "keyTab", lite.toString(), "storeKey", "true",
                    "isInitiator", "false", "doNotPrompt", "true"));
            HttpServer http = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            List<Double> signIns = Collections.synchronizedList(new ArrayList<>());
            http.createContext("/query", (HttpExchange e) -> {
                String h = e.getRequestHeaders().getFirst("Authorization");
                int code = 200;
                String body;
                if (h == null) { code = 401; e.getResponseHeaders().add("WWW-Authenticate", "Negotiate"); body = "who are you?"; }
                else try {
                    long began = System.nanoTime();
                    String[] r = serve(liteServer, h, e.getRequestURI().getQuery());
                    HANDLED.add(ms(began));
                    if (r.length > 2) signIns.add(Double.valueOf(r[2]));
                    body = "caller " + r[0] + "; " + r[1];
                } catch (Exception x) { code = 401; body = "not believed: " + x; }
                byte[] b = body.getBytes(StandardCharsets.UTF_8);
                e.sendResponseHeaders(code, b.length);
                e.getResponseBody().write(b);
                e.close();
            });
            http.start();
            URI u = URI.create("http://localhost:" + http.getAddress().getPort() + "/query");
            HttpClient web = HttpClient.newBuilder().proxy(HttpClient.Builder.NO_PROXY).build();
            t = System.nanoTime();
            Subject alice = login("alice", "alice-pw".toCharArray(), Map.of());
            say("alice signs in with the JDK's own client: " + ms(t) + " ms");
            Subject bob = login("bob", "bob-pw".toCharArray(), Map.of());
            say("alice     -> " + get(web, u, header(alice, true)));
            say("bob       -> " + get(web, u, header(bob, true)));
            say("nobody    -> " + get(web, u, null));
            say("made up   -> " + get(web, u, "Negotiate " + Base64.getEncoder().encodeToString("let me in".getBytes())));
            say("alice, hands nothing on -> " + get(web, u, header(alice, false)));
            say("alice, asking to be bob -> " + get(web, URI.create(u + "?bob"), header(alice, true)));
            try { login("alice", "wrong".toCharArray(), Map.of()); say("WRONG PASSWORD ACCEPTED"); }
            catch (LoginException e) { say("alice, wrong password -> " + e.getMessage()); }
            signIns.clear();
            ACCEPTS.clear();
            HANDLED.clear();
            List<Double> whole = new ArrayList<>();
            List<Double> callers = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                long q = System.nanoTime();
                String h = header(i % 2 == 0 ? alice : bob, true);
                callers.add(ms(q));
                get(web, u, h);
                whole.add(ms(q));
            }
            say("40 requests: whole request median " + mid(whole) + " ms, the caller's own step with the Kerberos server "
                    + mid(callers) + " ms, the server reading the ticket " + mid(ACCEPTS) + " ms, Postgres's sign-in " + mid(signIns)
                    + " ms, everything the server does " + mid(HANDLED) + " ms");
            Subject alone = login("HTTP/localhost", null, Map.of("useKeyTab", "true", "keyTab", lite.toString(), "storeKey", "true",
                    "isInitiator", "true", "doNotPrompt", "true"));
            for (String as : List.of("alice", "postgres_reader", "HTTP/localhost")) {
                try {
                    Subject.callAs(alone, () -> { DriverManager.getConnection("jdbc:postgresql://localhost:" + pgPort
                            + "/postgres?gssEncMode=disable&jaasLogin=false&user=" + URLEncoder.encode(as, StandardCharsets.UTF_8)).close(); return 0; });
                    say("the server alone, nobody calling, as " + as + " -> LET IN");
                } catch (Exception e) { Throwable c = e; while (c.getCause() != null) c = c.getCause();
                    say("the server alone, nobody calling, as " + as + " -> " + c.getMessage()); }
            }
            // the narrower kind: the server asks for the caller's ticket for Postgres alone, nothing handed on
            try {
                Subject both = login("HTTP/localhost", null, Map.of("useKeyTab", "true", "keyTab", lite.toString(), "storeKey", "true",
                        "isInitiator", "true", "doNotPrompt", "true"));
                String[] r = serve(both, header(alice, false), null);
                say("the narrower kind (constrained) -> caller " + r[0] + "; " + r[1]);
            } catch (Exception e) { Throwable c = e; while (c.getCause() != null) c = c.getCause(); say("the narrower kind (constrained) -> " + c); }
            http.stop(0);
        } finally {
            server.destroy();
            server.waitFor(10, TimeUnit.SECONDS);
            kdc.stop();
        }
        System.exit(0);
    }

    static double mid(List<Double> l) { if (l.isEmpty()) return -1; List<Double> s = new ArrayList<>(l); Collections.sort(s); return s.get(s.size() / 2); }

    static String get(HttpClient web, URI u, String header) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(u);
        if (header != null) b.header("Authorization", header);
        HttpResponse<String> r = web.send(b.build(), HttpResponse.BodyHandlers.ofString());
        return r.statusCode() + " " + r.body();
    }
}
