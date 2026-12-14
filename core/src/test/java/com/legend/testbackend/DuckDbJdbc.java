// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

import com.legend.base.Nullable;
import com.legend.duckdb.Duck;
import com.legend.duckdb.DuckChunk;
import com.legend.duckdb.DuckConnection;
import com.legend.exec.DuckDbSessions;
import com.legend.exec.Sessions;
import com.legend.duckdb.DuckDatabase;
import com.legend.duckdb.DuckException;
import com.legend.duckdb.DuckResult;
import com.legend.duckdb.DuckStatement;
import com.legend.duckdb.DuckType;
import com.legend.duckdb.DuckVector;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.OffsetTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;

/**
 * THE TESTS' JDBC OVER DUCKDB'S C LIBRARY (the serving path's step 8, D16, 2026-12-14). The product reads DuckDB
 * through the binding ({@code //duckdb}), never JDBC; a test still writes its tables and reads its asserts in JDBC,
 * and hands the same database to the product. Both must be one engine: a database in memory is a process's own, and
 * DuckDB's JDBC driver carries an engine of its own, so this is JDBC's shape over the binding's connection, the one
 * engine the product's session reads ({@link TestSessions} gives the product the {@link DuckConnection} beneath).
 *
 * <p>It is what the tests use of DuckDB's JDBC driver (1.5), as that driver answered it (measured 2026-12-14): a
 * TIMESTAMP's object a {@link Timestamp}, a DATE's a {@link LocalDate}, a zoned timestamp's an {@link OffsetDateTime}
 * at UTC, a JSON cell's its text in a {@link Json} (the driver's {@code JsonNode}, which the harnesses told from text by
 * its class), a list's a {@link java.sql.Array}, a struct's a {@link java.sql.Struct}, a map's a
 * {@link LinkedHashMap}, an interval's DuckDB's own text; a cell's string its object's text. Everything else JDBC has
 * is refused by name ({@link DuckDbJdbcBases}). A statement's answer is read whole ({@link DuckStatement#execute}), so
 * a test's statement never holds the connection the product streams on.
 */
public final class DuckDbJdbc {

    private DuckDbJdbc() {
    }

    /** The adapter beneath each connection a test wrapped over one (a workspace's, a recording's), found here: a
     *  recording refuses {@code unwrap} by name, so that no statement goes past it unrecorded. */
    private static final Map<Connection, Conn> BENEATH = Collections.synchronizedMap(new WeakHashMap<>());

    /** DuckDB's library loaded, once a process, as the product loads it ({@link DuckDbSessions#library}: the file the
     *  test launcher names from the test's runfiles; junit_test gives every test its path, which JUnitMain resolves). */
    static void library() throws SQLException {
        try {
            DuckDbSessions.library();
        } catch (RuntimeException e) {
            throw new SQLException(e.getMessage(), e);
        }
    }

    /** A new database in memory, on a connection of its own: closing it ends the database (what a test's
     *  {@code jdbc:duckdb:} was). */
    public static Connection inMemory() throws SQLException {
        return memory(Map.of());
    }

    /** {@code duck}, a session's (exec's tests: {@code DuckDbSessions.duckOf}), as JDBC: closing this closes nothing, the
     *  connection being the session's. */
    public static Connection over(DuckConnection duck) {
        Conn c = new Conn(null, duck);
        c.borrowed = true;
        return c;
    }

    /** A new database in memory made with {@code settings}, on a connection of its own: closing it ends the database. */
    public static Conn memory(Map<String, String> settings) throws SQLException {
        library();
        try {
            return connect(DuckDatabase.memory(settings), true);
        } catch (DuckException e) {
            throw sql(e);
        }
    }

    /** The database in {@code file} (shared with every other opening of it in the process, the product's kept files
     *  among them), on a connection of its own: closing it lets go of this opening. */
    public static Conn file(java.nio.file.Path file) throws SQLException {
        library();
        try {
            return connect(DuckDatabase.file(file.toString(), Map.of()), true);
        } catch (DuckException e) {
            throw sql(e);
        }
    }

    /** A new connection to {@code db}; {@code owning}, closing it lets go of {@code db}'s opening too. */
    static Conn connect(DuckDatabase db, boolean owning) throws SQLException {
        DuckConnection c;
        try {
            c = db.connect();
        } catch (DuckException e) {
            if (owning) {
                db.close();
            }
            throw sql(e);
        }
        if (owning) {
            c.whenClosed(db::close);
        }
        return new Conn(db, c);
    }

    /** The product's session over {@code c} where it is a DuckDB connection of the tests' (the binding's connection
     *  beneath, read through DuckDB's C library as the product reads DuckDB): owning it where {@code owning}, its
     *  database reading a load's file from {@code folder} where one is named; null for a connection of any other
     *  database. DuckDB's own JDBC driver ("DuckDBJ") is refused: the product reads DuckDB through its C library, so a
     *  test hands it DuckDB as this class opens it, and fixture and product read one engine (a database a driver of
     *  another kind serves as DuckDB -- the warehouse's lane, pgjdbc -- is JDBC, and allowed). */
    static Sessions.@Nullable Session session(Connection c, Sessions.@Nullable FileFolder folder, boolean owning) {
        DuckConnection duck = duckOf(c);
        if (duck == null) {
            String product;
            try {
                product = c.getMetaData().getDatabaseProductName();
            } catch (SQLException e) {
                throw new IllegalStateException("the test's connection did not answer its database's name: "
                        + e.getMessage(), e);
            }
            if ("DuckDB".equals(product)) {
                throw new IllegalStateException("a DuckDB connection the product cannot read through DuckDB's C library"
                        + " handed to it (DuckDB's JDBC driver's, or a wrapper of this adapter's not registered by"
                        + " DuckDbJdbc.wraps): open it with DuckDbJdbc (inMemory, file)");
            }
            return null;
        }
        if (!owning) {
            return folder == null ? DuckDbSessions.borrowed(duck) : DuckDbSessions.borrowed(duck, folder);
        }
        if (!(c instanceof Conn)) {
            // the session closes the DuckDB connection beneath; what the test's own connection does as it closes (a
            // workspace's DETACH) is done then too
            duck.whenClosed(() -> {
                try {
                    c.close();
                } catch (SQLException e) {
                    throw new IllegalStateException("the test's connection did not close: " + e.getMessage(), e);
                }
            });
        }
        return folder == null ? DuckDbSessions.owned(duck) : DuckDbSessions.owned(duck, folder);
    }

    /** {@code c} recording each statement sent on it into {@code into}, where it is a DuckDB connection of the tests':
     *  read from its connection's own log ({@link DuckConnection#whenSent}), which sees the product's statements and
     *  the test's alike, both on the one connection; {@code proxy} makes the JDBC view, recording none itself, so that
     *  none is recorded twice. Null for a connection of any other database. */
    static @Nullable Connection recording(Connection c, java.util.List<String> into,
            java.util.function.Function<Connection, Connection> proxy) {
        DuckConnection duck = duckOf(c);
        if (duck == null) {
            return null;
        }
        duck.whenSent(into::add);
        Connection recording = proxy.apply(c);
        wraps(recording, c);
        return recording;
    }

    /** Whether a result streamed on {@code c}'s connection is open now, where it is a DuckDB connection of the tests'
     *  (a streamed result holds its connection until it is read to its end); null for any other database's. */
    static java.util.function.@Nullable BooleanSupplier streaming(Connection c) {
        DuckConnection duck = duckOf(c);
        return duck == null ? null : duck::streaming;
    }

    /** The binding's connection beneath {@code c}, or null where {@code c} is no DuckDB connection of the tests'. */
    public static @Nullable DuckConnection duckOf(Connection c) {
        Conn a = adapterOf(c);
        return a == null ? null : a.duck;
    }

    static @Nullable Conn adapterOf(Connection c) {
        return c instanceof Conn a ? a : BENEATH.get(c);
    }

    /** {@code outer} wraps {@code inner}: the adapter beneath {@code inner}, if any, is beneath {@code outer} too. */
    static void wraps(Connection outer, Connection inner) {
        Conn a = adapterOf(inner);
        if (a != null) {
            BENEATH.put(outer, a);
        }
    }

    static SQLException sql(DuckException e) {
        return new SQLException(e.getMessage(), e);
    }

    /** The connection: one {@link DuckConnection}, and the database it was opened on (for another connection to it). */
    public static final class Conn extends DuckDbJdbcBases.ConnectionBase {
        /** Its database, for another connection to it; null for a session's connection seen as JDBC ({@link #over}). */
        private final @Nullable DuckDatabase db;
        final DuckConnection duck;
        /** Whether its connection is another's ({@link #over}): closing it closes nothing. */
        private boolean borrowed;
        /** The catalog its opener pointed it at ({@code USE}), answered without a statement: the connection may hold an
         *  open streamed result, which a statement may not be sent beside. */
        private volatile @Nullable String catalog;

        Conn(@Nullable DuckDatabase db, DuckConnection duck) {
            this.db = db;
            this.duck = duck;
        }

        /** Another connection to its database, its own to close. */
        Conn another() throws SQLException {
            DuckDatabase d = db;
            if (d == null) {
                throw new SQLException("a session's DuckDB connection seen as JDBC opens no other");
            }
            return connect(d, false);
        }

        void catalog(String name) {
            catalog = name;
        }

        @Override
        public Statement createStatement() throws SQLException {
            open();
            notTheProducts();
            return new Stmt(this, null);
        }

        @Override
        public Statement createStatement(int type, int concurrency) throws SQLException {
            forwardOnly(type, concurrency);
            return createStatement();
        }

        @Override
        public PreparedStatement prepareStatement(String sql) throws SQLException {
            open();
            notTheProducts();
            return new Stmt(this, sql);
        }

        /** Refused where the product's JDBC statements send on it: the product reads DuckDB through its C library,
         *  so a test that handed it this JDBC (a session made over it by {@code Sessions.borrowed} or {@code owned},
         *  not {@link TestSessions}) would measure a path the product never takes. */
        private static void notTheProducts() {
            boolean products = StackWalker.getInstance().walk(frames -> frames.limit(6)
                    .anyMatch(f -> f.getClassName().equals("com.legend.exec.JdbcStatements")));
            if (products) {
                throw new IllegalStateException("the product's JDBC statements reached the tests' DuckDB: hand the"
                        + " product its session through TestSessions (over, owning), read through DuckDB's C library");
            }
        }

        @Override
        public PreparedStatement prepareStatement(String sql, int type, int concurrency) throws SQLException {
            forwardOnly(type, concurrency);
            return prepareStatement(sql);
        }

        private static void forwardOnly(int type, int concurrency) throws SQLException {
            if (type != ResultSet.TYPE_FORWARD_ONLY || concurrency != ResultSet.CONCUR_READ_ONLY) {
                throw DuckDbJdbcBases.refused("a result set that scrolls or updates");
            }
        }

        private void open() throws SQLException {
            if (duck.closed()) {
                throw new SQLException("the connection is closed");
            }
        }

        @Override
        public void close() {
            if (!borrowed) {
                duck.close();
            }
        }

        @Override
        public boolean isClosed() {
            return duck.closed();
        }

        @Override
        public boolean isValid(int timeout) {
            return !duck.closed();
        }

        @Override
        public boolean getAutoCommit() {
            return duck.autoCommit();
        }

        @Override
        public void setAutoCommit(boolean on) throws SQLException {
            try {
                duck.setAutoCommit(on);
            } catch (DuckException e) {
                throw sql(e);
            }
        }

        @Override
        public void commit() throws SQLException {
            try {
                duck.commit();
            } catch (DuckException e) {
                throw sql(e);
            }
        }

        @Override
        public void rollback() throws SQLException {
            try {
                duck.rollback();
            } catch (DuckException e) {
                throw sql(e);
            }
        }

        @Override
        public String getCatalog() throws SQLException {
            String c = catalog;
            return c != null ? c : scalar("SELECT current_database()");
        }

        @Override
        public String getSchema() throws SQLException {
            return scalar("SELECT current_schema()");
        }

        private String scalar(String sql) throws SQLException {
            try (Statement st = createStatement(); ResultSet rs = st.executeQuery(sql)) {
                rs.next();
                return rs.getString(1);
            }
        }

        @Override
        public java.sql.DatabaseMetaData getMetaData() {
            return new Meta(this);
        }

        @Override
        public java.sql.@Nullable SQLWarning getWarnings() {
            return null;
        }

        @Override
        public void clearWarnings() {
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return iface == DuckConnection.class || iface.isInstance(this);
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            if (iface == DuckConnection.class) {
                return iface.cast(duck);
            }
            if (iface.isInstance(this)) {
                return iface.cast(this);
            }
            throw new SQLException("not a wrapper for " + iface.getName());
        }

        @Override
        public String toString() {
            return "DuckDbJdbc(" + duck.database() + ")";
        }
    }

    /** A statement, plain ({@code sql} null: each execute names its text) or prepared, run whole each time. */
    static final class Stmt extends DuckDbJdbcBases.PreparedStatementBase {
        private static final Object NULL = new Object();

        private final Conn conn;
        private final @Nullable String sql;
        /** {@code sql} prepared, at its first execute; closed with the statement. */
        private @Nullable DuckStatement prepared;
        private final Map<Integer, Object> parameters = new java.util.HashMap<>();
        private final List<Map<Integer, Object>> batch = new ArrayList<>();
        private final List<String> texts = new ArrayList<>();
        private @Nullable Rs current;
        private long updated = -1;
        private boolean closed;

        Stmt(Conn conn, @Nullable String sql) {
            this.conn = conn;
            this.sql = sql;
        }

        private String text() throws SQLException {
            if (sql == null) {
                throw new SQLException("a plain statement names its text at each execute");
            }
            return sql;
        }

        /** {@code text} run with {@code values} bound, whole: whether it answered rows. */
        private boolean run(@Nullable String text, Map<Integer, Object> values) throws SQLException {
            if (closed) {
                throw new SQLException("the statement is closed");
            }
            closeCurrent();
            updated = -1;
            DuckStatement st = null;
            boolean own = text != null;
            try {
                if (own) {
                    st = conn.duck.prepare(text);
                } else {
                    DuckStatement p = prepared;
                    if (p == null) {
                        p = conn.duck.prepare(text());
                        prepared = p;
                    }
                    st = p;
                }
                for (Map.Entry<Integer, Object> e : values.entrySet()) {
                    bind(st, e.getKey(), e.getValue());
                }
                DuckResult result = st.execute();
                if (result.answersRows()) {
                    current = new Rs(this, result, own ? st : null);
                    return true;
                }
                try (result) {
                    updated = result.rowsChanged();
                }
                if (own) {
                    st.close();
                }
                return false;
            } catch (DuckException e) {
                if (own && st != null) {
                    st.close();
                }
                throw sql(e);
            } catch (RuntimeException e) {
                if (own && st != null) {
                    st.close();
                }
                throw e;
            }
        }

        private static void bind(DuckStatement st, int i, Object v) throws SQLException, DuckException {
            switch (v) {
                case Long l -> st.bindLong(i, l);
                case Integer n -> st.bindLong(i, n);
                case Short n -> st.bindLong(i, n);
                case Byte n -> st.bindLong(i, n);
                case Double d -> st.bindDouble(i, d);
                case Float f -> st.bindFloat(i, f);
                case BigDecimal d -> st.bindDecimal(i, d);
                case Boolean b -> st.bindBoolean(i, b);
                case String s -> st.bindText(i, s);
                case Json j -> st.bindText(i, j.text());
                case byte[] b -> st.bindBlob(i, b);
                case java.sql.Date d -> st.bindDate(i, (int) d.toLocalDate().toEpochDay());
                case LocalDate d -> st.bindDate(i, (int) d.toEpochDay());
                case Timestamp t -> st.bindTimestamp(i, micros(t.toLocalDateTime()));
                case LocalDateTime t -> st.bindTimestamp(i, micros(t));
                case java.sql.Time t -> st.bindTime(i, t.toLocalTime().toNanoOfDay() / 1_000L);
                case java.time.LocalTime t -> st.bindTime(i, t.toNanoOfDay() / 1_000L);
                default -> {
                    if (v == NULL) {
                        st.bindNull(i);
                    } else {
                        throw DuckDbJdbcBases.refused("binding a " + v.getClass().getName());
                    }
                }
            }
        }

        private static long micros(LocalDateTime t) {
            return Math.addExact(Math.multiplyExact(t.toEpochSecond(ZoneOffset.UTC), 1_000_000L), t.getNano() / 1_000L);
        }

        private void closeCurrent() {
            Rs r = current;
            current = null;
            if (r != null) {
                r.close();
            }
        }

        @Override
        public boolean execute(String text) throws SQLException {
            return run(text, Map.of());
        }

        @Override
        public ResultSet executeQuery(String text) throws SQLException {
            return answer(run(text, Map.of()));
        }

        @Override
        public int executeUpdate(String text) throws SQLException {
            run(text, Map.of());
            return (int) Math.max(updated, 0);
        }

        @Override
        public long executeLargeUpdate(String text) throws SQLException {
            run(text, Map.of());
            return Math.max(updated, 0);
        }

        @Override
        public boolean execute() throws SQLException {
            return run(null, parameters);
        }

        @Override
        public ResultSet executeQuery() throws SQLException {
            return answer(run(null, parameters));
        }

        @Override
        public int executeUpdate() throws SQLException {
            run(null, parameters);
            return (int) Math.max(updated, 0);
        }

        @Override
        public long executeLargeUpdate() throws SQLException {
            run(null, parameters);
            return Math.max(updated, 0);
        }

        private ResultSet answer(boolean rows) throws SQLException {
            Rs r = current;
            if (!rows || r == null) {
                throw new SQLException("the statement answered no rows");
            }
            return r;
        }

        @Override
        public void addBatch() {
            batch.add(new java.util.HashMap<>(parameters));
        }

        @Override
        public void addBatch(String text) {
            texts.add(text);
        }

        @Override
        public void clearBatch() {
            batch.clear();
            texts.clear();
        }

        @Override
        public int[] executeBatch() throws SQLException {
            List<Integer> counts = new ArrayList<>();
            try {
                for (String t : texts) {
                    run(t, Map.of());
                    counts.add((int) Math.max(updated, 0));
                }
                for (Map<Integer, Object> values : batch) {
                    run(null, values);
                    counts.add((int) Math.max(updated, 0));
                }
            } finally {
                clearBatch();
            }
            return counts.stream().mapToInt(Integer::intValue).toArray();
        }

        @Override
        public @Nullable ResultSet getResultSet() {
            return current;
        }

        @Override
        public int getUpdateCount() {
            return current != null ? -1 : (int) updated;
        }

        @Override
        public long getLargeUpdateCount() {
            return current != null ? -1 : updated;
        }

        @Override
        public boolean getMoreResults() {
            closeCurrent();
            updated = -1;
            return false;
        }

        private void set(int i, @Nullable Object v) {
            parameters.put(i, v == null ? NULL : v);
        }

        @Override
        public void setNull(int i, int type) {
            set(i, null);
        }

        @Override
        public void setNull(int i, int type, String name) {
            set(i, null);
        }

        @Override
        public void setObject(int i, @Nullable Object v) {
            set(i, v);
        }

        @Override
        public void setObject(int i, @Nullable Object v, int type) {
            set(i, v);
        }

        @Override
        public void setString(int i, @Nullable String v) {
            set(i, v);
        }

        @Override
        public void setInt(int i, int v) {
            set(i, v);
        }

        @Override
        public void setLong(int i, long v) {
            set(i, v);
        }

        @Override
        public void setShort(int i, short v) {
            set(i, v);
        }

        @Override
        public void setByte(int i, byte v) {
            set(i, v);
        }

        @Override
        public void setDouble(int i, double v) {
            set(i, v);
        }

        @Override
        public void setFloat(int i, float v) {
            set(i, v);
        }

        @Override
        public void setBoolean(int i, boolean v) {
            set(i, v);
        }

        @Override
        public void setBigDecimal(int i, @Nullable BigDecimal v) {
            set(i, v);
        }

        @Override
        public void setDate(int i, java.sql.@Nullable Date v) {
            set(i, v);
        }

        @Override
        public void setTimestamp(int i, @Nullable Timestamp v) {
            set(i, v);
        }

        @Override
        public void setBytes(int i, byte @Nullable [] v) {
            set(i, v);
        }

        @Override
        public void clearParameters() {
            parameters.clear();
        }

        @Override
        public java.sql.ResultSetMetaData getMetaData() throws SQLException {
            DuckStatement p = prepared;
            if (p == null) {
                try {
                    p = conn.duck.prepare(text());
                } catch (DuckException e) {
                    throw sql(e);
                }
                prepared = p;
            }
            return new Rsmd(p.columns());
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            closeCurrent();
            DuckStatement p = prepared;
            prepared = null;
            if (p != null) {
                p.close();
            }
        }

        @Override
        public boolean isClosed() {
            return closed;
        }

        @Override
        public Connection getConnection() {
            return conn;
        }

        @Override
        public void cancel() {
            conn.duck.interrupt();
        }

        @Override
        public void setFetchSize(int rows) {
        }

        @Override
        public int getFetchSize() {
            return 0;
        }

        @Override
        public java.sql.@Nullable SQLWarning getWarnings() {
            return null;
        }

        @Override
        public void clearWarnings() {
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return iface.isInstance(this);
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            if (iface.isInstance(this)) {
                return iface.cast(this);
            }
            throw new SQLException("not a wrapper for " + iface.getName());
        }
    }

    /** A statement's answer, read whole: a chunk at a time, each cell read as DuckDB's JDBC driver read it. */
    static final class Rs extends DuckDbJdbcBases.ResultSetBase {
        private final Stmt statement;
        private final DuckResult result;
        private final @Nullable DuckStatement owned;
        private final List<DuckResult.Column> columns;
        private @Nullable DuckChunk chunk;
        private @Nullable Node @Nullable [] nodes;
        private int size;
        private int row = -1;
        private boolean done;
        private boolean wasNull;
        private boolean closed;

        Rs(Stmt statement, DuckResult result, @Nullable DuckStatement owned) {
            this.statement = statement;
            this.result = result;
            this.owned = owned;
            this.columns = result.columns();
        }

        @Override
        public boolean next() throws SQLException {
            if (closed || done) {
                return false;
            }
            row++;
            while (chunk == null || row >= size) {
                DuckChunk c = chunk;
                if (c != null) {
                    c.close();
                }
                try {
                    chunk = result.next();
                } catch (DuckException e) {
                    throw sql(e);
                }
                if (chunk == null) {
                    done = true;
                    return false;
                }
                size = chunk.size();
                row = 0;
                nodes = new Node[columns.size()];
            }
            return true;
        }

        private @Nullable Object cell(int column) throws SQLException {
            DuckChunk c = chunk;
            @Nullable Node[] ns = nodes;
            if (closed || c == null || ns == null || done) {
                throw new SQLException("no current row");
            }
            if (column < 1 || column > columns.size()) {
                throw new SQLException("no column " + column + " of " + columns.size());
            }
            Node n = ns[column - 1];
            if (n == null) {
                n = new Node(c.vector(column - 1), columns.get(column - 1).type());
                ns[column - 1] = n;
            }
            Object o = object(n, row);
            wasNull = o == null;
            return o;
        }

        @Override
        public int findColumn(String label) throws SQLException {
            for (int i = 0; i < columns.size(); i++) {
                if (columns.get(i).name().equalsIgnoreCase(label)) {
                    return i + 1;
                }
            }
            throw new SQLException("no column named " + label);
        }

        @Override
        public boolean wasNull() {
            return wasNull;
        }

        @Override
        public @Nullable Object getObject(int column) throws SQLException {
            return cell(column);
        }

        @Override
        public @Nullable Object getObject(String label) throws SQLException {
            return getObject(findColumn(label));
        }

        @Override
        public <T> @Nullable T getObject(int column, Class<T> type) throws SQLException {
            Object o = cell(column);
            if (o == null) {
                return null;
            }
            if (type.isInstance(o)) {
                return type.cast(o);
            }
            Object as = switch (o) {
                case Timestamp t when type == LocalDateTime.class -> t.toLocalDateTime();
                case Number n when type == Long.class -> n.longValue();
                case Number n when type == Integer.class -> n.intValue();
                case Number n when type == Double.class -> n.doubleValue();
                case Number n when type == BigDecimal.class -> decimal(n);
                default -> null;
            };
            if (as == null && type == String.class) {
                as = text(o);
            }
            if (as == null) {
                throw new SQLException("a " + o.getClass().getName() + " is not read as a " + type.getName());
            }
            return type.cast(as);
        }

        @Override
        public <T> @Nullable T getObject(String label, Class<T> type) throws SQLException {
            return getObject(findColumn(label), type);
        }

        @Override
        public @Nullable String getString(int column) throws SQLException {
            Object o = cell(column);
            return o == null ? null : text(o);
        }

        @Override
        public @Nullable String getString(String label) throws SQLException {
            return getString(findColumn(label));
        }

        private static String text(Object o) throws SQLException {
            return switch (o) {
                case byte[] b -> new String(b, StandardCharsets.UTF_8);
                case Arr a -> throw DuckDbJdbcBases.refused("getString of DuckDB's " + a.getBaseTypeName() + "[]");
                case Rec r -> throw DuckDbJdbcBases.refused("getString of DuckDB's " + r.getSQLTypeName());
                default -> o.toString();
            };
        }

        private @Nullable Number number(int column) throws SQLException {
            Object o = cell(column);
            return switch (o) {
                case null -> null;
                case Number n -> n;
                case Boolean b -> b ? 1 : 0;
                case String s -> new BigDecimal(s.strip());
                default -> throw new SQLException("a " + o.getClass().getName() + " is not a number");
            };
        }

        @Override
        public long getLong(int column) throws SQLException {
            Number n = number(column);
            return n == null ? 0 : n instanceof BigDecimal d ? d.longValue() : n.longValue();
        }

        @Override
        public long getLong(String label) throws SQLException {
            return getLong(findColumn(label));
        }

        @Override
        public int getInt(int column) throws SQLException {
            Number n = number(column);
            return n == null ? 0 : n.intValue();
        }

        @Override
        public int getInt(String label) throws SQLException {
            return getInt(findColumn(label));
        }

        @Override
        public short getShort(int column) throws SQLException {
            Number n = number(column);
            return n == null ? 0 : n.shortValue();
        }

        @Override
        public double getDouble(int column) throws SQLException {
            Number n = number(column);
            return n == null ? 0 : n.doubleValue();
        }

        @Override
        public double getDouble(String label) throws SQLException {
            return getDouble(findColumn(label));
        }

        @Override
        public float getFloat(int column) throws SQLException {
            Number n = number(column);
            return n == null ? 0 : n.floatValue();
        }

        @Override
        public @Nullable BigDecimal getBigDecimal(int column) throws SQLException {
            Number n = number(column);
            return n == null ? null : decimal(n);
        }

        @Override
        public @Nullable BigDecimal getBigDecimal(String label) throws SQLException {
            return getBigDecimal(findColumn(label));
        }

        private static BigDecimal decimal(Number n) {
            return switch (n) {
                case BigDecimal d -> d;
                case BigInteger i -> new BigDecimal(i);
                case Double d -> BigDecimal.valueOf(d);
                case Float f -> new BigDecimal(f.toString());
                default -> BigDecimal.valueOf(n.longValue());
            };
        }

        @Override
        public boolean getBoolean(int column) throws SQLException {
            Object o = cell(column);
            return switch (o) {
                case null -> false;
                case Boolean b -> b;
                case Number n -> n.longValue() != 0;
                default -> throw new SQLException("a " + o.getClass().getName() + " is not a boolean");
            };
        }

        @Override
        public boolean getBoolean(String label) throws SQLException {
            return getBoolean(findColumn(label));
        }

        @Override
        public @Nullable Timestamp getTimestamp(int column) throws SQLException {
            Object o = cell(column);
            return switch (o) {
                case null -> null;
                case Timestamp t -> t;
                case LocalDate d -> Timestamp.valueOf(d.atStartOfDay());
                case OffsetDateTime t -> Timestamp.from(t.toInstant());
                default -> throw new SQLException("a " + o.getClass().getName() + " is not a timestamp");
            };
        }

        @Override
        public @Nullable Timestamp getTimestamp(String label) throws SQLException {
            return getTimestamp(findColumn(label));
        }

        @Override
        public java.sql.@Nullable Date getDate(int column) throws SQLException {
            Object o = cell(column);
            return switch (o) {
                case null -> null;
                case LocalDate d -> java.sql.Date.valueOf(d);
                case Timestamp t -> java.sql.Date.valueOf(t.toLocalDateTime().toLocalDate());
                default -> throw new SQLException("a " + o.getClass().getName() + " is not a date");
            };
        }

        @Override
        public java.sql.@Nullable Date getDate(String label) throws SQLException {
            return getDate(findColumn(label));
        }

        @Override
        public byte @Nullable [] getBytes(int column) throws SQLException {
            Object o = cell(column);
            return switch (o) {
                case null -> null;
                case byte[] b -> b;
                default -> throw new SQLException("a " + o.getClass().getName() + " is not bytes");
            };
        }

        @Override
        public java.sql.@Nullable Array getArray(int column) throws SQLException {
            Object o = cell(column);
            return switch (o) {
                case null -> null;
                case Arr a -> a;
                default -> throw new SQLException("a " + o.getClass().getName() + " is not an array");
            };
        }

        @Override
        public java.sql.ResultSetMetaData getMetaData() {
            return new Rsmd(columns);
        }

        @Override
        public Statement getStatement() {
            return statement;
        }

        @Override
        public int getType() {
            return ResultSet.TYPE_FORWARD_ONLY;
        }

        @Override
        public int getConcurrency() {
            return ResultSet.CONCUR_READ_ONLY;
        }

        @Override
        public void setFetchSize(int rows) {
        }

        @Override
        public int getFetchSize() {
            return 0;
        }

        @Override
        public java.sql.@Nullable SQLWarning getWarnings() {
            return null;
        }

        @Override
        public void clearWarnings() {
        }

        @Override
        public boolean isClosed() {
            return closed;
        }

        @Override
        public void close() {
            if (closed) {
                return;
            }
            closed = true;
            DuckChunk c = chunk;
            chunk = null;
            nodes = null;
            try {
                if (c != null) {
                    c.close();
                }
                result.close();
            } finally {
                if (owned != null) {
                    owned.close();
                }
            }
        }
    }

    /** A statement's columns as JDBC describes them (DuckDB's driver's names, types and sizes). */
    static final class Rsmd extends DuckDbJdbcBases.ResultSetMetaDataBase {
        private final List<DuckResult.Column> columns;

        Rsmd(List<DuckResult.Column> columns) {
            this.columns = columns;
        }

        private DuckResult.Column at(int column) throws SQLException {
            if (column < 1 || column > columns.size()) {
                throw new SQLException("no column " + column + " of " + columns.size());
            }
            return columns.get(column - 1);
        }

        @Override
        public int getColumnCount() {
            return columns.size();
        }

        @Override
        public String getColumnName(int column) throws SQLException {
            return at(column).name();
        }

        @Override
        public String getColumnLabel(int column) throws SQLException {
            return at(column).name();
        }

        @Override
        public int getColumnType(int column) throws SQLException {
            return jdbcType(at(column).type());
        }

        @Override
        public String getColumnTypeName(int column) throws SQLException {
            return at(column).type().sqlName();
        }

        @Override
        public int getPrecision(int column) throws SQLException {
            DuckType t = at(column).type();
            return t.id() == Duck.DECIMAL_T ? t.width() : 0;
        }

        @Override
        public int getScale(int column) throws SQLException {
            DuckType t = at(column).type();
            return t.id() == Duck.DECIMAL_T ? t.scale() : 0;
        }

        @Override
        public int isNullable(int column) throws SQLException {
            at(column);
            return java.sql.ResultSetMetaData.columnNullable;
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return iface.isInstance(this);
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            if (iface.isInstance(this)) {
                return iface.cast(this);
            }
            throw new SQLException("not a wrapper for " + iface.getName());
        }
    }

    /** The database's description: DuckDB, and its columns as {@code information_schema} lists them. */
    static final class Meta extends DuckDbJdbcBases.DatabaseMetaDataBase {
        private final Conn conn;

        Meta(Conn conn) {
            this.conn = conn;
        }

        @Override
        public String getDatabaseProductName() {
            return "DuckDB";
        }

        @Override
        public String getDatabaseProductVersion() {
            return Duck.api().version();
        }

        @Override
        public Connection getConnection() {
            return conn;
        }

        /** JDBC's columns of {@code getColumns} that a test reads, from {@code information_schema.columns}: each
         *  pattern SQL's {@code LIKE}, null for any. */
        @Override
        public ResultSet getColumns(@Nullable String catalog, @Nullable String schema, @Nullable String table,
                @Nullable String column) throws SQLException {
            PreparedStatement st = conn.prepareStatement("SELECT table_catalog AS TABLE_CAT, table_schema AS"
                    + " TABLE_SCHEM, table_name AS TABLE_NAME, column_name AS COLUMN_NAME, data_type AS TYPE_NAME,"
                    + " ordinal_position AS ORDINAL_POSITION, is_nullable AS IS_NULLABLE"
                    + " FROM information_schema.columns WHERE (? IS NULL OR table_catalog = ?)"
                    + " AND table_schema LIKE ? AND table_name LIKE ? AND column_name LIKE ?"
                    + " ORDER BY table_catalog, table_schema, table_name, ordinal_position");
            st.setString(1, catalog);
            st.setString(2, catalog);
            st.setString(3, schema == null ? "%" : schema);
            st.setString(4, table == null ? "%" : table);
            st.setString(5, column == null ? "%" : column);
            return st.executeQuery();
        }

        @Override
        public boolean isWrapperFor(Class<?> iface) {
            return iface.isInstance(this);
        }

        @Override
        public <T> T unwrap(Class<T> iface) throws SQLException {
            if (iface.isInstance(this)) {
                return iface.cast(this);
            }
            throw new SQLException("not a wrapper for " + iface.getName());
        }
    }

    /** A list's or an array's cell: its elements, each read as a cell is. */
    /** A JSON cell: its text, told apart from a VARCHAR's as DuckDB's JDBC driver told it ({@code org.duckdb.JsonNode},
     *  whose string is the text; the serving path's step 8, 2026-12-14: the native Cypher store's harness infers a
     *  stored list from it, and read every JSON cell as a string until then). */
    public record Json(String text) {
        @Override
        public String toString() {
            return text;
        }
    }

    static final class Arr extends DuckDbJdbcBases.ArrayBase {
        private final DuckType element;
        private final List<@Nullable Object> items;

        Arr(DuckType element, List<@Nullable Object> items) {
            this.element = element;
            this.items = items;
        }

        @Override
        public Object getArray() {
            return items.toArray();
        }

        @Override
        public String getBaseTypeName() {
            return element.sqlName();
        }

        @Override
        public int getBaseType() {
            return jdbcType(element);
        }

        @Override
        public void free() {
        }

        @Override
        public String toString() {
            return items.toString();
        }
    }

    /** A struct's cell: its fields' values, each read as a cell is. */
    static final class Rec extends DuckDbJdbcBases.StructBase {
        private final DuckType type;
        private final List<@Nullable Object> attributes;

        Rec(DuckType type, List<@Nullable Object> attributes) {
            this.type = type;
            this.attributes = attributes;
        }

        @Override
        public String getSQLTypeName() {
            return type.sqlName();
        }

        @Override
        public Object[] getAttributes() {
            return attributes.toArray();
        }

        /** Its fields by name, in order (DuckDB's driver's {@code DuckDBStruct.getMap}). */
        Map<String, @Nullable Object> getMap() {
            Map<String, @Nullable Object> out = new LinkedHashMap<>();
            for (int i = 0; i < attributes.size(); i++) {
                out.put(type.fields().get(i).name(), attributes.get(i));
            }
            return out;
        }

        @Override
        public String toString() {
            return getMap().toString();
        }
    }

    /** A vector and its type, with its children's vectors read as they are first needed. */
    private static final class Node {
        final DuckVector vector;
        final DuckType type;
        private @Nullable Node child;
        private final @Nullable Node[] fields;

        Node(DuckVector vector, DuckType type) {
            this.vector = vector;
            this.type = type;
            this.fields = new Node[type.fields().size()];
        }

        Node child() {
            Node c = child;
            if (c == null) {
                c = switch (type.id()) {
                    case Duck.LIST -> new Node(vector.listChild(), java.util.Objects.requireNonNull(type.element()));
                    case Duck.ARRAY -> new Node(vector.arrayChild(), java.util.Objects.requireNonNull(type.element()));
                    case Duck.MAP -> new Node(vector.listChild(), new DuckType(Duck.STRUCT, null, 0, 0, 0, List.of(),
                            null, 0, type.fields()));
                    default -> throw new IllegalStateException("DuckDB's " + type.sqlName() + " has no elements");
                };
                child = c;
            }
            return c;
        }

        Node field(int i) {
            Node n = fields[i];
            if (n == null) {
                n = new Node(vector.structChild(i), type.fields().get(i).type());
                fields[i] = n;
            }
            return n;
        }
    }

    /** Row {@code row} of {@code n} as DuckDB's JDBC driver's {@code getObject} answered it (1.5), null for SQL's
     *  null. */
    private static @Nullable Object object(Node n, int row) throws SQLException {
        DuckVector v = n.vector;
        if (!v.valid(row)) {
            return null;
        }
        DuckType t = n.type;
        return switch (t.id()) {
            case Duck.BOOLEAN -> v.getBoolean(row);
            case Duck.TINYINT -> v.getByte(row);
            case Duck.SMALLINT -> v.getShort(row);
            case Duck.INTEGER -> v.getInt(row);
            case Duck.BIGINT -> v.getLong(row);
            case Duck.UTINYINT -> (short) Byte.toUnsignedInt(v.getByte(row));
            case Duck.USMALLINT -> Short.toUnsignedInt(v.getShort(row));
            case Duck.UINTEGER -> Integer.toUnsignedLong(v.getInt(row));
            case Duck.UBIGINT -> unsigned(v.getLong(row));
            case Duck.HUGEINT_T -> BigInteger.valueOf(v.getUpper(row)).shiftLeft(64).add(unsigned(v.getLower(row)));
            case Duck.UHUGEINT -> unsigned(v.getUpper(row)).shiftLeft(64).add(unsigned(v.getLower(row)));
            case Duck.FLOAT -> v.getFloat(row);
            case Duck.DOUBLE -> v.getDouble(row);
            case Duck.DECIMAL_T -> switch (t.internal()) {
                case Duck.SMALLINT -> BigDecimal.valueOf(v.getShort(row), t.scale());
                case Duck.INTEGER -> BigDecimal.valueOf(v.getInt(row), t.scale());
                case Duck.BIGINT -> BigDecimal.valueOf(v.getLong(row), t.scale());
                default -> new BigDecimal(BigInteger.valueOf(v.getUpper(row)).shiftLeft(64)
                        .add(unsigned(v.getLower(row))), t.scale());
            };
            case Duck.VARCHAR -> t.json() ? new Json(v.getString(row)) : v.getString(row);
            case Duck.DATE -> LocalDate.ofEpochDay(v.getInt(row));
            case Duck.TIME -> LocalTime.ofNanoOfDay(v.getLong(row) * 1_000L);
            case Duck.TIMESTAMP -> Timestamp.valueOf(at(Math.floorDiv(v.getLong(row), 1_000_000L),
                    Math.floorMod(v.getLong(row), 1_000_000L) * 1_000L));
            case Duck.TIMESTAMP_S -> Timestamp.valueOf(at(v.getLong(row), 0));
            case Duck.TIMESTAMP_MS -> Timestamp.valueOf(at(Math.floorDiv(v.getLong(row), 1_000L),
                    Math.floorMod(v.getLong(row), 1_000L) * 1_000_000L));
            case Duck.TIMESTAMP_NS -> Timestamp.valueOf(at(Math.floorDiv(v.getLong(row), 1_000_000_000L),
                    Math.floorMod(v.getLong(row), 1_000_000_000L)));
            case Duck.TIMESTAMP_TZ -> OffsetDateTime.of(at(Math.floorDiv(v.getLong(row), 1_000_000L),
                    Math.floorMod(v.getLong(row), 1_000_000L) * 1_000L), ZoneOffset.UTC);
            case Duck.TIME_TZ -> {
                long bits = v.getLong(row);
                yield OffsetTime.of(LocalTime.ofNanoOfDay((bits >>> 24) * 1_000L),
                        ZoneOffset.ofTotalSeconds(57_599 - (int) (bits & 0xFF_FFFFL)));
            }
            case Duck.INTERVAL_T -> v.intervalText(row);
            case Duck.BLOB -> v.getBytes(row);
            case Duck.BIT -> bits(v.getBytes(row));
            case Duck.UUID -> v.getUuid(row);
            case Duck.ENUM -> t.dictionary().get(switch (t.internal()) {
                case Duck.UTINYINT -> Byte.toUnsignedInt(v.getByte(row));
                case Duck.USMALLINT -> Short.toUnsignedInt(v.getShort(row));
                default -> v.getInt(row);
            });
            case Duck.LIST -> {
                Node child = n.child();
                long offset = v.listOffset(row);
                int length = (int) v.listLength(row);
                List<@Nullable Object> items = new ArrayList<>(length);
                for (int i = 0; i < length; i++) {
                    items.add(object(child, (int) (offset + i)));
                }
                yield new Arr(java.util.Objects.requireNonNull(t.element()), items);
            }
            case Duck.ARRAY -> {
                Node child = n.child();
                int size = (int) t.size();
                List<@Nullable Object> items = new ArrayList<>(size);
                for (int i = 0; i < size; i++) {
                    items.add(object(child, row * size + i));
                }
                yield new Arr(java.util.Objects.requireNonNull(t.element()), items);
            }
            case Duck.STRUCT -> {
                List<@Nullable Object> attributes = new ArrayList<>(t.fields().size());
                for (int i = 0; i < t.fields().size(); i++) {
                    attributes.add(object(n.field(i), row));
                }
                yield new Rec(t, attributes);
            }
            case Duck.MAP -> {
                Node entries = n.child();
                Node keys = entries.field(0);
                Node values = entries.field(1);
                long offset = v.listOffset(row);
                int length = (int) v.listLength(row);
                Map<@Nullable Object, @Nullable Object> out = new LinkedHashMap<>();
                for (int i = 0; i < length; i++) {
                    out.put(object(keys, (int) (offset + i)), object(values, (int) (offset + i)));
                }
                yield out;
            }
            default -> throw DuckDbJdbcBases.refused("reading DuckDB's " + t.sqlName());
        };
    }

    private static LocalDateTime at(long seconds, long nanos) {
        return LocalDateTime.ofEpochSecond(seconds, (int) nanos, ZoneOffset.UTC);
    }

    private static BigInteger unsigned(long bits) {
        BigInteger b = BigInteger.valueOf(bits & Long.MAX_VALUE);
        return bits < 0 ? b.setBit(63) : b;
    }

    /** The JDBC type DuckDB's driver reported for {@code type} (1.5). */
    static int jdbcType(DuckType type) {
        return switch (type.id()) {
            case Duck.BOOLEAN -> java.sql.Types.BOOLEAN;
            case Duck.TINYINT -> java.sql.Types.TINYINT;
            case Duck.SMALLINT, Duck.UTINYINT -> java.sql.Types.SMALLINT;
            case Duck.INTEGER, Duck.USMALLINT -> java.sql.Types.INTEGER;
            case Duck.BIGINT, Duck.UINTEGER -> java.sql.Types.BIGINT;
            case Duck.FLOAT -> java.sql.Types.FLOAT;
            case Duck.DOUBLE -> java.sql.Types.DOUBLE;
            case Duck.DECIMAL_T -> java.sql.Types.DECIMAL;
            case Duck.VARCHAR -> type.json() ? java.sql.Types.OTHER : java.sql.Types.VARCHAR;
            case Duck.DATE -> java.sql.Types.DATE;
            case Duck.TIME -> java.sql.Types.TIME;
            case Duck.TIMESTAMP, Duck.TIMESTAMP_S, Duck.TIMESTAMP_MS, Duck.TIMESTAMP_NS -> java.sql.Types.TIMESTAMP;
            case Duck.TIMESTAMP_TZ -> java.sql.Types.TIMESTAMP_WITH_TIMEZONE;
            case Duck.TIME_TZ -> java.sql.Types.TIME_WITH_TIMEZONE;
            case Duck.BLOB -> java.sql.Types.BLOB;
            case Duck.LIST, Duck.ARRAY -> java.sql.Types.ARRAY;
            case Duck.STRUCT -> java.sql.Types.STRUCT;
            case Duck.BIT -> java.sql.Types.BIT;
            default -> java.sql.Types.OTHER;
        };
    }

    /** A BIT string's text: its first byte the count of padding bits before the first, then the bits from the high bit
     *  down (DuckDB's {@code bitstring_t}). */
    private static String bits(byte[] bytes) {
        int padding = bytes[0];
        int count = (bytes.length - 1) * 8 - padding;
        StringBuilder out = new StringBuilder(count);
        for (int i = 0; i < count; i++) {
            int at = i + padding;
            out.append((bytes[1 + at / 8] >> (7 - at % 8) & 1) == 1 ? '1' : '0');
        }
        return out.toString();
    }
}
