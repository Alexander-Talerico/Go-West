import java.io.*;
import java.net.*;
import java.util.*;
import javax.swing.*;
import java.awt.*;

public class Server {

    private static final int PORT = 5000;
    private static final int DISCOVERY_PORT = 5001;
    private static final int MAX_PLAYERS = 4;
    private static final String DISCOVERY_REQUEST = "TILECRAFT_DISCOVER";
    private static final String DISCOVERY_RESPONSE = "TILECRAFT_SERVER:";
    private static final Map<String, Room> rooms = new HashMap<>();
    
    private static ServerSocket serverSocket;
    private static volatile boolean running = true;

    private static void startDiscoveryListener() {
        Thread discoveryThread = new Thread(() -> {
            try (DatagramSocket socket = new DatagramSocket(DISCOVERY_PORT)) {
                socket.setBroadcast(true);
                byte[] buffer = new byte[1024];

                System.out.println("LAN discovery running on UDP port " + DISCOVERY_PORT);

                while (running) {
                    DatagramPacket request = new DatagramPacket(
                        buffer, buffer.length
                    );

                    try {
                        socket.receive(request);
                    } catch (SocketTimeoutException e) {
                        continue;
                    }

                    String message = new String(
                        request.getData(),
                        0,
                        request.getLength()
                    );

                    if (DISCOVERY_REQUEST.equals(message.trim())) {
                        String response = DISCOVERY_RESPONSE + PORT;
                        byte[] responseData = response.getBytes();

                        DatagramPacket reply = new DatagramPacket(
                            responseData,
                            responseData.length,
                            request.getAddress(),
                            request.getPort()
                        );

                        socket.send(reply);
                    }
                }

            } catch (IOException e) {
                if (running) {
                    System.out.println("LAN discovery stopped: " + e.getMessage());
                }
            }
        });

        discoveryThread.setDaemon(true);
        discoveryThread.start();
    }

    private static class Room {
        final java.util.List<PrintWriter> clients = new ArrayList<>();
        boolean started = false;

        synchronized int addClient(PrintWriter out) {
            clients.add(out);
            return clients.size();
        }

        synchronized void broadcastToAll(String message) {
            for (PrintWriter client : clients) {
                client.println(message);
            }
        }

        synchronized void broadcastExcept(String message, PrintWriter sender) {
            for (PrintWriter client : clients) {
                if (client != sender) {
                    client.println(message);
                }
            }
        }
    }

    public static void main(String[] args) {
        Database.initialize();
        SwingUtilities.invokeLater(() -> {
            JFrame frame = new JFrame("Tilecraft Server");
            frame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
            frame.setSize(320, 160);
            frame.setLayout(new BorderLayout(10, 10));

            JLabel statusLabel = new JLabel("Server running on port " + PORT, SwingConstants.CENTER);
            statusLabel.setFont(new Font("SansSerif", Font.BOLD, 13));
            frame.add(statusLabel, BorderLayout.CENTER);

            JButton stopButton = new JButton("Stop Server");
            stopButton.setFont(new Font("SansSerif", Font.BOLD, 14));
            stopButton.setBackground(new Color(190, 40, 40));
            stopButton.setForeground(Color.WHITE);
            stopButton.setFocusPainted(false);

            stopButton.addActionListener(e -> {
                running = false;
                try {
                    if (serverSocket != null && !serverSocket.isClosed()) {
                        serverSocket.close();
                    }
                } catch (IOException ignored) {}
                System.out.println("Server shutting down...");
                System.exit(0);
            });

            JPanel buttonPanel = new JPanel();
            buttonPanel.setBorder(BorderFactory.createEmptyBorder(0, 20, 15, 20));
            buttonPanel.setLayout(new BorderLayout());
            buttonPanel.add(stopButton, BorderLayout.CENTER);
            frame.add(buttonPanel, BorderLayout.SOUTH);

            frame.setLocationRelativeTo(null);
            frame.setVisible(true);
        });

        try {
            serverSocket = new ServerSocket(PORT);
            startDiscoveryListener();

            System.out.println("Server running on port " + PORT);
            System.out.println("Waiting for players...");

            while (running) {
                try {
                    Socket socket = serverSocket.accept();
                    System.out.println("Player connected!");

                    new Thread(() -> handleClient(socket)).start();
                } catch (IOException e) {
                    if (!running) break;
                }
            }

        } catch (IOException e) {
            e.printStackTrace();
        }
    }
private static void savePlayerStats(
        String username,
        double points,
        int tilesPlaced) {

    try {
        PlayerStats current = Database.login(username);

        Database.updateStats(
            username,
            current.getTotalPoints() + points,
            current.getTilesPlaced() + tilesPlaced,
            current.getGamesPlayed() + 1
        );

        System.out.println(
            "Statistics saved for " + username
        );

    } catch (Exception e) {
        System.out.println(
            "Could not save statistics for " + username
        );
        e.printStackTrace();
    }
}
    private static void handleClient(Socket socket) {
        Room currentRoom = null;
        PrintWriter out = null;

        try {
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream()));

            out = new PrintWriter(
                socket.getOutputStream(), true);

            out.println("LOGIN");

String loginRequest = in.readLine();

if (loginRequest == null ||
    !loginRequest.startsWith("LOGIN:")) {

    out.println("ERROR:Invalid login request.");
    return;
}

String username = loginRequest.substring(6).trim();
PlayerStats player;

try {
    player = Database.login(username);

} catch (IllegalArgumentException e) {
    out.println("ERROR:" + e.getMessage());
    return;

} catch (Exception e) {
     System.out.println("PLAYER LOGIN FAILED!");
    e.printStackTrace();

    out.println("ERROR:" + e.getMessage());
    return;
}

out.println("WELCOME:" + player.getUsername()
+ "|"+ player.getTotalPoints()+"|"+player.getTilesPlaced()+"|"+player.getGamesPlayed()
);

System.out.println(
    player.getUsername() + " logged into Tilecraft."
);

String action = in.readLine();

if (action == null) {
    return;
}

            if (action.equals("CREATE")) {
                String code = generateRoomCode();
                currentRoom = new Room();
                currentRoom.addClient(out);

                synchronized (rooms) {
                    rooms.put(code, currentRoom);
                }

                out.println("ROOM:" + code);
                System.out.println("Room created: " + code + " (1/" + MAX_PLAYERS + " players)");

            } else if (action.equals("JOIN")) {
                out.println("CODE");

                String code = in.readLine();
                if (code == null) {
                    return;
                }

                int newCount = 0;
                synchronized (rooms) {
                    Room room = rooms.get(code.trim().toUpperCase());
                    if (room != null && !room.started && room.clients.size() < MAX_PLAYERS) {
                        currentRoom = room;
                        newCount = currentRoom.addClient(out);
                    }
                }

                if (currentRoom == null) {
                    out.println("ERROR:Room not found, already started, or full (max 4 players).");
                    return;
                }

                out.println("JOINED:" + newCount);
                currentRoom.broadcastToAll("PLAYER_JOINED:" + newCount);

                System.out.println("Player " + newCount + " joined room: " + code);
            } else {
                return;
            }

            String line;
            while ((line = in.readLine()) != null) {
                if (line.equals("HOST_START")) {
                    synchronized (currentRoom) {
                        if (!currentRoom.started) {
                            currentRoom.started = true;
                            int totalPlayers = currentRoom.clients.size();
                            currentRoom.broadcastToAll("START:" + totalPlayers);
                            System.out.println("Game started with " + totalPlayers + " player(s)!");
                        }
                    }
                } else if (line.startsWith("SAVE_STATS:")) {

            String[] stats = line.substring(11).split("\\|");

            if (stats.length == 3) {
                try {
                    double points = Double.parseDouble(stats[0]);
                    int tilesPlaced = Integer.parseInt(stats[1]);
                    int gamesPlayed = Integer.parseInt(stats[2]);
                    Database.addGameStats(
                        player.getUsername(),
                        points,
                        tilesPlaced,
                        gamesPlayed
                    );

                    out.println("STATS_SAVED");
                    System.out.println("Stats saved for " + player.getUsername());

                } catch (Exception e) {
                out.println("ERROR:Could not save statistics.");
                e.printStackTrace();
                }
            }
        }else {
                    currentRoom.broadcastExcept(line, out);
                }
            }
        } catch (Exception e) {
            System.out.println("Player disconnected.");
        } finally {
            if (currentRoom != null && out != null) {
                synchronized (currentRoom) {
                    currentRoom.clients.remove(out);
                }
            }
            try {
                socket.close();
            } catch (IOException ignored) {
            }
        }
    }

    private static String generateRoomCode() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder code = new StringBuilder();
        Random random = new Random();

        synchronized (rooms) {
            do {
                code.setLength(0);
                for (int i = 0; i < 6; i++) {
                    code.append(chars.charAt(
                        random.nextInt(chars.length())));
                }
            } while (rooms.containsKey(code.toString()));
        }

        return code.toString();
    }
}