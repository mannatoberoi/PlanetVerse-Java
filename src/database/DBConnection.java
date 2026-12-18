package database;

import java.nio.file.*;
import java.sql.*;
import java.util.*;

public final class DBConnection implements AutoCloseable {
    private final Connection db;

    private DBConnection(Connection db) {
        this.db = db;
    }

    public static DBConnection open() throws SQLException {
        String url = System.getenv().getOrDefault("Z1_DB_URL",
                "jdbc:mysql://localhost:3306/planetverse_z1?createDatabaseIfNotExist=true");
        Connection c = DriverManager.getConnection(url, System.getenv("DB_USER"), System.getenv("DB_PASSWORD"));
        c.setTransactionIsolation(Connection.TRANSACTION_READ_COMMITTED);
        return new DBConnection(c);
    }

    public void setup() throws Exception {
        try (Statement st = db.createStatement()) {
            for (String sql : Files.readString(Path.of("z1.sql")).split(";"))
                if (!sql.isBlank()) st.execute(sql);
        }
    }

    public void close() throws SQLException { db.close(); }

    public interface Work<T> { T run() throws SQLException; }
    public <T> T transaction(Work<T> work) throws SQLException {
        db.setAutoCommit(false);
        try {
            T result = work.run();
            db.commit();
            return result;
        } catch (SQLException | RuntimeException ex) {
            db.rollback();
            throw ex;
        } finally {
            db.setAutoCommit(true);
        }
    }

    public PreparedStatement prepare(String sql, Object... args) throws SQLException {
        PreparedStatement p = db.prepareStatement(sql);
        for (int i=0; i<args.length; i++) p.setObject(i+1,args[i]);
        return p;
    }

    public int update(String sql, Object... args) throws SQLException {
        try (PreparedStatement p = prepare(sql,args)) { return p.executeUpdate(); }
    }

    public List<String> rows(String sql, Object... args) throws SQLException {
        List<String> result = new ArrayList<>();
        try (PreparedStatement p = prepare(sql,args); ResultSet r = p.executeQuery()) {
            int n = r.getMetaData().getColumnCount();
            while (r.next()) {
                StringJoiner row = new StringJoiner(" | ");
                for (int i=1;i<=n;i++) row.add(Objects.toString(r.getString(i),"-"));
                result.add(row.toString());
            }
        }
        return result;
    }

    public String first(String sql, Object... args) throws SQLException {
        List<String> found = rows(sql,args);
        return found.isEmpty() ? "" : found.get(0);
    }

    public int number(String sql, Object... args) throws SQLException {
        return Integer.parseInt(first(sql,args));
    }

}
