package com.javablocks.marketplace;

import java.security.SecureRandom;
import java.sql.Connection;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.Base64;

/**
 * Account registration, PBKDF2 login, bearer session tokens, role checks and bootstrap admin
 * creation backed by H2. Session tokens expire after 24 hours.
 */
public final class AuthService {
    public static final long SESSION_TTL_MILLIS = 24L * 60L * 60L * 1000L;
    public static final String ROLE_PLAYER = "PLAYER";
    public static final String ROLE_CREATOR = "CREATOR";
    public static final String ROLE_MODERATOR = "MODERATOR";
    public static final String ROLE_ADMIN = "ADMIN";

    private final Database db;
    private final PasswordHasher hasher;
    private final SecureRandom random = new SecureRandom();

    public AuthService(Database db, PasswordHasher hasher) {
        if (db == null || hasher == null) throw new IllegalArgumentException("db and hasher required");
        this.db = db.migrate();
        this.hasher = hasher;
    }

    public AuthService(Database db) {
        this(db, new PasswordHasher());
    }

    public AuthResult register(String username, String password, String displayName) {
        return register(username, password, displayName, ROLE_PLAYER, System.currentTimeMillis());
    }

    public AuthResult register(String username, String password, String displayName, String role, long nowMillis) {
        validateUsername(username);
        validatePassword(password);
        if (role == null || role.isBlank()) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "role required");
        String name = displayName == null || displayName.isBlank() ? username : displayName.trim();
        if (name.length() > 60) throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "displayName too long");
        String salt = hasher.newSalt();
        String hash = hasher.hash(password, salt);
        try {
            long userId = db.inTransaction(connection -> {
                if (db.queryOne(connection, "SELECT id FROM users WHERE LOWER(username) = LOWER(?)", rs -> rs.getLong(1), username) != null) {
                    throw new MarketplaceException(MarketplaceException.Code.CONFLICT, "Username already taken");
                }
                long id = db.insert(connection, "INSERT INTO users(username, display_name, password_hash, password_salt, role, created_at) VALUES (?,?,?,?,?,?)",
                        username, name, hash, salt, role, nowMillis);
                db.update(connection, "INSERT INTO wallets(user_id, balance, updated_at) VALUES (?,?,?)",
                        id, EconomyService.SIGNUP_BONUS, nowMillis);
                db.update(connection, "INSERT INTO wallet_transactions(user_id, amount, reason, reference, created_at) VALUES (?,?,?,?,?)",
                        id, EconomyService.SIGNUP_BONUS, "signup_bonus", "welcome", nowMillis);
                return id;
            });
            User user = requireUser(userId);
            return issueSession(user, nowMillis);
        } catch (MarketplaceException e) {
            throw e;
        } catch (RuntimeException e) {
            if (e.getCause() instanceof SQLException sql && "23505".equals(sql.getSQLState())) {
                throw new MarketplaceException(MarketplaceException.Code.CONFLICT, "Username already taken", e);
            }
            throw e;
        }
    }

    /** Creates the first administrator only when no admin exists (safe local bootstrap). */
    public AuthResult registerBootstrapAdmin(String username, String password, String displayName) {
        User existing = db.queryOne("SELECT id, username, display_name, role, created_at FROM users WHERE role = 'ADMIN' LIMIT 1", AuthService::mapUser);
        if (existing != null) throw new MarketplaceException(MarketplaceException.Code.CONFLICT, "An admin already exists");
        return register(username, password, displayName, ROLE_ADMIN, System.currentTimeMillis());
    }

    public AuthResult login(String username, String password) {
        return login(username, password, System.currentTimeMillis());
    }

    public AuthResult login(String username, String password, long nowMillis) {
        if (username == null || password == null) throw new MarketplaceException(MarketplaceException.Code.UNAUTHORIZED, "Invalid username or password");
        String[] credentials = db.queryOne("SELECT id, password_hash, password_salt FROM users WHERE LOWER(username) = LOWER(?)",
                rs -> new String[]{String.valueOf(rs.getLong(1)), rs.getString(2), rs.getString(3)}, username);
        if (credentials == null || !hasher.verify(password, credentials[2], credentials[1])) {
            throw new MarketplaceException(MarketplaceException.Code.UNAUTHORIZED, "Invalid username or password");
        }
        User user = requireUser(Long.parseLong(credentials[0]));
        return issueSession(user, nowMillis);
    }

    private AuthResult issueSession(User user, long nowMillis) {
        byte[] bytes = new byte[32];
        random.nextBytes(bytes);
        String token = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
        long expires = nowMillis + SESSION_TTL_MILLIS;
        db.update("INSERT INTO sessions(token, user_id, created_at, expires_at) VALUES (?,?,?,?)", token, user.id(), nowMillis, expires);
        return new AuthResult(token, user, expires);
    }

    public User authenticate(String token) {
        return authenticate(token, System.currentTimeMillis());
    }

    public User authenticate(String token, long nowMillis) {
        if (token == null || token.isBlank()) throw new MarketplaceException(MarketplaceException.Code.UNAUTHORIZED, "Missing session token");
        User user = db.queryOne("""
                SELECT u.id, u.username, u.display_name, u.role, u.created_at, s.expires_at
                FROM sessions s JOIN users u ON u.id = s.user_id WHERE s.token = ?
                """, rs -> {
            if (rs.getLong(6) <= nowMillis) return null;
            return mapUser(rs);
        }, token);
        if (user == null) throw new MarketplaceException(MarketplaceException.Code.UNAUTHORIZED, "Invalid or expired session");
        return user;
    }

    public User requireRole(String token, String... roles) {
        User user = authenticate(token);
        if (!user.hasRole(roles)) throw new MarketplaceException(MarketplaceException.Code.FORBIDDEN, "Insufficient role");
        return user;
    }

    public void logout(String token) {
        if (token == null) return;
        db.update("DELETE FROM sessions WHERE token = ?", token);
    }

    public int revokeExpiredSessions(long nowMillis) {
        return db.update("DELETE FROM sessions WHERE expires_at <= ?", nowMillis);
    }

    public User findById(long userId) {
        return db.queryOne("SELECT id, username, display_name, role, created_at FROM users WHERE id = ?", AuthService::mapUser, userId);
    }

    public User requireUser(long userId) {
        User user = findById(userId);
        if (user == null) throw new MarketplaceException(MarketplaceException.Code.NOT_FOUND, "User not found: " + userId);
        return user;
    }

    public User findByUsername(String username) {
        return db.queryOne("SELECT id, username, display_name, role, created_at FROM users WHERE LOWER(username) = LOWER(?)",
                AuthService::mapUser, username);
    }

    public static void validateUsername(String username) {
        if (username == null || !username.matches("[A-Za-z0-9_]{3,24}")) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION,
                    "Username must be 3-24 letters, digits or underscore");
        }
    }

    public static void validatePassword(String password) {
        if (password == null || password.length() < 8 || password.length() > 128) {
            throw new MarketplaceException(MarketplaceException.Code.VALIDATION, "Password must be 8-128 characters");
        }
    }

    private static User mapUser(ResultSet rs) throws SQLException {
        return new User(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getLong(5));
    }
}
