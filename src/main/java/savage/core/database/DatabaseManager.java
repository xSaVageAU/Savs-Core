package savage.core.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import savage.core.config.ServerConfig;
import savage.core.SavsCore;

import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public class DatabaseManager {
    private final ServerConfig config;
    private HikariDataSource dataSource;

    public DatabaseManager(ServerConfig config) {
        this.config = config;
    }

    public void connect() {
        if (dataSource != null && !dataSource.isClosed()) {
            return;
        }

        HikariConfig hikariConfig = new HikariConfig();
        hikariConfig.setJdbcUrl(config.database.getJdbcUrl());
        hikariConfig.setUsername(config.database.username);
        hikariConfig.setPassword(config.database.password);
        hikariConfig.setDriverClassName("org.mariadb.jdbc.Driver");
        hikariConfig.setPoolName(config.database.pool_name);
        hikariConfig.setMaximumPoolSize(config.database.maximum_pool_size);

        // Standard MariaDB/MySQL optimizations
        hikariConfig.addDataSourceProperty("cachePrepStmts", "true");
        hikariConfig.addDataSourceProperty("prepStmtCacheSize", "250");
        hikariConfig.addDataSourceProperty("prepStmtCacheSqlLimit", "2048");
        hikariConfig.addDataSourceProperty("useServerPrepStmts", "true");
        // Fail fast if the server is not reachable
        hikariConfig.setInitializationFailTimeout(1000);

        try {
            this.dataSource = new HikariDataSource(hikariConfig);
            SavsCore.LOGGER.info("Successfully connected to Database: {}", config.database.host);
            runMigrations();
        } catch (Exception e) {
            String msg = e.getMessage();
            if (msg != null && (msg.contains("GSS-API") || msg.contains("timeout") || msg.contains("refused"))) {
                SavsCore.LOGGER.warn("Database server not found at {}:{}. Infrastructure will retry once available.", 
                        config.database.host, config.database.port);
            } else {
                SavsCore.LOGGER.error("Failed to connect to Database: {}", msg != null ? msg : e.getClass().getSimpleName());
                e.printStackTrace();
            }
        }
    }

    private void runMigrations() {
        SavsCore.LOGGER.info("Running sequential SQL migrations...");

        try (Connection conn = getConnection(); Statement stmt = conn.createStatement()) {
            // Create the migration tracking table if it doesn't exist
            stmt.execute("""
                CREATE TABLE IF NOT EXISTS savs_migrations (
                    version VARCHAR(16) PRIMARY KEY,
                    applied_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);

            // Discover migration files from resources
            List<String> migrationFiles = discoverMigrations();
            if (migrationFiles.isEmpty()) {
                SavsCore.LOGGER.info("No migration files found.");
                return;
            }

            for (String filename : migrationFiles) {
                String version = filename.split("__")[0]; // e.g. "V001"

                // Check if already applied
                try (PreparedStatement check = conn.prepareStatement(
                        "SELECT version FROM savs_migrations WHERE version = ?")) {
                    check.setString(1, version);
                    try (ResultSet rs = check.executeQuery()) {
                        if (rs.next()) {
                            continue; // Already applied
                        }
                    }
                }

                // Read and execute the migration SQL
                String sql = readMigrationFile(filename);
                if (sql == null || sql.isBlank()) {
                    SavsCore.LOGGER.warn("Skipping empty migration: {}", filename);
                    continue;
                }

                stmt.execute(sql);

                // Record the migration as applied
                try (PreparedStatement insert = conn.prepareStatement(
                        "INSERT INTO savs_migrations (version) VALUES (?)")) {
                    insert.setString(1, version);
                    insert.executeUpdate();
                }

                SavsCore.LOGGER.info("Applied migration: {}", filename);
            }

            SavsCore.LOGGER.info("All migrations up to date.");
        } catch (SQLException e) {
            SavsCore.LOGGER.error("Migration failed: {}", e.getMessage());
        }
    }

    /**
     * Discovers migration files from the resources/migrations directory.
     * Files must match the pattern V###__description.sql
     */
    private List<String> discoverMigrations() {
        List<String> files = new ArrayList<>();
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("migrations");
             BufferedReader reader = is != null ? new BufferedReader(new InputStreamReader(is)) : null) {
            if (reader == null) {
                return files;
            }
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.endsWith(".sql") && line.startsWith("V")) {
                    files.add(line);
                }
            }
        } catch (Exception e) {
            SavsCore.LOGGER.warn("Could not scan migrations directory: {}", e.getMessage());
        }
        files.sort(Comparator.naturalOrder());
        return files;
    }

    private String readMigrationFile(String filename) {
        try (InputStream is = getClass().getClassLoader().getResourceAsStream("migrations/" + filename)) {
            if (is == null) return null;
            return new String(is.readAllBytes());
        } catch (Exception e) {
            SavsCore.LOGGER.error("Failed to read migration file {}: {}", filename, e.getMessage());
            return null;
        }
    }

    /**
     * @return A connection from the pool. Standard JDBC Connection.
     * @throws SQLException if a connection cannot be obtained.
     */
    public Connection getConnection() throws SQLException {
        if (dataSource == null || dataSource.isClosed()) {
            throw new SQLException("Database connection pool is not available. Has it been initialized/shut down?");
        }
        return dataSource.getConnection();
    }

    public boolean isConnected() {
        return dataSource != null && !dataSource.isClosed();
    }

    public void disconnect() {
        if (dataSource != null && !dataSource.isClosed()) {
            dataSource.close();
            SavsCore.LOGGER.info("Database connection closed.");
        }
    }
}
