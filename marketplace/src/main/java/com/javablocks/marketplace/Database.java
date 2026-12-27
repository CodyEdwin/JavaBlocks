package com.javablocks.marketplace;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.List;

/**
 * Embedded H2 database access layer and schema bootstrap. Services obtain short-lived connections
 * from the DriverManager pool and wrap multi-step operations in {@link #inTransaction}.
 */
public final class Database implements AutoCloseable {
    @FunctionalInterface
    public interface RowMapper<T> {
        T map(ResultSet rs) throws SQLException;
    }

    @FunctionalInterface
    public interface SqlFunction<T> {
        T apply(Connection connection) throws SQLException;
    }

    private static final String[] SCHEMA = {
            """
            CREATE TABLE IF NOT EXISTS users (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              username VARCHAR(64) NOT NULL UNIQUE,
              display_name VARCHAR(80) NOT NULL,
              password_hash VARCHAR(256) NOT NULL,
              password_salt VARCHAR(128) NOT NULL,
              role VARCHAR(32) NOT NULL,
              created_at BIGINT NOT NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS sessions (
              token VARCHAR(128) PRIMARY KEY,
              user_id BIGINT NOT NULL,
              created_at BIGINT NOT NULL,
              expires_at BIGINT NOT NULL,
              FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS wallets (
              user_id BIGINT PRIMARY KEY,
              balance INT NOT NULL,
              updated_at BIGINT NOT NULL,
              FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS wallet_transactions (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              user_id BIGINT NOT NULL,
              amount INT NOT NULL,
              reason VARCHAR(80) NOT NULL,
              reference VARCHAR(160),
              created_at BIGINT NOT NULL,
              FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS listings (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              creator_id BIGINT NOT NULL,
              title VARCHAR(120) NOT NULL,
              description VARCHAR(4000) NOT NULL,
              category VARCHAR(64) NOT NULL,
              asset_type VARCHAR(32) NOT NULL,
              price INT NOT NULL,
              status VARCHAR(24) NOT NULL,
              rating_sum BIGINT NOT NULL DEFAULT 0,
              rating_count INT NOT NULL DEFAULT 0,
              downloads BIGINT NOT NULL DEFAULT 0,
              tags VARCHAR(512) NOT NULL DEFAULT '',
              created_at BIGINT NOT NULL,
              FOREIGN KEY (creator_id) REFERENCES users(id)
            )""",
            """
            CREATE TABLE IF NOT EXISTS purchases (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              listing_id BIGINT NOT NULL,
              buyer_id BIGINT NOT NULL,
              price INT NOT NULL,
              creator_share INT NOT NULL,
              platform_share INT NOT NULL,
              created_at BIGINT NOT NULL,
              UNIQUE (listing_id, buyer_id),
              FOREIGN KEY (listing_id) REFERENCES listings(id),
              FOREIGN KEY (buyer_id) REFERENCES users(id)
            )""",
            """
            CREATE TABLE IF NOT EXISTS ratings (
              listing_id BIGINT NOT NULL,
              user_id BIGINT NOT NULL,
              rating INT NOT NULL,
              review VARCHAR(1000) NOT NULL DEFAULT '',
              created_at BIGINT NOT NULL,
              PRIMARY KEY (listing_id, user_id),
              FOREIGN KEY (listing_id) REFERENCES listings(id) ON DELETE CASCADE,
              FOREIGN KEY (user_id) REFERENCES users(id) ON DELETE CASCADE
            )""",
            """
            CREATE TABLE IF NOT EXISTS moderation_queue (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              content_type VARCHAR(32) NOT NULL,
              content_id BIGINT NOT NULL,
              reporter_id BIGINT NOT NULL,
              reason VARCHAR(1000) NOT NULL,
              status VARCHAR(32) NOT NULL,
              created_at BIGINT NOT NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS content_fingerprints (
              hash VARCHAR(64) PRIMARY KEY,
              listing_id BIGINT NOT NULL,
              created_at BIGINT NOT NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS cloud_saves (
              player_id BIGINT NOT NULL,
              slot VARCHAR(64) NOT NULL,
              payload VARCHAR(4000000) NOT NULL,
              version INT NOT NULL,
              updated_at BIGINT NOT NULL,
              PRIMARY KEY (player_id, slot)
            )""",
            """
            CREATE TABLE IF NOT EXISTS friend_requests (
              from_user BIGINT NOT NULL,
              to_user BIGINT NOT NULL,
              status VARCHAR(16) NOT NULL,
              created_at BIGINT NOT NULL,
              PRIMARY KEY (from_user, to_user)
            )""",
            """
            CREATE TABLE IF NOT EXISTS friendships (
              user_a BIGINT NOT NULL,
              user_b BIGINT NOT NULL,
              created_at BIGINT NOT NULL,
              PRIMARY KEY (user_a, user_b)
            )""",
            """
            CREATE TABLE IF NOT EXISTS blocked_users (
              user_id BIGINT NOT NULL,
              blocked_id BIGINT NOT NULL,
              created_at BIGINT NOT NULL,
              PRIMARY KEY (user_id, blocked_id)
            )""",
            """
            CREATE TABLE IF NOT EXISTS social_messages (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              sender_id BIGINT NOT NULL,
              recipient_id BIGINT NOT NULL,
              body VARCHAR(500) NOT NULL,
              created_at BIGINT NOT NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS parties (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              leader_id BIGINT NOT NULL,
              created_at BIGINT NOT NULL
            )""",
            """
            CREATE TABLE IF NOT EXISTS party_members (
              party_id BIGINT NOT NULL,
              user_id BIGINT NOT NULL,
              joined_at BIGINT NOT NULL,
              PRIMARY KEY (party_id, user_id)
            )""",
            """
            CREATE TABLE IF NOT EXISTS analytics_events (
              id BIGINT AUTO_INCREMENT PRIMARY KEY,
              game_id BIGINT NOT NULL,
              player_id BIGINT NOT NULL,
              event_type VARCHAR(64) NOT NULL,
              payload VARCHAR(2000) NOT NULL DEFAULT '',
              created_at BIGINT NOT NULL
            )"""
    };

    private final String jdbcUrl;
    private final String user;
    private final String password;
    private boolean migrated;

    public Database(String jdbcUrl, String user, String password) {
        if (jdbcUrl == null || jdbcUrl.isBlank()) throw new IllegalArgumentException("jdbcUrl required");
        this.jdbcUrl = jdbcUrl;
        this.user = user == null ? "sa" : user;
        this.password = password == null ? "" : password;
    }

    public static Database inMemory(String name) {
        if (name == null || !name.matches("[A-Za-z0-9_]+")) throw new IllegalArgumentException("invalid in-memory database name");
        return new Database("jdbc:h2:mem:" + name + ";DB_CLOSE_DELAY=-1", "sa", "");
    }

    public static Database file(String path) {
        return new Database("jdbc:h2:file:" + path + ";AUTO_SERVER=FALSE", "sa", "");
    }

    public synchronized Database migrate() {
        if (migrated) return this;
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            for (String ddl : SCHEMA) statement.execute(ddl);
            migrated = true;
            return this;
        } catch (SQLException e) {
            throw new IllegalStateException("Database migration failed", e);
        }
    }

    public Connection open() throws SQLException {
        return DriverManager.getConnection(jdbcUrl, user, password);
    }

    public int update(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            return statement.executeUpdate();
        }
    }

    public int update(String sql, Object... params) {
        try (Connection connection = open()) {
            return update(connection, sql, params);
        } catch (SQLException e) {
            throw new IllegalStateException("Database update failed", e);
        }
    }

    public long insert(Connection connection, String sql, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS)) {
            bind(statement, params);
            statement.executeUpdate();
            try (ResultSet keys = statement.getGeneratedKeys()) {
                if (!keys.next()) throw new SQLException("No generated key returned");
                return keys.getLong(1);
            }
        }
    }

    public <T> T queryOne(Connection connection, String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            try (ResultSet rs = statement.executeQuery()) {
                return rs.next() ? mapper.map(rs) : null;
            }
        }
    }

    public <T> T queryOne(String sql, RowMapper<T> mapper, Object... params) {
        try (Connection connection = open()) {
            return queryOne(connection, sql, mapper, params);
        } catch (SQLException e) {
            throw new IllegalStateException("Database query failed", e);
        }
    }

    public <T> List<T> query(Connection connection, String sql, RowMapper<T> mapper, Object... params) throws SQLException {
        List<T> results = new ArrayList<>();
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            bind(statement, params);
            try (ResultSet rs = statement.executeQuery()) {
                while (rs.next()) results.add(mapper.map(rs));
            }
        }
        return results;
    }

    public <T> List<T> query(String sql, RowMapper<T> mapper, Object... params) {
        try (Connection connection = open()) {
            return query(connection, sql, mapper, params);
        } catch (SQLException e) {
            throw new IllegalStateException("Database query failed", e);
        }
    }

    public <T> T inTransaction(SqlFunction<T> work) {
        try (Connection connection = open()) {
            connection.setAutoCommit(false);
            try {
                T result = work.apply(connection);
                connection.commit();
                return result;
            } catch (SQLException | RuntimeException e) {
                try {
                    connection.rollback();
                } catch (SQLException ignored) {
                }
                throw e;
            }
        } catch (SQLException e) {
            throw new IllegalStateException("Database transaction failed", e);
        }
    }

    public static void bind(PreparedStatement statement, Object... params) throws SQLException {
        for (int i = 0; i < params.length; i++) statement.setObject(i + 1, params[i]);
    }

    /** Closes and drops an in-memory database. */
    @Override
    public void close() {
        try (Connection connection = open(); Statement statement = connection.createStatement()) {
            if (jdbcUrl.contains("mem:")) statement.execute("SHUTDOWN");
        } catch (SQLException ignored) {
        }
    }
}
