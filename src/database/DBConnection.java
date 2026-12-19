package database;

import java.sql.*;
import java.util.*;

public final class DBConnection {
    private final Connection db;
    private final String url;

    private DBConnection(Connection db, String url) {
        this.db = db;
        this.url = url;
    }

    public static DBConnection open() throws SQLException {
        String url = "jdbc:mysql://localhost:3306/planetverse_z1";
        return open(url);
    }

    // Workers must use the same database as the logged-in user.
    public DBConnection openWorker() throws SQLException {
        return open(url);
    }

    public static DBConnection open(String url) throws SQLException {
        Connection c = DriverManager.getConnection(url, System.getenv("DB_USER"), System.getenv("DB_PASSWORD"));
        try {
            c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
            return new DBConnection(c, url);
        } catch (SQLException e) {
            c.close();
            throw e;
        }
    }

    public void close() throws SQLException { db.close(); }

    public void begin() throws SQLException {
        db.setAutoCommit(false);
    }

    public void commit() throws SQLException {
        db.commit();
        db.setAutoCommit(true);
    }

    public void rollback() throws SQLException {
        db.rollback();
        db.setAutoCommit(true);
    }

    public PreparedStatement prepare(String sql) throws SQLException {
        return db.prepareStatement(sql);
    }

    private void bindValues(PreparedStatement statement, Object[] values) throws SQLException {
        for (int i = 0; i < values.length; i++) {
            // JDBC counts placeholders from 1, Java counts array positions from 0.
            statement.setObject(i + 1, values[i]);
        }
    }

    public int update(String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = prepare(sql)) {
            bindValues(statement, values);
            return statement.executeUpdate();
        }
    }

    public List<String> rows(String sql, Object... values) throws SQLException {
        List<String> result = new ArrayList<>();
        try (PreparedStatement statement = prepare(sql)) {
            bindValues(statement, values);
            try (ResultSet records = statement.executeQuery()) {
                int columns = records.getMetaData().getColumnCount();
                while (records.next()) {
                    result.add(formatRow(records, columns));
                }
            }
        }
        return result;
    }

    private String formatRow(ResultSet records, int columns) throws SQLException {
        StringJoiner row = new StringJoiner(" | ");
        for (int column = 1; column <= columns; column++) {
            String value = records.getString(column);
            if (value == null) {
                value = "-";
            }
            row.add(value);
        }
        return row.toString();
    }

    public String firstRow(String sql, Object... values) throws SQLException {
        try (PreparedStatement statement = prepare(sql)) {
            bindValues(statement, values);
            try (ResultSet records = statement.executeQuery()) {
                if (!records.next()) {
                    return "";
                }
                return formatRow(records, records.getMetaData().getColumnCount());
            }
        }
    }

    public int number(String sql, Object... values) throws SQLException {
        String value = firstRow(sql, values);
        return Integer.parseInt(value);
    }
}
