import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.swing.*;
import java.awt.*;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;

import tilecraft.Tilecraft;
import tilecraft.TileGenerator;

public class Client {

    private static final int PORT = 5000;
    private static final int DISCOVERY_PORT = 5001;
    private static final String DISCOVERY_REQUEST = "TILECRAFT_DISCOVER";
    private static final String DISCOVERY_RESPONSE = "TILECRAFT_SERVER:";

    private static Socket connectToServer() throws IOException {
        try {
            Socket socket = new Socket();
            socket.connect(new InetSocketAddress("127.0.0.1", PORT), 1000);
            System.out.println("Connected to local server.");
            return socket;
        } catch (IOException ignored) {}

        System.out.println("Searching for Tilecraft servers...");

        try (DatagramSocket discoverySocket = new DatagramSocket()) {
            discoverySocket.setBroadcast(true);
            discoverySocket.setSoTimeout(4000);

            byte[] requestData = DISCOVERY_REQUEST.getBytes(StandardCharsets.UTF_8);
            DatagramPacket request = new DatagramPacket(
                requestData,
                requestData.length,
                InetAddress.getByName("255.255.255.255"),
                DISCOVERY_PORT
            );

            discoverySocket.send(request);
            byte[] responseBuffer = new byte[1024];

            while (true) {
                DatagramPacket response = new DatagramPacket(responseBuffer, responseBuffer.length);
                discoverySocket.receive(response);

                String message = new String(
                    response.getData(),
                    0,
                    response.getLength(),
                    StandardCharsets.UTF_8
                ).trim();

                if (message.startsWith(DISCOVERY_RESPONSE)) {
                    int serverPort = Integer.parseInt(
                        message.substring(DISCOVERY_RESPONSE.length())
                    );
                    InetAddress serverAddress = response.getAddress();

                    System.out.println("Found Tilecraft server at: " + serverAddress.getHostAddress());

                    Socket socket = new Socket();
                    socket.connect(new InetSocketAddress(serverAddress, serverPort), 3000);
                    System.out.println("Connected to Tilecraft server!");
                    return socket;
                }
            }
        } catch (SocketTimeoutException e) {
            throw new IOException(
                "No Tilecraft server found on your local network.\n"
                + "Make sure someone has started the server.",
                e
            );
        }
    }

    private static class BackgroundPanel extends JPanel {
        private BufferedImage background;

        public BackgroundPanel(String imagePath) {
            setBackground(new Color(45, 55, 65));
            try {
                File jarDir = new File(Client.class.getProtectionDomain().getCodeSource().getLocation().toURI()).getParentFile();
                File f = new File(jarDir, imagePath);
                if (f.exists()) {
                    background = ImageIO.read(f);
                }
            } catch (Exception e) {
                System.out.println("Could not load " + imagePath);
            }
        }

        @Override
        protected void paintComponent(Graphics g) {
            super.paintComponent(g);
            if (background != null) {
                g.drawImage(background, 0, 0, getWidth(), getHeight(), this);
            }
        }
    }

    public static void main(String[] args) {
        try (
            Socket socket = connectToServer();
            BufferedReader in = new BufferedReader(
                new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            PrintWriter out = new PrintWriter(
                socket.getOutputStream(), true, StandardCharsets.UTF_8)
        ) {
            String loginPrompt = in.readLine();
            if (loginPrompt == null) {
                throw new IOException("Server closed connection before login.");
            }

            final int[] selectedChoice = {-1};
            final String[] loggedInUsername = {null};
            final JFrame[] menuFrameRef = new JFrame[1];

            SwingUtilities.invokeAndWait(() -> {
                JFrame menuFrame = new JFrame("Tilecraft Multiplayer");
                menuFrameRef[0] = menuFrame;

                JLabel statsLabel = new JLabel("Log in to Create or Join a Room", SwingConstants.CENTER);
                statsLabel.setForeground(Color.WHITE);
                statsLabel.setFont(new Font("SansSerif", Font.BOLD, 16));


                BackgroundPanel backgroundPanel = new BackgroundPanel("background.png");
                backgroundPanel.setLayout(new GridBagLayout());

                JTextField usernameField = new JTextField(15);
                usernameField.setFont(new Font("SansSerif", Font.PLAIN, 16));
                usernameField.setPreferredSize(new Dimension(200, 42));

                JButton loginButton = new JButton("Login");
                loginButton.setFont(new Font("SansSerif", Font.BOLD, 18));
                loginButton.setPreferredSize(new Dimension(200, 42));

                JButton createButton = new JButton("Create Room");
                createButton.setFont(new Font("SansSerif", Font.BOLD, 20));
                createButton.setPreferredSize(new Dimension(200, 42));
                createButton.setEnabled(false);

                JButton joinButton = new JButton("Join Room");
                joinButton.setFont(new Font("SansSerif", Font.BOLD, 20));
                joinButton.setPreferredSize(new Dimension(200, 42));
                joinButton.setEnabled(false);

                JPanel loginPanel = new JPanel(new GridLayout(2, 1, 0, 12));
                loginPanel.setOpaque(false);
                loginPanel.setPreferredSize(new Dimension(240, 100));
                loginPanel.add(usernameField);
                loginPanel.add(loginButton);

                JPanel roomPanel = new JPanel(new GridLayout(2, 1, 0, 12));
                roomPanel.setOpaque(false);
                roomPanel.setPreferredSize(new Dimension(240, 100));
                roomPanel.add(createButton);
                roomPanel.add(joinButton);

                GridBagConstraints gbc = new GridBagConstraints();
                gbc.gridy = 0;
                gbc.insets = new Insets(0, 40, 0, 40);
                gbc.anchor = GridBagConstraints.CENTER;

                gbc.gridx = 0;
                backgroundPanel.add(loginPanel, gbc);

                gbc.gridx = 1;
                backgroundPanel.add(roomPanel, gbc);

                Runnable performLogin = () -> {
                    String username = usernameField.getText().trim();
                    if (!username.matches("[a-zA-Z0-9_]{3,20}")) {
                        JOptionPane.showMessageDialog(
                            menuFrame,
                            "Username must be 3-20 characters.\n"
                            + "Use letters, numbers, and underscores only."
                        );
                        return;
                    }

                    out.println("LOGIN:" + username);

                    try {
                        String response = in.readLine();
                        if (response == null) {
                            JOptionPane.showMessageDialog(menuFrame, "Connection lost.");
                            return;
                        }
                        if (response.startsWith("WELCOME:")) {
                            String[] stats = response.substring(8).split("\\|");
                            String playerName = stats[0];
                            loggedInUsername[0] = playerName;
                            double totalPoints = Double.parseDouble(stats[1]);
                            int tilesPlaced = Integer.parseInt(stats[2]);
                            int gamesPlayed = Integer.parseInt(stats[3]);

                            statsLabel.setText(
                                "<html><center>"
                                + "Player: " + playerName
                                + " &nbsp;&nbsp;|&nbsp;&nbsp; Total Points: " + totalPoints
                                + " &nbsp;&nbsp;|&nbsp;&nbsp; Tiles Placed: " + tilesPlaced
                                + " &nbsp;&nbsp;|&nbsp;&nbsp; Games Played: " + gamesPlayed
                                + "</center></html>"
                            );
                            usernameField.setEnabled(false);
                            loginButton.setEnabled(false);
                            createButton.setEnabled(true);
                            joinButton.setEnabled(true);

                            JOptionPane.showMessageDialog(
                                menuFrame,
                                "Welcome to Tilecraft, " + playerName + "!"
                            );
                        } else {
                            JOptionPane.showMessageDialog(
                                menuFrame,
                                response.replace("ERROR:", "")
                            );
                        }
                    } catch (IOException | NumberFormatException ex) {
                        JOptionPane.showMessageDialog(
                            menuFrame,
                            "Login failed: " + ex.getMessage()
                        );
                    }
                };

                loginButton.addActionListener(e -> performLogin.run());
                usernameField.addActionListener(e -> performLogin.run());

                createButton.addActionListener(e -> {
                    selectedChoice[0] = 0;
                    menuFrame.dispose();
                });

                joinButton.addActionListener(e -> {
                    selectedChoice[0] = 1;
                    menuFrame.dispose();
                });

                JPanel statsPanel = new JPanel(new BorderLayout());
                statsPanel.setBackground(new Color(30, 30, 30));
                statsPanel.setBorder(BorderFactory.createEmptyBorder(10, 10, 15, 10));
                statsPanel.add(statsLabel, BorderLayout.CENTER);

                menuFrame.setLayout(new BorderLayout());
                menuFrame.add(backgroundPanel, BorderLayout.CENTER);
                menuFrame.add(statsPanel, BorderLayout.SOUTH);
                menuFrame.setSize(900, 650);
                menuFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                menuFrame.setLocationRelativeTo(null);
                menuFrame.setResizable(false);
                menuFrame.setVisible(true);
            });

            while (menuFrameRef[0].isDisplayable() && selectedChoice[0] == -1) {
                Thread.sleep(100);
            }

            int choice = selectedChoice[0];
            if (choice == -1) {
                return;
            }

            String roomCode = "";
            boolean isHost = false;
            int initialCount = 1;

            if (choice == 0) {
                isHost = true;
                out.println("CREATE");

                String response = in.readLine();
                if (response == null || !response.startsWith("ROOM:")) {
                    JOptionPane.showMessageDialog(null, "Could not create room.");
                    return;
                }
                roomCode = response.substring(5).trim().toUpperCase();

            } else if (choice == 1) {
                out.println("JOIN");

                String response = in.readLine();
                if (!"CODE".equals(response)) {
                    JOptionPane.showMessageDialog(null, "Could not join a room.");
                    return;
                }

                final String[] enteredCode = {null};
                final JFrame[] codeFrameRef = new JFrame[1];

                SwingUtilities.invokeAndWait(() -> {
                    JFrame codeFrame = new JFrame("Join Room");
                    codeFrameRef[0] = codeFrame;

                    BackgroundPanel codePanel = new BackgroundPanel("background.png");
                    codePanel.setLayout(new GridBagLayout());

                    JLabel promptLabel = new JLabel("Enter Room Code:");
                    promptLabel.setFont(new Font("SansSerif", Font.BOLD, 22));
                    promptLabel.setForeground(Color.WHITE);

                    JTextField codeField = new JTextField(12);
                    codeField.setHorizontalAlignment(JTextField.CENTER);
                    codeField.setFont(new Font("SansSerif", Font.BOLD, 20));

                    JButton joinRoomButton = new JButton("JOIN");
                    joinRoomButton.setFont(new Font("SansSerif", Font.BOLD, 18));

                    Runnable submitCode = () -> {
                        enteredCode[0] = codeField.getText().trim().toUpperCase();
                        codeFrame.dispose();
                    };

                    joinRoomButton.addActionListener(e -> submitCode.run());
                    codeField.addActionListener(e -> submitCode.run());

                    GridBagConstraints joinScreen = new GridBagConstraints();
                    joinScreen.gridx = 0;
                    joinScreen.insets = new Insets(10, 0, 10, 0);

                    joinScreen.gridy = 0;
                    codePanel.add(promptLabel, joinScreen);

                    joinScreen.gridy = 1;
                    codePanel.add(codeField, joinScreen);

                    joinScreen.gridy = 2;
                    codePanel.add(joinRoomButton, joinScreen);

                    codeFrame.setContentPane(codePanel);
                    codeFrame.setSize(900, 650);
                    codeFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                    codeFrame.setLocationRelativeTo(null);
                    codeFrame.setResizable(false);
                    codeFrame.setVisible(true);
                    codeField.requestFocusInWindow();
                });

                while (codeFrameRef[0].isDisplayable() && enteredCode[0] == null) {
                    Thread.sleep(100);
                }

                String code = enteredCode[0];
                if (code == null || code.isEmpty()) {
                    return;
                }

                roomCode = code.trim().toUpperCase();
                out.println(roomCode);

                response = in.readLine();
                if (response == null || !response.startsWith("JOINED:")) {
                    JOptionPane.showMessageDialog(
                        null,
                        response == null ? "Connection lost." : response.replace("ERROR:", "")
                    );
                    return;
                }
                initialCount = Integer.parseInt(response.substring(7).trim());
            } else {
                return;
            }

            final String finalCode = roomCode;
            final boolean finalIsHost = isHost;
            final int startCount = initialCount;

            JFrame lobbyFrame = new JFrame(
                isHost ? "Host Lobby - Room " + finalCode : "Lobby - Room " + finalCode
            );
            JLabel statusLabel = new JLabel("Players in room: " + startCount + " / 4", SwingConstants.CENTER);
            JTextArea logArea = new JTextArea(6, 28);
            JButton startButton = new JButton("Start Game");

            SwingUtilities.invokeAndWait(() -> {
                lobbyFrame.setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
                lobbyFrame.setSize(900, 650);
                lobbyFrame.setResizable(false);

                BackgroundPanel lobbyBackground = new BackgroundPanel("background.png");
                lobbyBackground.setLayout(new BorderLayout(10, 10));
                lobbyFrame.setContentPane(lobbyBackground);

                JPanel topPanel = new JPanel(new GridLayout(2, 1, 8, 8));
                topPanel.setOpaque(false);
                topPanel.setBorder(BorderFactory.createEmptyBorder(260, 15, 5, 15));

                JLabel codeLabel = new JLabel("Room Code: " + finalCode, SwingConstants.CENTER);
                codeLabel.setFont(new Font("SansSerif", Font.BOLD, 24));
                codeLabel.setForeground(Color.WHITE);

                statusLabel.setFont(new Font("SansSerif", Font.BOLD, 16));
                statusLabel.setForeground(Color.WHITE);

                topPanel.add(codeLabel);
                topPanel.add(statusLabel);
                lobbyBackground.add(topPanel, BorderLayout.NORTH);

                logArea.setEditable(false);
                logArea.setOpaque(false);
                logArea.setFont(new Font("SansSerif", Font.PLAIN, 14));
                logArea.setForeground(Color.WHITE);
                if (finalIsHost) {
                    logArea.append("You created the room as " + loggedInUsername[0] + " (Player 1).\n");
                    logArea.append("Start now (1-4 players) or wait for others to join.\n");
                } else {
                    logArea.append("Joined room as " + loggedInUsername[0] + " (Player " + startCount + ")!\n");
                    logArea.append("Waiting for the host to start the game...\n");
                }

                JScrollPane scroll = new JScrollPane(logArea);
                scroll.setOpaque(false);
                scroll.getViewport().setOpaque(false);
                scroll.setBorder(BorderFactory.createEmptyBorder(0, 120, 5, 120));
                lobbyBackground.add(scroll, BorderLayout.CENTER);

                if (finalIsHost) {
                    JPanel bottomPanel = new JPanel(new FlowLayout(FlowLayout.CENTER));
                    bottomPanel.setOpaque(false);
                    bottomPanel.setBorder(BorderFactory.createEmptyBorder(0, 15, 20, 15));
                    startButton.setFont(new Font("SansSerif", Font.BOLD, 16));
                    startButton.addActionListener(e -> {
                        startButton.setEnabled(false);
                        out.println("HOST_START");
                    });
                    bottomPanel.add(startButton);
                    lobbyBackground.add(bottomPanel, BorderLayout.SOUTH);
                }

                lobbyFrame.setLocationRelativeTo(null);
                lobbyFrame.setVisible(true);
            });

            int finalPlayerCount = startCount;
            int localPlayerIndex = startCount - 1;
            List<String> playerNames = Collections.singletonList(loggedInUsername[0]);

            String line;
            while ((line = in.readLine()) != null) {
                if (line.startsWith("PLAYER_JOINED:")) {
                    int count = Integer.parseInt(line.substring(14).trim());
                    SwingUtilities.invokeLater(() -> {
                        statusLabel.setText("Players in room: " + count + " / 4");
                        logArea.append("Player " + count + " joined the server! (" + count + "/4)\n");
                    });
                } else if (line.startsWith("START:")) {
                    String[] parts = line.split(":", 4);
                    finalPlayerCount = Integer.parseInt(parts[1].trim());
                    if (parts.length >= 4) {
                        localPlayerIndex = Integer.parseInt(parts[2].trim());
                        playerNames = Arrays.asList(parts[3].split(","));
                    }
                    break;
                }
            }

            SwingUtilities.invokeLater(lobbyFrame::dispose);

            TileGenerator.setSeed(roomCode.hashCode());
            TileGenerator.setNetworkSender(out::println);

            final int gamePlayers = finalPlayerCount;
            final int myIndex = localPlayerIndex;
            final List<String> finalNames = playerNames;
            final Tilecraft[] gameWindow = new Tilecraft[1];

            SwingUtilities.invokeAndWait(() -> {
                gameWindow[0] = new Tilecraft(gamePlayers, myIndex, finalNames, true);
                gameWindow[0].setVisible(true);
            });

            try {
                File htmlFile = new File(System.getProperty("user.dir"), "index.html");
                if (htmlFile.exists() && Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().browse(htmlFile.toURI());
                }
            } catch (Exception ignored) {}

            try {
                String message;
                while ((message = in.readLine()) != null) {
                    final String msg = message;
                    SwingUtilities.invokeLater(() -> {
                        if (gameWindow[0] != null) {
                            gameWindow[0].handleNetworkMessage(msg);
                        }
                    });
                }
            } finally {
                SwingUtilities.invokeLater(() -> {
                    if (gameWindow[0] != null) {
                        gameWindow[0].disconnectChat();
                    }
                });
            }

        } catch (Exception e) {
            JOptionPane.showMessageDialog(
                null,
                "Could not connect to the server.\n"
                + "Make sure Server is running first (`java -cp out Server`).\n\n"
                + e.getMessage(),
                "Connection Error",
                JOptionPane.ERROR_MESSAGE
            );
        }
    }
}