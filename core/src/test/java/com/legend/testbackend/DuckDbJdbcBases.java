// Copyright 2026 Legend Contributors
// SPDX-License-Identifier: Apache-2.0

package com.legend.testbackend;

/**
 * JDBC's interfaces with every method refused by name ({@link java.sql.SQLFeatureNotSupportedException}, or an
 * {@link UnsupportedOperationException} where the method declares none), for the tests' JDBC over DuckDB's C library
 * ({@code DuckDbJdbc}) to override what the tests use: a test that reaches anything else is told which method, never
 * answered by a default. Written once by a generator over the JDK's {@code java.sql} interfaces (the serving path's
 * step 8, 2026-12-14), one class per interface.
 */
@SuppressWarnings({"deprecation", "unused"})
final class DuckDbJdbcBases {

    private DuckDbJdbcBases() {
    }

    static java.sql.SQLFeatureNotSupportedException refused(String method) {
        return new java.sql.SQLFeatureNotSupportedException("the tests' JDBC over DuckDB's C library does not implement " + method);
    }

    abstract static class ConnectionBase implements java.sql.Connection {

        @Override
        public void abort(java.util.concurrent.Executor a0) throws java.sql.SQLException {
            throw refused("Connection.abort");
        }

        @Override
        public void clearWarnings() throws java.sql.SQLException {
            throw refused("Connection.clearWarnings");
        }

        @Override
        public void close() throws java.sql.SQLException {
            throw refused("Connection.close");
        }

        @Override
        public void commit() throws java.sql.SQLException {
            throw refused("Connection.commit");
        }

        @Override
        public java.sql.Array createArrayOf(java.lang.String a0, java.lang.Object[] a1) throws java.sql.SQLException {
            throw refused("Connection.createArrayOf");
        }

        @Override
        public java.sql.Blob createBlob() throws java.sql.SQLException {
            throw refused("Connection.createBlob");
        }

        @Override
        public java.sql.Clob createClob() throws java.sql.SQLException {
            throw refused("Connection.createClob");
        }

        @Override
        public java.sql.NClob createNClob() throws java.sql.SQLException {
            throw refused("Connection.createNClob");
        }

        @Override
        public java.sql.SQLXML createSQLXML() throws java.sql.SQLException {
            throw refused("Connection.createSQLXML");
        }

        @Override
        public java.sql.Statement createStatement() throws java.sql.SQLException {
            throw refused("Connection.createStatement");
        }

        @Override
        public java.sql.Statement createStatement(int a0, int a1, int a2) throws java.sql.SQLException {
            throw refused("Connection.createStatement");
        }

        @Override
        public java.sql.Statement createStatement(int a0, int a1) throws java.sql.SQLException {
            throw refused("Connection.createStatement");
        }

        @Override
        public java.sql.Struct createStruct(java.lang.String a0, java.lang.Object[] a1) throws java.sql.SQLException {
            throw refused("Connection.createStruct");
        }

        @Override
        public boolean getAutoCommit() throws java.sql.SQLException {
            throw refused("Connection.getAutoCommit");
        }

        @Override
        public java.lang.String getCatalog() throws java.sql.SQLException {
            throw refused("Connection.getCatalog");
        }

        @Override
        public java.util.Properties getClientInfo() throws java.sql.SQLException {
            throw refused("Connection.getClientInfo");
        }

        @Override
        public java.lang.String getClientInfo(java.lang.String a0) throws java.sql.SQLException {
            throw refused("Connection.getClientInfo");
        }

        @Override
        public int getHoldability() throws java.sql.SQLException {
            throw refused("Connection.getHoldability");
        }

        @Override
        public java.sql.DatabaseMetaData getMetaData() throws java.sql.SQLException {
            throw refused("Connection.getMetaData");
        }

        @Override
        public int getNetworkTimeout() throws java.sql.SQLException {
            throw refused("Connection.getNetworkTimeout");
        }

        @Override
        public java.lang.String getSchema() throws java.sql.SQLException {
            throw refused("Connection.getSchema");
        }

        @Override
        public int getTransactionIsolation() throws java.sql.SQLException {
            throw refused("Connection.getTransactionIsolation");
        }

        @Override
        public java.util.Map<java.lang.String, java.lang.Class<?>> getTypeMap() throws java.sql.SQLException {
            throw refused("Connection.getTypeMap");
        }

        @Override
        public java.sql.SQLWarning getWarnings() throws java.sql.SQLException {
            throw refused("Connection.getWarnings");
        }

        @Override
        public boolean isClosed() throws java.sql.SQLException {
            throw refused("Connection.isClosed");
        }

        @Override
        public boolean isReadOnly() throws java.sql.SQLException {
            throw refused("Connection.isReadOnly");
        }

        @Override
        public boolean isValid(int a0) throws java.sql.SQLException {
            throw refused("Connection.isValid");
        }

        @Override
        public boolean isWrapperFor(java.lang.Class<?> a0) throws java.sql.SQLException {
            throw refused("Connection.isWrapperFor");
        }

        @Override
        public java.lang.String nativeSQL(java.lang.String a0) throws java.sql.SQLException {
            throw refused("Connection.nativeSQL");
        }

        @Override
        public java.sql.CallableStatement prepareCall(java.lang.String a0, int a1, int a2, int a3) throws java.sql.SQLException {
            throw refused("Connection.prepareCall");
        }

        @Override
        public java.sql.CallableStatement prepareCall(java.lang.String a0, int a1, int a2) throws java.sql.SQLException {
            throw refused("Connection.prepareCall");
        }

        @Override
        public java.sql.CallableStatement prepareCall(java.lang.String a0) throws java.sql.SQLException {
            throw refused("Connection.prepareCall");
        }

        @Override
        public java.sql.PreparedStatement prepareStatement(java.lang.String a0, int[] a1) throws java.sql.SQLException {
            throw refused("Connection.prepareStatement");
        }

        @Override
        public java.sql.PreparedStatement prepareStatement(java.lang.String a0, java.lang.String[] a1) throws java.sql.SQLException {
            throw refused("Connection.prepareStatement");
        }

        @Override
        public java.sql.PreparedStatement prepareStatement(java.lang.String a0, int a1, int a2, int a3) throws java.sql.SQLException {
            throw refused("Connection.prepareStatement");
        }

        @Override
        public java.sql.PreparedStatement prepareStatement(java.lang.String a0, int a1, int a2) throws java.sql.SQLException {
            throw refused("Connection.prepareStatement");
        }

        @Override
        public java.sql.PreparedStatement prepareStatement(java.lang.String a0, int a1) throws java.sql.SQLException {
            throw refused("Connection.prepareStatement");
        }

        @Override
        public java.sql.PreparedStatement prepareStatement(java.lang.String a0) throws java.sql.SQLException {
            throw refused("Connection.prepareStatement");
        }

        @Override
        public void releaseSavepoint(java.sql.Savepoint a0) throws java.sql.SQLException {
            throw refused("Connection.releaseSavepoint");
        }

        @Override
        public void rollback() throws java.sql.SQLException {
            throw refused("Connection.rollback");
        }

        @Override
        public void rollback(java.sql.Savepoint a0) throws java.sql.SQLException {
            throw refused("Connection.rollback");
        }

        @Override
        public void setAutoCommit(boolean a0) throws java.sql.SQLException {
            throw refused("Connection.setAutoCommit");
        }

        @Override
        public void setCatalog(java.lang.String a0) throws java.sql.SQLException {
            throw refused("Connection.setCatalog");
        }

        @Override
        public void setClientInfo(java.lang.String a0, java.lang.String a1) {
            throw new UnsupportedOperationException("Connection.setClientInfo");
        }

        @Override
        public void setClientInfo(java.util.Properties a0) {
            throw new UnsupportedOperationException("Connection.setClientInfo");
        }

        @Override
        public void setHoldability(int a0) throws java.sql.SQLException {
            throw refused("Connection.setHoldability");
        }

        @Override
        public void setNetworkTimeout(java.util.concurrent.Executor a0, int a1) throws java.sql.SQLException {
            throw refused("Connection.setNetworkTimeout");
        }

        @Override
        public void setReadOnly(boolean a0) throws java.sql.SQLException {
            throw refused("Connection.setReadOnly");
        }

        @Override
        public java.sql.Savepoint setSavepoint() throws java.sql.SQLException {
            throw refused("Connection.setSavepoint");
        }

        @Override
        public java.sql.Savepoint setSavepoint(java.lang.String a0) throws java.sql.SQLException {
            throw refused("Connection.setSavepoint");
        }

        @Override
        public void setSchema(java.lang.String a0) throws java.sql.SQLException {
            throw refused("Connection.setSchema");
        }

        @Override
        public void setTransactionIsolation(int a0) throws java.sql.SQLException {
            throw refused("Connection.setTransactionIsolation");
        }

        @Override
        public void setTypeMap(java.util.Map<java.lang.String, java.lang.Class<?>> a0) throws java.sql.SQLException {
            throw refused("Connection.setTypeMap");
        }

        @Override
        public <T> T unwrap(java.lang.Class<T> a0) throws java.sql.SQLException {
            throw refused("Connection.unwrap");
        }
    }

    abstract static class PreparedStatementBase implements java.sql.PreparedStatement {

        @Override
        public void addBatch() throws java.sql.SQLException {
            throw refused("PreparedStatement.addBatch");
        }

        @Override
        public void addBatch(java.lang.String a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.addBatch");
        }

        @Override
        public void cancel() throws java.sql.SQLException {
            throw refused("PreparedStatement.cancel");
        }

        @Override
        public void clearBatch() throws java.sql.SQLException {
            throw refused("PreparedStatement.clearBatch");
        }

        @Override
        public void clearParameters() throws java.sql.SQLException {
            throw refused("PreparedStatement.clearParameters");
        }

        @Override
        public void clearWarnings() throws java.sql.SQLException {
            throw refused("PreparedStatement.clearWarnings");
        }

        @Override
        public void closeOnCompletion() throws java.sql.SQLException {
            throw refused("PreparedStatement.closeOnCompletion");
        }

        @Override
        public void close() throws java.sql.SQLException {
            throw refused("PreparedStatement.close");
        }

        @Override
        public int[] executeBatch() throws java.sql.SQLException {
            throw refused("PreparedStatement.executeBatch");
        }

        @Override
        public java.sql.ResultSet executeQuery() throws java.sql.SQLException {
            throw refused("PreparedStatement.executeQuery");
        }

        @Override
        public java.sql.ResultSet executeQuery(java.lang.String a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.executeQuery");
        }

        @Override
        public int executeUpdate() throws java.sql.SQLException {
            throw refused("PreparedStatement.executeUpdate");
        }

        @Override
        public int executeUpdate(java.lang.String a0, int[] a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.executeUpdate");
        }

        @Override
        public int executeUpdate(java.lang.String a0, java.lang.String[] a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.executeUpdate");
        }

        @Override
        public int executeUpdate(java.lang.String a0, int a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.executeUpdate");
        }

        @Override
        public int executeUpdate(java.lang.String a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.executeUpdate");
        }

        @Override
        public boolean execute() throws java.sql.SQLException {
            throw refused("PreparedStatement.execute");
        }

        @Override
        public boolean execute(java.lang.String a0, int[] a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.execute");
        }

        @Override
        public boolean execute(java.lang.String a0, java.lang.String[] a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.execute");
        }

        @Override
        public boolean execute(java.lang.String a0, int a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.execute");
        }

        @Override
        public boolean execute(java.lang.String a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.execute");
        }

        @Override
        public java.sql.Connection getConnection() throws java.sql.SQLException {
            throw refused("PreparedStatement.getConnection");
        }

        @Override
        public int getFetchDirection() throws java.sql.SQLException {
            throw refused("PreparedStatement.getFetchDirection");
        }

        @Override
        public int getFetchSize() throws java.sql.SQLException {
            throw refused("PreparedStatement.getFetchSize");
        }

        @Override
        public java.sql.ResultSet getGeneratedKeys() throws java.sql.SQLException {
            throw refused("PreparedStatement.getGeneratedKeys");
        }

        @Override
        public int getMaxFieldSize() throws java.sql.SQLException {
            throw refused("PreparedStatement.getMaxFieldSize");
        }

        @Override
        public int getMaxRows() throws java.sql.SQLException {
            throw refused("PreparedStatement.getMaxRows");
        }

        @Override
        public java.sql.ResultSetMetaData getMetaData() throws java.sql.SQLException {
            throw refused("PreparedStatement.getMetaData");
        }

        @Override
        public boolean getMoreResults() throws java.sql.SQLException {
            throw refused("PreparedStatement.getMoreResults");
        }

        @Override
        public boolean getMoreResults(int a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.getMoreResults");
        }

        @Override
        public java.sql.ParameterMetaData getParameterMetaData() throws java.sql.SQLException {
            throw refused("PreparedStatement.getParameterMetaData");
        }

        @Override
        public int getQueryTimeout() throws java.sql.SQLException {
            throw refused("PreparedStatement.getQueryTimeout");
        }

        @Override
        public int getResultSetConcurrency() throws java.sql.SQLException {
            throw refused("PreparedStatement.getResultSetConcurrency");
        }

        @Override
        public int getResultSetHoldability() throws java.sql.SQLException {
            throw refused("PreparedStatement.getResultSetHoldability");
        }

        @Override
        public int getResultSetType() throws java.sql.SQLException {
            throw refused("PreparedStatement.getResultSetType");
        }

        @Override
        public java.sql.ResultSet getResultSet() throws java.sql.SQLException {
            throw refused("PreparedStatement.getResultSet");
        }

        @Override
        public int getUpdateCount() throws java.sql.SQLException {
            throw refused("PreparedStatement.getUpdateCount");
        }

        @Override
        public java.sql.SQLWarning getWarnings() throws java.sql.SQLException {
            throw refused("PreparedStatement.getWarnings");
        }

        @Override
        public boolean isCloseOnCompletion() throws java.sql.SQLException {
            throw refused("PreparedStatement.isCloseOnCompletion");
        }

        @Override
        public boolean isClosed() throws java.sql.SQLException {
            throw refused("PreparedStatement.isClosed");
        }

        @Override
        public boolean isPoolable() throws java.sql.SQLException {
            throw refused("PreparedStatement.isPoolable");
        }

        @Override
        public boolean isWrapperFor(java.lang.Class<?> a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.isWrapperFor");
        }

        @Override
        public void setArray(int a0, java.sql.Array a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setArray");
        }

        @Override
        public void setAsciiStream(int a0, java.io.InputStream a1, int a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setAsciiStream");
        }

        @Override
        public void setAsciiStream(int a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setAsciiStream");
        }

        @Override
        public void setAsciiStream(int a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setAsciiStream");
        }

        @Override
        public void setBigDecimal(int a0, java.math.BigDecimal a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBigDecimal");
        }

        @Override
        public void setBinaryStream(int a0, java.io.InputStream a1, int a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBinaryStream");
        }

        @Override
        public void setBinaryStream(int a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBinaryStream");
        }

        @Override
        public void setBinaryStream(int a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBinaryStream");
        }

        @Override
        public void setBlob(int a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBlob");
        }

        @Override
        public void setBlob(int a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBlob");
        }

        @Override
        public void setBlob(int a0, java.sql.Blob a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBlob");
        }

        @Override
        public void setBoolean(int a0, boolean a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBoolean");
        }

        @Override
        public void setByte(int a0, byte a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setByte");
        }

        @Override
        public void setBytes(int a0, byte[] a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setBytes");
        }

        @Override
        public void setCharacterStream(int a0, java.io.Reader a1, int a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setCharacterStream");
        }

        @Override
        public void setCharacterStream(int a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setCharacterStream");
        }

        @Override
        public void setCharacterStream(int a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setCharacterStream");
        }

        @Override
        public void setClob(int a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setClob");
        }

        @Override
        public void setClob(int a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setClob");
        }

        @Override
        public void setClob(int a0, java.sql.Clob a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setClob");
        }

        @Override
        public void setCursorName(java.lang.String a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.setCursorName");
        }

        @Override
        public void setDate(int a0, java.sql.Date a1, java.util.Calendar a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setDate");
        }

        @Override
        public void setDate(int a0, java.sql.Date a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setDate");
        }

        @Override
        public void setDouble(int a0, double a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setDouble");
        }

        @Override
        public void setEscapeProcessing(boolean a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.setEscapeProcessing");
        }

        @Override
        public void setFetchDirection(int a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.setFetchDirection");
        }

        @Override
        public void setFetchSize(int a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.setFetchSize");
        }

        @Override
        public void setFloat(int a0, float a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setFloat");
        }

        @Override
        public void setInt(int a0, int a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setInt");
        }

        @Override
        public void setLong(int a0, long a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setLong");
        }

        @Override
        public void setMaxFieldSize(int a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.setMaxFieldSize");
        }

        @Override
        public void setMaxRows(int a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.setMaxRows");
        }

        @Override
        public void setNCharacterStream(int a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setNCharacterStream");
        }

        @Override
        public void setNCharacterStream(int a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setNCharacterStream");
        }

        @Override
        public void setNClob(int a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setNClob");
        }

        @Override
        public void setNClob(int a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setNClob");
        }

        @Override
        public void setNClob(int a0, java.sql.NClob a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setNClob");
        }

        @Override
        public void setNString(int a0, java.lang.String a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setNString");
        }

        @Override
        public void setNull(int a0, int a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setNull");
        }

        @Override
        public void setNull(int a0, int a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setNull");
        }

        @Override
        public void setObject(int a0, java.lang.Object a1, int a2, int a3) throws java.sql.SQLException {
            throw refused("PreparedStatement.setObject");
        }

        @Override
        public void setObject(int a0, java.lang.Object a1, int a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setObject");
        }

        @Override
        public void setObject(int a0, java.lang.Object a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setObject");
        }

        @Override
        public void setPoolable(boolean a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.setPoolable");
        }

        @Override
        public void setQueryTimeout(int a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.setQueryTimeout");
        }

        @Override
        public void setRef(int a0, java.sql.Ref a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setRef");
        }

        @Override
        public void setRowId(int a0, java.sql.RowId a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setRowId");
        }

        @Override
        public void setSQLXML(int a0, java.sql.SQLXML a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setSQLXML");
        }

        @Override
        public void setShort(int a0, short a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setShort");
        }

        @Override
        public void setString(int a0, java.lang.String a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setString");
        }

        @Override
        public void setTime(int a0, java.sql.Time a1, java.util.Calendar a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setTime");
        }

        @Override
        public void setTime(int a0, java.sql.Time a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setTime");
        }

        @Override
        public void setTimestamp(int a0, java.sql.Timestamp a1, java.util.Calendar a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setTimestamp");
        }

        @Override
        public void setTimestamp(int a0, java.sql.Timestamp a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setTimestamp");
        }

        @Override
        public void setURL(int a0, java.net.URL a1) throws java.sql.SQLException {
            throw refused("PreparedStatement.setURL");
        }

        @Deprecated
        @Override
        public void setUnicodeStream(int a0, java.io.InputStream a1, int a2) throws java.sql.SQLException {
            throw refused("PreparedStatement.setUnicodeStream");
        }

        @Override
        public <T> T unwrap(java.lang.Class<T> a0) throws java.sql.SQLException {
            throw refused("PreparedStatement.unwrap");
        }
    }

    abstract static class ResultSetBase implements java.sql.ResultSet {

        @Override
        public boolean absolute(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.absolute");
        }

        @Override
        public void afterLast() throws java.sql.SQLException {
            throw refused("ResultSet.afterLast");
        }

        @Override
        public void beforeFirst() throws java.sql.SQLException {
            throw refused("ResultSet.beforeFirst");
        }

        @Override
        public void cancelRowUpdates() throws java.sql.SQLException {
            throw refused("ResultSet.cancelRowUpdates");
        }

        @Override
        public void clearWarnings() throws java.sql.SQLException {
            throw refused("ResultSet.clearWarnings");
        }

        @Override
        public void close() throws java.sql.SQLException {
            throw refused("ResultSet.close");
        }

        @Override
        public void deleteRow() throws java.sql.SQLException {
            throw refused("ResultSet.deleteRow");
        }

        @Override
        public int findColumn(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.findColumn");
        }

        @Override
        public boolean first() throws java.sql.SQLException {
            throw refused("ResultSet.first");
        }

        @Override
        public java.sql.Array getArray(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getArray");
        }

        @Override
        public java.sql.Array getArray(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getArray");
        }

        @Override
        public java.io.InputStream getAsciiStream(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getAsciiStream");
        }

        @Override
        public java.io.InputStream getAsciiStream(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getAsciiStream");
        }

        @Deprecated
        @Override
        public java.math.BigDecimal getBigDecimal(java.lang.String a0, int a1) throws java.sql.SQLException {
            throw refused("ResultSet.getBigDecimal");
        }

        @Override
        public java.math.BigDecimal getBigDecimal(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBigDecimal");
        }

        @Deprecated
        @Override
        public java.math.BigDecimal getBigDecimal(int a0, int a1) throws java.sql.SQLException {
            throw refused("ResultSet.getBigDecimal");
        }

        @Override
        public java.math.BigDecimal getBigDecimal(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBigDecimal");
        }

        @Override
        public java.io.InputStream getBinaryStream(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBinaryStream");
        }

        @Override
        public java.io.InputStream getBinaryStream(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBinaryStream");
        }

        @Override
        public java.sql.Blob getBlob(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBlob");
        }

        @Override
        public java.sql.Blob getBlob(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBlob");
        }

        @Override
        public boolean getBoolean(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBoolean");
        }

        @Override
        public boolean getBoolean(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBoolean");
        }

        @Override
        public byte getByte(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getByte");
        }

        @Override
        public byte getByte(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getByte");
        }

        @Override
        public byte[] getBytes(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBytes");
        }

        @Override
        public byte[] getBytes(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getBytes");
        }

        @Override
        public java.io.Reader getCharacterStream(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getCharacterStream");
        }

        @Override
        public java.io.Reader getCharacterStream(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getCharacterStream");
        }

        @Override
        public java.sql.Clob getClob(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getClob");
        }

        @Override
        public java.sql.Clob getClob(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getClob");
        }

        @Override
        public int getConcurrency() throws java.sql.SQLException {
            throw refused("ResultSet.getConcurrency");
        }

        @Override
        public java.lang.String getCursorName() throws java.sql.SQLException {
            throw refused("ResultSet.getCursorName");
        }

        @Override
        public java.sql.Date getDate(java.lang.String a0, java.util.Calendar a1) throws java.sql.SQLException {
            throw refused("ResultSet.getDate");
        }

        @Override
        public java.sql.Date getDate(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getDate");
        }

        @Override
        public java.sql.Date getDate(int a0, java.util.Calendar a1) throws java.sql.SQLException {
            throw refused("ResultSet.getDate");
        }

        @Override
        public java.sql.Date getDate(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getDate");
        }

        @Override
        public double getDouble(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getDouble");
        }

        @Override
        public double getDouble(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getDouble");
        }

        @Override
        public int getFetchDirection() throws java.sql.SQLException {
            throw refused("ResultSet.getFetchDirection");
        }

        @Override
        public int getFetchSize() throws java.sql.SQLException {
            throw refused("ResultSet.getFetchSize");
        }

        @Override
        public float getFloat(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getFloat");
        }

        @Override
        public float getFloat(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getFloat");
        }

        @Override
        public int getHoldability() throws java.sql.SQLException {
            throw refused("ResultSet.getHoldability");
        }

        @Override
        public int getInt(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getInt");
        }

        @Override
        public int getInt(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getInt");
        }

        @Override
        public long getLong(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getLong");
        }

        @Override
        public long getLong(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getLong");
        }

        @Override
        public java.sql.ResultSetMetaData getMetaData() throws java.sql.SQLException {
            throw refused("ResultSet.getMetaData");
        }

        @Override
        public java.io.Reader getNCharacterStream(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getNCharacterStream");
        }

        @Override
        public java.io.Reader getNCharacterStream(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getNCharacterStream");
        }

        @Override
        public java.sql.NClob getNClob(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getNClob");
        }

        @Override
        public java.sql.NClob getNClob(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getNClob");
        }

        @Override
        public java.lang.String getNString(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getNString");
        }

        @Override
        public java.lang.String getNString(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getNString");
        }

        @Override
        public <T> T getObject(java.lang.String a0, java.lang.Class<T> a1) throws java.sql.SQLException {
            throw refused("ResultSet.getObject");
        }

        @Override
        public java.lang.Object getObject(java.lang.String a0, java.util.Map<java.lang.String, java.lang.Class<?>> a1) throws java.sql.SQLException {
            throw refused("ResultSet.getObject");
        }

        @Override
        public java.lang.Object getObject(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getObject");
        }

        @Override
        public <T> T getObject(int a0, java.lang.Class<T> a1) throws java.sql.SQLException {
            throw refused("ResultSet.getObject");
        }

        @Override
        public java.lang.Object getObject(int a0, java.util.Map<java.lang.String, java.lang.Class<?>> a1) throws java.sql.SQLException {
            throw refused("ResultSet.getObject");
        }

        @Override
        public java.lang.Object getObject(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getObject");
        }

        @Override
        public java.sql.Ref getRef(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getRef");
        }

        @Override
        public java.sql.Ref getRef(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getRef");
        }

        @Override
        public java.sql.RowId getRowId(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getRowId");
        }

        @Override
        public java.sql.RowId getRowId(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getRowId");
        }

        @Override
        public int getRow() throws java.sql.SQLException {
            throw refused("ResultSet.getRow");
        }

        @Override
        public java.sql.SQLXML getSQLXML(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getSQLXML");
        }

        @Override
        public java.sql.SQLXML getSQLXML(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getSQLXML");
        }

        @Override
        public short getShort(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getShort");
        }

        @Override
        public short getShort(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getShort");
        }

        @Override
        public java.sql.Statement getStatement() throws java.sql.SQLException {
            throw refused("ResultSet.getStatement");
        }

        @Override
        public java.lang.String getString(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getString");
        }

        @Override
        public java.lang.String getString(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getString");
        }

        @Override
        public java.sql.Time getTime(java.lang.String a0, java.util.Calendar a1) throws java.sql.SQLException {
            throw refused("ResultSet.getTime");
        }

        @Override
        public java.sql.Time getTime(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getTime");
        }

        @Override
        public java.sql.Time getTime(int a0, java.util.Calendar a1) throws java.sql.SQLException {
            throw refused("ResultSet.getTime");
        }

        @Override
        public java.sql.Time getTime(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getTime");
        }

        @Override
        public java.sql.Timestamp getTimestamp(java.lang.String a0, java.util.Calendar a1) throws java.sql.SQLException {
            throw refused("ResultSet.getTimestamp");
        }

        @Override
        public java.sql.Timestamp getTimestamp(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getTimestamp");
        }

        @Override
        public java.sql.Timestamp getTimestamp(int a0, java.util.Calendar a1) throws java.sql.SQLException {
            throw refused("ResultSet.getTimestamp");
        }

        @Override
        public java.sql.Timestamp getTimestamp(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getTimestamp");
        }

        @Override
        public int getType() throws java.sql.SQLException {
            throw refused("ResultSet.getType");
        }

        @Override
        public java.net.URL getURL(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getURL");
        }

        @Override
        public java.net.URL getURL(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getURL");
        }

        @Deprecated
        @Override
        public java.io.InputStream getUnicodeStream(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.getUnicodeStream");
        }

        @Deprecated
        @Override
        public java.io.InputStream getUnicodeStream(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.getUnicodeStream");
        }

        @Override
        public java.sql.SQLWarning getWarnings() throws java.sql.SQLException {
            throw refused("ResultSet.getWarnings");
        }

        @Override
        public void insertRow() throws java.sql.SQLException {
            throw refused("ResultSet.insertRow");
        }

        @Override
        public boolean isAfterLast() throws java.sql.SQLException {
            throw refused("ResultSet.isAfterLast");
        }

        @Override
        public boolean isBeforeFirst() throws java.sql.SQLException {
            throw refused("ResultSet.isBeforeFirst");
        }

        @Override
        public boolean isClosed() throws java.sql.SQLException {
            throw refused("ResultSet.isClosed");
        }

        @Override
        public boolean isFirst() throws java.sql.SQLException {
            throw refused("ResultSet.isFirst");
        }

        @Override
        public boolean isLast() throws java.sql.SQLException {
            throw refused("ResultSet.isLast");
        }

        @Override
        public boolean isWrapperFor(java.lang.Class<?> a0) throws java.sql.SQLException {
            throw refused("ResultSet.isWrapperFor");
        }

        @Override
        public boolean last() throws java.sql.SQLException {
            throw refused("ResultSet.last");
        }

        @Override
        public void moveToCurrentRow() throws java.sql.SQLException {
            throw refused("ResultSet.moveToCurrentRow");
        }

        @Override
        public void moveToInsertRow() throws java.sql.SQLException {
            throw refused("ResultSet.moveToInsertRow");
        }

        @Override
        public boolean next() throws java.sql.SQLException {
            throw refused("ResultSet.next");
        }

        @Override
        public boolean previous() throws java.sql.SQLException {
            throw refused("ResultSet.previous");
        }

        @Override
        public void refreshRow() throws java.sql.SQLException {
            throw refused("ResultSet.refreshRow");
        }

        @Override
        public boolean relative(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.relative");
        }

        @Override
        public boolean rowDeleted() throws java.sql.SQLException {
            throw refused("ResultSet.rowDeleted");
        }

        @Override
        public boolean rowInserted() throws java.sql.SQLException {
            throw refused("ResultSet.rowInserted");
        }

        @Override
        public boolean rowUpdated() throws java.sql.SQLException {
            throw refused("ResultSet.rowUpdated");
        }

        @Override
        public void setFetchDirection(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.setFetchDirection");
        }

        @Override
        public void setFetchSize(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.setFetchSize");
        }

        @Override
        public <T> T unwrap(java.lang.Class<T> a0) throws java.sql.SQLException {
            throw refused("ResultSet.unwrap");
        }

        @Override
        public void updateArray(java.lang.String a0, java.sql.Array a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateArray");
        }

        @Override
        public void updateArray(int a0, java.sql.Array a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateArray");
        }

        @Override
        public void updateAsciiStream(java.lang.String a0, java.io.InputStream a1, int a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateAsciiStream");
        }

        @Override
        public void updateAsciiStream(java.lang.String a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateAsciiStream");
        }

        @Override
        public void updateAsciiStream(java.lang.String a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateAsciiStream");
        }

        @Override
        public void updateAsciiStream(int a0, java.io.InputStream a1, int a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateAsciiStream");
        }

        @Override
        public void updateAsciiStream(int a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateAsciiStream");
        }

        @Override
        public void updateAsciiStream(int a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateAsciiStream");
        }

        @Override
        public void updateBigDecimal(java.lang.String a0, java.math.BigDecimal a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBigDecimal");
        }

        @Override
        public void updateBigDecimal(int a0, java.math.BigDecimal a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBigDecimal");
        }

        @Override
        public void updateBinaryStream(java.lang.String a0, java.io.InputStream a1, int a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateBinaryStream");
        }

        @Override
        public void updateBinaryStream(java.lang.String a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateBinaryStream");
        }

        @Override
        public void updateBinaryStream(java.lang.String a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBinaryStream");
        }

        @Override
        public void updateBinaryStream(int a0, java.io.InputStream a1, int a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateBinaryStream");
        }

        @Override
        public void updateBinaryStream(int a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateBinaryStream");
        }

        @Override
        public void updateBinaryStream(int a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBinaryStream");
        }

        @Override
        public void updateBlob(java.lang.String a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateBlob");
        }

        @Override
        public void updateBlob(java.lang.String a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBlob");
        }

        @Override
        public void updateBlob(java.lang.String a0, java.sql.Blob a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBlob");
        }

        @Override
        public void updateBlob(int a0, java.io.InputStream a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateBlob");
        }

        @Override
        public void updateBlob(int a0, java.io.InputStream a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBlob");
        }

        @Override
        public void updateBlob(int a0, java.sql.Blob a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBlob");
        }

        @Override
        public void updateBoolean(java.lang.String a0, boolean a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBoolean");
        }

        @Override
        public void updateBoolean(int a0, boolean a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBoolean");
        }

        @Override
        public void updateByte(java.lang.String a0, byte a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateByte");
        }

        @Override
        public void updateByte(int a0, byte a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateByte");
        }

        @Override
        public void updateBytes(java.lang.String a0, byte[] a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBytes");
        }

        @Override
        public void updateBytes(int a0, byte[] a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateBytes");
        }

        @Override
        public void updateCharacterStream(java.lang.String a0, java.io.Reader a1, int a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateCharacterStream");
        }

        @Override
        public void updateCharacterStream(java.lang.String a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateCharacterStream");
        }

        @Override
        public void updateCharacterStream(java.lang.String a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateCharacterStream");
        }

        @Override
        public void updateCharacterStream(int a0, java.io.Reader a1, int a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateCharacterStream");
        }

        @Override
        public void updateCharacterStream(int a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateCharacterStream");
        }

        @Override
        public void updateCharacterStream(int a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateCharacterStream");
        }

        @Override
        public void updateClob(java.lang.String a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateClob");
        }

        @Override
        public void updateClob(java.lang.String a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateClob");
        }

        @Override
        public void updateClob(java.lang.String a0, java.sql.Clob a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateClob");
        }

        @Override
        public void updateClob(int a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateClob");
        }

        @Override
        public void updateClob(int a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateClob");
        }

        @Override
        public void updateClob(int a0, java.sql.Clob a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateClob");
        }

        @Override
        public void updateDate(java.lang.String a0, java.sql.Date a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateDate");
        }

        @Override
        public void updateDate(int a0, java.sql.Date a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateDate");
        }

        @Override
        public void updateDouble(java.lang.String a0, double a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateDouble");
        }

        @Override
        public void updateDouble(int a0, double a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateDouble");
        }

        @Override
        public void updateFloat(java.lang.String a0, float a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateFloat");
        }

        @Override
        public void updateFloat(int a0, float a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateFloat");
        }

        @Override
        public void updateInt(java.lang.String a0, int a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateInt");
        }

        @Override
        public void updateInt(int a0, int a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateInt");
        }

        @Override
        public void updateLong(java.lang.String a0, long a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateLong");
        }

        @Override
        public void updateLong(int a0, long a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateLong");
        }

        @Override
        public void updateNCharacterStream(java.lang.String a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateNCharacterStream");
        }

        @Override
        public void updateNCharacterStream(java.lang.String a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateNCharacterStream");
        }

        @Override
        public void updateNCharacterStream(int a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateNCharacterStream");
        }

        @Override
        public void updateNCharacterStream(int a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateNCharacterStream");
        }

        @Override
        public void updateNClob(java.lang.String a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateNClob");
        }

        @Override
        public void updateNClob(java.lang.String a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateNClob");
        }

        @Override
        public void updateNClob(java.lang.String a0, java.sql.NClob a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateNClob");
        }

        @Override
        public void updateNClob(int a0, java.io.Reader a1, long a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateNClob");
        }

        @Override
        public void updateNClob(int a0, java.io.Reader a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateNClob");
        }

        @Override
        public void updateNClob(int a0, java.sql.NClob a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateNClob");
        }

        @Override
        public void updateNString(java.lang.String a0, java.lang.String a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateNString");
        }

        @Override
        public void updateNString(int a0, java.lang.String a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateNString");
        }

        @Override
        public void updateNull(java.lang.String a0) throws java.sql.SQLException {
            throw refused("ResultSet.updateNull");
        }

        @Override
        public void updateNull(int a0) throws java.sql.SQLException {
            throw refused("ResultSet.updateNull");
        }

        @Override
        public void updateObject(java.lang.String a0, java.lang.Object a1, int a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateObject");
        }

        @Override
        public void updateObject(java.lang.String a0, java.lang.Object a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateObject");
        }

        @Override
        public void updateObject(int a0, java.lang.Object a1, int a2) throws java.sql.SQLException {
            throw refused("ResultSet.updateObject");
        }

        @Override
        public void updateObject(int a0, java.lang.Object a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateObject");
        }

        @Override
        public void updateRef(java.lang.String a0, java.sql.Ref a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateRef");
        }

        @Override
        public void updateRef(int a0, java.sql.Ref a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateRef");
        }

        @Override
        public void updateRowId(java.lang.String a0, java.sql.RowId a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateRowId");
        }

        @Override
        public void updateRowId(int a0, java.sql.RowId a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateRowId");
        }

        @Override
        public void updateRow() throws java.sql.SQLException {
            throw refused("ResultSet.updateRow");
        }

        @Override
        public void updateSQLXML(java.lang.String a0, java.sql.SQLXML a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateSQLXML");
        }

        @Override
        public void updateSQLXML(int a0, java.sql.SQLXML a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateSQLXML");
        }

        @Override
        public void updateShort(java.lang.String a0, short a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateShort");
        }

        @Override
        public void updateShort(int a0, short a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateShort");
        }

        @Override
        public void updateString(java.lang.String a0, java.lang.String a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateString");
        }

        @Override
        public void updateString(int a0, java.lang.String a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateString");
        }

        @Override
        public void updateTime(java.lang.String a0, java.sql.Time a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateTime");
        }

        @Override
        public void updateTime(int a0, java.sql.Time a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateTime");
        }

        @Override
        public void updateTimestamp(java.lang.String a0, java.sql.Timestamp a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateTimestamp");
        }

        @Override
        public void updateTimestamp(int a0, java.sql.Timestamp a1) throws java.sql.SQLException {
            throw refused("ResultSet.updateTimestamp");
        }

        @Override
        public boolean wasNull() throws java.sql.SQLException {
            throw refused("ResultSet.wasNull");
        }
    }

    abstract static class ResultSetMetaDataBase implements java.sql.ResultSetMetaData {

        @Override
        public java.lang.String getCatalogName(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getCatalogName");
        }

        @Override
        public java.lang.String getColumnClassName(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getColumnClassName");
        }

        @Override
        public int getColumnCount() throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getColumnCount");
        }

        @Override
        public int getColumnDisplaySize(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getColumnDisplaySize");
        }

        @Override
        public java.lang.String getColumnLabel(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getColumnLabel");
        }

        @Override
        public java.lang.String getColumnName(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getColumnName");
        }

        @Override
        public java.lang.String getColumnTypeName(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getColumnTypeName");
        }

        @Override
        public int getColumnType(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getColumnType");
        }

        @Override
        public int getPrecision(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getPrecision");
        }

        @Override
        public int getScale(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getScale");
        }

        @Override
        public java.lang.String getSchemaName(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getSchemaName");
        }

        @Override
        public java.lang.String getTableName(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.getTableName");
        }

        @Override
        public boolean isAutoIncrement(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isAutoIncrement");
        }

        @Override
        public boolean isCaseSensitive(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isCaseSensitive");
        }

        @Override
        public boolean isCurrency(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isCurrency");
        }

        @Override
        public boolean isDefinitelyWritable(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isDefinitelyWritable");
        }

        @Override
        public int isNullable(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isNullable");
        }

        @Override
        public boolean isReadOnly(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isReadOnly");
        }

        @Override
        public boolean isSearchable(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isSearchable");
        }

        @Override
        public boolean isSigned(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isSigned");
        }

        @Override
        public boolean isWrapperFor(java.lang.Class<?> a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isWrapperFor");
        }

        @Override
        public boolean isWritable(int a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.isWritable");
        }

        @Override
        public <T> T unwrap(java.lang.Class<T> a0) throws java.sql.SQLException {
            throw refused("ResultSetMetaData.unwrap");
        }
    }

    abstract static class DatabaseMetaDataBase implements java.sql.DatabaseMetaData {

        @Override
        public boolean allProceduresAreCallable() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.allProceduresAreCallable");
        }

        @Override
        public boolean allTablesAreSelectable() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.allTablesAreSelectable");
        }

        @Override
        public boolean autoCommitFailureClosesAllResultSets() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.autoCommitFailureClosesAllResultSets");
        }

        @Override
        public boolean dataDefinitionCausesTransactionCommit() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.dataDefinitionCausesTransactionCommit");
        }

        @Override
        public boolean dataDefinitionIgnoredInTransactions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.dataDefinitionIgnoredInTransactions");
        }

        @Override
        public boolean deletesAreDetected(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.deletesAreDetected");
        }

        @Override
        public boolean doesMaxRowSizeIncludeBlobs() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.doesMaxRowSizeIncludeBlobs");
        }

        @Override
        public boolean generatedKeyAlwaysReturned() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.generatedKeyAlwaysReturned");
        }

        @Override
        public java.sql.ResultSet getAttributes(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String a3) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getAttributes");
        }

        @Override
        public java.sql.ResultSet getBestRowIdentifier(java.lang.String a0, java.lang.String a1, java.lang.String a2, int a3, boolean a4) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getBestRowIdentifier");
        }

        @Override
        public java.lang.String getCatalogSeparator() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getCatalogSeparator");
        }

        @Override
        public java.lang.String getCatalogTerm() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getCatalogTerm");
        }

        @Override
        public java.sql.ResultSet getCatalogs() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getCatalogs");
        }

        @Override
        public java.sql.ResultSet getClientInfoProperties() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getClientInfoProperties");
        }

        @Override
        public java.sql.ResultSet getColumnPrivileges(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String a3) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getColumnPrivileges");
        }

        @Override
        public java.sql.ResultSet getColumns(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String a3) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getColumns");
        }

        @Override
        public java.sql.Connection getConnection() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getConnection");
        }

        @Override
        public java.sql.ResultSet getCrossReference(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String a3, java.lang.String a4, java.lang.String a5) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getCrossReference");
        }

        @Override
        public int getDatabaseMajorVersion() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getDatabaseMajorVersion");
        }

        @Override
        public int getDatabaseMinorVersion() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getDatabaseMinorVersion");
        }

        @Override
        public java.lang.String getDatabaseProductName() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getDatabaseProductName");
        }

        @Override
        public java.lang.String getDatabaseProductVersion() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getDatabaseProductVersion");
        }

        @Override
        public int getDefaultTransactionIsolation() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getDefaultTransactionIsolation");
        }

        @Override
        public int getDriverMajorVersion() {
            throw new UnsupportedOperationException("DatabaseMetaData.getDriverMajorVersion");
        }

        @Override
        public int getDriverMinorVersion() {
            throw new UnsupportedOperationException("DatabaseMetaData.getDriverMinorVersion");
        }

        @Override
        public java.lang.String getDriverName() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getDriverName");
        }

        @Override
        public java.lang.String getDriverVersion() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getDriverVersion");
        }

        @Override
        public java.sql.ResultSet getExportedKeys(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getExportedKeys");
        }

        @Override
        public java.lang.String getExtraNameCharacters() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getExtraNameCharacters");
        }

        @Override
        public java.sql.ResultSet getFunctionColumns(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String a3) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getFunctionColumns");
        }

        @Override
        public java.sql.ResultSet getFunctions(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getFunctions");
        }

        @Override
        public java.lang.String getIdentifierQuoteString() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getIdentifierQuoteString");
        }

        @Override
        public java.sql.ResultSet getImportedKeys(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getImportedKeys");
        }

        @Override
        public java.sql.ResultSet getIndexInfo(java.lang.String a0, java.lang.String a1, java.lang.String a2, boolean a3, boolean a4) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getIndexInfo");
        }

        @Override
        public int getJDBCMajorVersion() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getJDBCMajorVersion");
        }

        @Override
        public int getJDBCMinorVersion() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getJDBCMinorVersion");
        }

        @Override
        public int getMaxBinaryLiteralLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxBinaryLiteralLength");
        }

        @Override
        public int getMaxCatalogNameLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxCatalogNameLength");
        }

        @Override
        public int getMaxCharLiteralLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxCharLiteralLength");
        }

        @Override
        public int getMaxColumnNameLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxColumnNameLength");
        }

        @Override
        public int getMaxColumnsInGroupBy() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxColumnsInGroupBy");
        }

        @Override
        public int getMaxColumnsInIndex() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxColumnsInIndex");
        }

        @Override
        public int getMaxColumnsInOrderBy() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxColumnsInOrderBy");
        }

        @Override
        public int getMaxColumnsInSelect() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxColumnsInSelect");
        }

        @Override
        public int getMaxColumnsInTable() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxColumnsInTable");
        }

        @Override
        public int getMaxConnections() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxConnections");
        }

        @Override
        public int getMaxCursorNameLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxCursorNameLength");
        }

        @Override
        public int getMaxIndexLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxIndexLength");
        }

        @Override
        public int getMaxProcedureNameLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxProcedureNameLength");
        }

        @Override
        public int getMaxRowSize() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxRowSize");
        }

        @Override
        public int getMaxSchemaNameLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxSchemaNameLength");
        }

        @Override
        public int getMaxStatementLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxStatementLength");
        }

        @Override
        public int getMaxStatements() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxStatements");
        }

        @Override
        public int getMaxTableNameLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxTableNameLength");
        }

        @Override
        public int getMaxTablesInSelect() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxTablesInSelect");
        }

        @Override
        public int getMaxUserNameLength() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getMaxUserNameLength");
        }

        @Override
        public java.lang.String getNumericFunctions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getNumericFunctions");
        }

        @Override
        public java.sql.ResultSet getPrimaryKeys(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getPrimaryKeys");
        }

        @Override
        public java.sql.ResultSet getProcedureColumns(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String a3) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getProcedureColumns");
        }

        @Override
        public java.lang.String getProcedureTerm() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getProcedureTerm");
        }

        @Override
        public java.sql.ResultSet getProcedures(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getProcedures");
        }

        @Override
        public java.sql.ResultSet getPseudoColumns(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String a3) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getPseudoColumns");
        }

        @Override
        public int getResultSetHoldability() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getResultSetHoldability");
        }

        @Override
        public java.sql.RowIdLifetime getRowIdLifetime() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getRowIdLifetime");
        }

        @Override
        public java.lang.String getSQLKeywords() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSQLKeywords");
        }

        @Override
        public int getSQLStateType() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSQLStateType");
        }

        @Override
        public java.lang.String getSchemaTerm() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSchemaTerm");
        }

        @Override
        public java.sql.ResultSet getSchemas() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSchemas");
        }

        @Override
        public java.sql.ResultSet getSchemas(java.lang.String a0, java.lang.String a1) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSchemas");
        }

        @Override
        public java.lang.String getSearchStringEscape() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSearchStringEscape");
        }

        @Override
        public java.lang.String getStringFunctions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getStringFunctions");
        }

        @Override
        public java.sql.ResultSet getSuperTables(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSuperTables");
        }

        @Override
        public java.sql.ResultSet getSuperTypes(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSuperTypes");
        }

        @Override
        public java.lang.String getSystemFunctions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getSystemFunctions");
        }

        @Override
        public java.sql.ResultSet getTablePrivileges(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getTablePrivileges");
        }

        @Override
        public java.sql.ResultSet getTableTypes() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getTableTypes");
        }

        @Override
        public java.sql.ResultSet getTables(java.lang.String a0, java.lang.String a1, java.lang.String a2, java.lang.String[] a3) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getTables");
        }

        @Override
        public java.lang.String getTimeDateFunctions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getTimeDateFunctions");
        }

        @Override
        public java.sql.ResultSet getTypeInfo() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getTypeInfo");
        }

        @Override
        public java.sql.ResultSet getUDTs(java.lang.String a0, java.lang.String a1, java.lang.String a2, int[] a3) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getUDTs");
        }

        @Override
        public java.lang.String getURL() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getURL");
        }

        @Override
        public java.lang.String getUserName() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getUserName");
        }

        @Override
        public java.sql.ResultSet getVersionColumns(java.lang.String a0, java.lang.String a1, java.lang.String a2) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.getVersionColumns");
        }

        @Override
        public boolean insertsAreDetected(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.insertsAreDetected");
        }

        @Override
        public boolean isCatalogAtStart() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.isCatalogAtStart");
        }

        @Override
        public boolean isReadOnly() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.isReadOnly");
        }

        @Override
        public boolean isWrapperFor(java.lang.Class<?> a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.isWrapperFor");
        }

        @Override
        public boolean locatorsUpdateCopy() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.locatorsUpdateCopy");
        }

        @Override
        public boolean nullPlusNonNullIsNull() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.nullPlusNonNullIsNull");
        }

        @Override
        public boolean nullsAreSortedAtEnd() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.nullsAreSortedAtEnd");
        }

        @Override
        public boolean nullsAreSortedAtStart() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.nullsAreSortedAtStart");
        }

        @Override
        public boolean nullsAreSortedHigh() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.nullsAreSortedHigh");
        }

        @Override
        public boolean nullsAreSortedLow() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.nullsAreSortedLow");
        }

        @Override
        public boolean othersDeletesAreVisible(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.othersDeletesAreVisible");
        }

        @Override
        public boolean othersInsertsAreVisible(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.othersInsertsAreVisible");
        }

        @Override
        public boolean othersUpdatesAreVisible(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.othersUpdatesAreVisible");
        }

        @Override
        public boolean ownDeletesAreVisible(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.ownDeletesAreVisible");
        }

        @Override
        public boolean ownInsertsAreVisible(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.ownInsertsAreVisible");
        }

        @Override
        public boolean ownUpdatesAreVisible(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.ownUpdatesAreVisible");
        }

        @Override
        public boolean storesLowerCaseIdentifiers() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.storesLowerCaseIdentifiers");
        }

        @Override
        public boolean storesLowerCaseQuotedIdentifiers() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.storesLowerCaseQuotedIdentifiers");
        }

        @Override
        public boolean storesMixedCaseIdentifiers() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.storesMixedCaseIdentifiers");
        }

        @Override
        public boolean storesMixedCaseQuotedIdentifiers() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.storesMixedCaseQuotedIdentifiers");
        }

        @Override
        public boolean storesUpperCaseIdentifiers() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.storesUpperCaseIdentifiers");
        }

        @Override
        public boolean storesUpperCaseQuotedIdentifiers() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.storesUpperCaseQuotedIdentifiers");
        }

        @Override
        public boolean supportsANSI92EntryLevelSQL() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsANSI92EntryLevelSQL");
        }

        @Override
        public boolean supportsANSI92FullSQL() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsANSI92FullSQL");
        }

        @Override
        public boolean supportsANSI92IntermediateSQL() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsANSI92IntermediateSQL");
        }

        @Override
        public boolean supportsAlterTableWithAddColumn() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsAlterTableWithAddColumn");
        }

        @Override
        public boolean supportsAlterTableWithDropColumn() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsAlterTableWithDropColumn");
        }

        @Override
        public boolean supportsBatchUpdates() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsBatchUpdates");
        }

        @Override
        public boolean supportsCatalogsInDataManipulation() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsCatalogsInDataManipulation");
        }

        @Override
        public boolean supportsCatalogsInIndexDefinitions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsCatalogsInIndexDefinitions");
        }

        @Override
        public boolean supportsCatalogsInPrivilegeDefinitions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsCatalogsInPrivilegeDefinitions");
        }

        @Override
        public boolean supportsCatalogsInProcedureCalls() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsCatalogsInProcedureCalls");
        }

        @Override
        public boolean supportsCatalogsInTableDefinitions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsCatalogsInTableDefinitions");
        }

        @Override
        public boolean supportsColumnAliasing() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsColumnAliasing");
        }

        @Override
        public boolean supportsConvert() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsConvert");
        }

        @Override
        public boolean supportsConvert(int a0, int a1) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsConvert");
        }

        @Override
        public boolean supportsCoreSQLGrammar() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsCoreSQLGrammar");
        }

        @Override
        public boolean supportsCorrelatedSubqueries() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsCorrelatedSubqueries");
        }

        @Override
        public boolean supportsDataDefinitionAndDataManipulationTransactions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsDataDefinitionAndDataManipulationTransactions");
        }

        @Override
        public boolean supportsDataManipulationTransactionsOnly() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsDataManipulationTransactionsOnly");
        }

        @Override
        public boolean supportsDifferentTableCorrelationNames() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsDifferentTableCorrelationNames");
        }

        @Override
        public boolean supportsExpressionsInOrderBy() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsExpressionsInOrderBy");
        }

        @Override
        public boolean supportsExtendedSQLGrammar() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsExtendedSQLGrammar");
        }

        @Override
        public boolean supportsFullOuterJoins() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsFullOuterJoins");
        }

        @Override
        public boolean supportsGetGeneratedKeys() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsGetGeneratedKeys");
        }

        @Override
        public boolean supportsGroupByBeyondSelect() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsGroupByBeyondSelect");
        }

        @Override
        public boolean supportsGroupByUnrelated() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsGroupByUnrelated");
        }

        @Override
        public boolean supportsGroupBy() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsGroupBy");
        }

        @Override
        public boolean supportsIntegrityEnhancementFacility() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsIntegrityEnhancementFacility");
        }

        @Override
        public boolean supportsLikeEscapeClause() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsLikeEscapeClause");
        }

        @Override
        public boolean supportsLimitedOuterJoins() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsLimitedOuterJoins");
        }

        @Override
        public boolean supportsMinimumSQLGrammar() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsMinimumSQLGrammar");
        }

        @Override
        public boolean supportsMixedCaseIdentifiers() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsMixedCaseIdentifiers");
        }

        @Override
        public boolean supportsMixedCaseQuotedIdentifiers() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsMixedCaseQuotedIdentifiers");
        }

        @Override
        public boolean supportsMultipleOpenResults() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsMultipleOpenResults");
        }

        @Override
        public boolean supportsMultipleResultSets() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsMultipleResultSets");
        }

        @Override
        public boolean supportsMultipleTransactions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsMultipleTransactions");
        }

        @Override
        public boolean supportsNamedParameters() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsNamedParameters");
        }

        @Override
        public boolean supportsNonNullableColumns() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsNonNullableColumns");
        }

        @Override
        public boolean supportsOpenCursorsAcrossCommit() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsOpenCursorsAcrossCommit");
        }

        @Override
        public boolean supportsOpenCursorsAcrossRollback() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsOpenCursorsAcrossRollback");
        }

        @Override
        public boolean supportsOpenStatementsAcrossCommit() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsOpenStatementsAcrossCommit");
        }

        @Override
        public boolean supportsOpenStatementsAcrossRollback() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsOpenStatementsAcrossRollback");
        }

        @Override
        public boolean supportsOrderByUnrelated() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsOrderByUnrelated");
        }

        @Override
        public boolean supportsOuterJoins() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsOuterJoins");
        }

        @Override
        public boolean supportsPositionedDelete() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsPositionedDelete");
        }

        @Override
        public boolean supportsPositionedUpdate() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsPositionedUpdate");
        }

        @Override
        public boolean supportsResultSetConcurrency(int a0, int a1) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsResultSetConcurrency");
        }

        @Override
        public boolean supportsResultSetHoldability(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsResultSetHoldability");
        }

        @Override
        public boolean supportsResultSetType(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsResultSetType");
        }

        @Override
        public boolean supportsSavepoints() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSavepoints");
        }

        @Override
        public boolean supportsSchemasInDataManipulation() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSchemasInDataManipulation");
        }

        @Override
        public boolean supportsSchemasInIndexDefinitions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSchemasInIndexDefinitions");
        }

        @Override
        public boolean supportsSchemasInPrivilegeDefinitions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSchemasInPrivilegeDefinitions");
        }

        @Override
        public boolean supportsSchemasInProcedureCalls() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSchemasInProcedureCalls");
        }

        @Override
        public boolean supportsSchemasInTableDefinitions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSchemasInTableDefinitions");
        }

        @Override
        public boolean supportsSelectForUpdate() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSelectForUpdate");
        }

        @Override
        public boolean supportsStatementPooling() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsStatementPooling");
        }

        @Override
        public boolean supportsStoredFunctionsUsingCallSyntax() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsStoredFunctionsUsingCallSyntax");
        }

        @Override
        public boolean supportsStoredProcedures() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsStoredProcedures");
        }

        @Override
        public boolean supportsSubqueriesInComparisons() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSubqueriesInComparisons");
        }

        @Override
        public boolean supportsSubqueriesInExists() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSubqueriesInExists");
        }

        @Override
        public boolean supportsSubqueriesInIns() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSubqueriesInIns");
        }

        @Override
        public boolean supportsSubqueriesInQuantifieds() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsSubqueriesInQuantifieds");
        }

        @Override
        public boolean supportsTableCorrelationNames() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsTableCorrelationNames");
        }

        @Override
        public boolean supportsTransactionIsolationLevel(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsTransactionIsolationLevel");
        }

        @Override
        public boolean supportsTransactions() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsTransactions");
        }

        @Override
        public boolean supportsUnionAll() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsUnionAll");
        }

        @Override
        public boolean supportsUnion() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.supportsUnion");
        }

        @Override
        public <T> T unwrap(java.lang.Class<T> a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.unwrap");
        }

        @Override
        public boolean updatesAreDetected(int a0) throws java.sql.SQLException {
            throw refused("DatabaseMetaData.updatesAreDetected");
        }

        @Override
        public boolean usesLocalFilePerTable() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.usesLocalFilePerTable");
        }

        @Override
        public boolean usesLocalFiles() throws java.sql.SQLException {
            throw refused("DatabaseMetaData.usesLocalFiles");
        }
    }

    abstract static class ArrayBase implements java.sql.Array {

        @Override
        public void free() throws java.sql.SQLException {
            throw refused("Array.free");
        }

        @Override
        public java.lang.Object getArray() throws java.sql.SQLException {
            throw refused("Array.getArray");
        }

        @Override
        public java.lang.Object getArray(java.util.Map<java.lang.String, java.lang.Class<?>> a0) throws java.sql.SQLException {
            throw refused("Array.getArray");
        }

        @Override
        public java.lang.Object getArray(long a0, int a1, java.util.Map<java.lang.String, java.lang.Class<?>> a2) throws java.sql.SQLException {
            throw refused("Array.getArray");
        }

        @Override
        public java.lang.Object getArray(long a0, int a1) throws java.sql.SQLException {
            throw refused("Array.getArray");
        }

        @Override
        public java.lang.String getBaseTypeName() throws java.sql.SQLException {
            throw refused("Array.getBaseTypeName");
        }

        @Override
        public int getBaseType() throws java.sql.SQLException {
            throw refused("Array.getBaseType");
        }

        @Override
        public java.sql.ResultSet getResultSet() throws java.sql.SQLException {
            throw refused("Array.getResultSet");
        }

        @Override
        public java.sql.ResultSet getResultSet(java.util.Map<java.lang.String, java.lang.Class<?>> a0) throws java.sql.SQLException {
            throw refused("Array.getResultSet");
        }

        @Override
        public java.sql.ResultSet getResultSet(long a0, int a1, java.util.Map<java.lang.String, java.lang.Class<?>> a2) throws java.sql.SQLException {
            throw refused("Array.getResultSet");
        }

        @Override
        public java.sql.ResultSet getResultSet(long a0, int a1) throws java.sql.SQLException {
            throw refused("Array.getResultSet");
        }
    }

    abstract static class StructBase implements java.sql.Struct {

        @Override
        public java.lang.Object[] getAttributes() throws java.sql.SQLException {
            throw refused("Struct.getAttributes");
        }

        @Override
        public java.lang.Object[] getAttributes(java.util.Map<java.lang.String, java.lang.Class<?>> a0) throws java.sql.SQLException {
            throw refused("Struct.getAttributes");
        }

        @Override
        public java.lang.String getSQLTypeName() throws java.sql.SQLException {
            throw refused("Struct.getSQLTypeName");
        }
    }

    abstract static class ParameterMetaDataBase implements java.sql.ParameterMetaData {

        @Override
        public java.lang.String getParameterClassName(int a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.getParameterClassName");
        }

        @Override
        public int getParameterCount() throws java.sql.SQLException {
            throw refused("ParameterMetaData.getParameterCount");
        }

        @Override
        public int getParameterMode(int a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.getParameterMode");
        }

        @Override
        public java.lang.String getParameterTypeName(int a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.getParameterTypeName");
        }

        @Override
        public int getParameterType(int a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.getParameterType");
        }

        @Override
        public int getPrecision(int a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.getPrecision");
        }

        @Override
        public int getScale(int a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.getScale");
        }

        @Override
        public int isNullable(int a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.isNullable");
        }

        @Override
        public boolean isSigned(int a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.isSigned");
        }

        @Override
        public boolean isWrapperFor(java.lang.Class<?> a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.isWrapperFor");
        }

        @Override
        public <T> T unwrap(java.lang.Class<T> a0) throws java.sql.SQLException {
            throw refused("ParameterMetaData.unwrap");
        }
    }
}
