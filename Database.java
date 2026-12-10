
import java.sql.*;

public class Database {

static {
        try {
            Class.forName("org.sqlite.JDBC");
            System.out.println("SQLite JDBC driver loaded!");
        } catch (ClassNotFoundException e) {
            System.out.println("SQLite JDBC driver NOT FOUND!");
            e.printStackTrace();
        }
    }
    public static Connection getConnection() throws SQLException {
        return DriverManager.getConnection("jdbc:sqlite:tilecraft.db");
    }

    public static void initialize() {
          String sql = """
        CREATE TABLE IF NOT EXISTS players (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            username TEXT NOT NULL UNIQUE,
            total_points REAL DEFAULT 0,
            tiles_placed INT DEFAULT 0,
            games_played INT DEFAULT 0
        )
        """;

    try {
        Connection connection = getConnection();

        try {
            Statement statement = connection.createStatement();

            try {
                statement.executeUpdate(sql);
                System.out.println(
                    "Tilecraft database connected successfully!"
                );

            } finally {
                statement.close();
            }

        } finally {
            connection.close();
        }

    } catch (SQLException e) {
        System.out.println("Database connection failed!");
        System.out.println("Error: " + e.getMessage());
        e.printStackTrace();
    }
    }
    public static PlayerStats login(String username) throws SQLException {

        if (username == null ||
            !username.matches("[a-zA-Z0-9_]{3,20}")) {

            throw new IllegalArgumentException(
                "Username must be 3-20 characters."
            );
        }
        String insertSQL = """
            INSERT OR IGNORE INTO players (username)
            VALUES (?)
            """;
        try (Connection connection = getConnection();
             PreparedStatement insert =
                 connection.prepareStatement(insertSQL)) {
            insert.setString(1, username);
            insert.executeUpdate();
            String selectSQL = """
                SELECT username, total_points, tiles_placed, games_played
                FROM players
                WHERE username = ?
                """;
            try (PreparedStatement select =
                     connection.prepareStatement(selectSQL)) {

                select.setString(1, username);

                try (ResultSet rs = select.executeQuery()) {

                    if (rs.next()) {
                        return new PlayerStats(
                            rs.getString("username"),
                            rs.getDouble("total_points"),
                            rs.getInt("tiles_placed"),
                            rs.getInt("games_played")
                        );
                    }
                }
            }
        }
        throw new SQLException("Could not load player.");
    }
    public static void updateStats(
            String username,
            double points,
            int tilesPlaced,
            int gamesPlayed) throws SQLException {

        String sql = """
            UPDATE players
            SET total_points = ?,
                tiles_placed = ?,
                games_played = ?
            WHERE username = ?
            """;
        try (Connection connection = getConnection();
             PreparedStatement statement =
                 connection.prepareStatement(sql)) {

            statement.setDouble(1, points);
            statement.setInt(2, tilesPlaced);
            statement.setInt(3, gamesPlayed);
            statement.setString(4, username);

            int updated = statement.executeUpdate();

            if (updated == 0) {
                throw new SQLException("Player not found.");
            }
        }
    }
    public static void addGameStats(
        String username,
        double points,
        int tilesPlaced,
        int gamesPlayed) throws SQLException {

    String sql = """
        UPDATE players
        SET total_points = total_points + ?,
            tiles_placed = tiles_placed + ?,
            games_played = games_played + ?
        WHERE username = ?
        """;

    try (Connection connection = getConnection();
         PreparedStatement statement =
             connection.prepareStatement(sql)) {

        statement.setDouble(1, points);
        statement.setInt(2, tilesPlaced);
        statement.setInt(3, gamesPlayed);
        statement.setString(4, username);

        int updated = statement.executeUpdate();

        if (updated == 0) {
            throw new SQLException("Player not found.");
        }
    }
}
}
