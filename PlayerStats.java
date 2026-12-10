public class PlayerStats {
    private final String username;
    private final double totalPoints;
    private final int tilesPlaced;
    private final int gamesPlayed;

    public PlayerStats(String username, double totalPoints,
    int tilesPlaced, int gamesPlayed) {
        this.username = username;
        this.totalPoints = totalPoints;
        this.tilesPlaced = tilesPlaced;
        this.gamesPlayed = gamesPlayed;
    }
    public String getUsername() {
        return username;
    }

    public double getTotalPoints() {
        return totalPoints;
    }

    public int getTilesPlaced() {
        return tilesPlaced;
    }

    public int getGamesPlayed() {
        return gamesPlayed;
    }
}
