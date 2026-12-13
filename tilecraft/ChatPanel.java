package tilecraft;

import java.awt.BorderLayout;
import java.util.function.Consumer;
import javax.swing.*;

final class ChatPanel extends JPanel {
    private static final int MAX_MESSAGE_LENGTH = 300;
    private static final int MAX_HISTORY_LINES = 200;

    private final JTextArea history = new JTextArea(5, 20);
    private final JTextField input = new JTextField(12);
    private final JButton sendButton = new JButton("Send");
    private final JLabel status = new JLabel();

    ChatPanel(boolean connected, Consumer<String> sendMessage) {
        super(new BorderLayout(0, 4));
        setBorder(BorderFactory.createTitledBorder("Room Chat"));

        history.setEditable(false);
        history.setFocusable(false);
        history.setLineWrap(true);
        history.setWrapStyleWord(true);
        history.getAccessibleContext().setAccessibleName("Chat history");
        add(new JScrollPane(history), BorderLayout.CENTER);

        JLabel inputLabel = new JLabel("Type a message:");
        inputLabel.setLabelFor(input);

        JPanel compose = new JPanel(new BorderLayout(6, 0));
        compose.add(input, BorderLayout.CENTER);
        compose.add(sendButton, BorderLayout.EAST);

        JPanel footer = new JPanel(new BorderLayout(0, 4));
        footer.add(inputLabel, BorderLayout.NORTH);
        footer.add(compose, BorderLayout.CENTER);
        footer.add(status, BorderLayout.SOUTH);
        add(footer, BorderLayout.SOUTH);

        input.addActionListener(e -> sendCurrentMessage(sendMessage));
        sendButton.addActionListener(e -> sendCurrentMessage(sendMessage));
        setConnected(connected, "Join a room to chat.");
    }

    private void sendCurrentMessage(Consumer<String> sendMessage) {
        if (!input.isEnabled()) return;

        String message = input.getText().replace('\n', ' ').replace('\r', ' ').strip();
        if (message.length() > MAX_MESSAGE_LENGTH) {
            setStatus("Use " + MAX_MESSAGE_LENGTH + " characters or fewer.");
        } else if (!message.isEmpty()) {
            sendMessage.accept(message);
            input.setText("");
            setStatus("");
        }
        input.requestFocusInWindow();
    }

    void setConnected(boolean connected, String offlineMessage) {
        input.setEnabled(connected);
        sendButton.setEnabled(connected);
        setStatus(connected ? "" : offlineMessage);
    }

    private void setStatus(String message) {
        status.setText(message);
        status.setVisible(!message.isEmpty());
    }

    void addMessage(int playerNumber, String message) {
        addMessage("Player " + playerNumber, message);
    }

    void addMessage(String senderName, String message) {
        history.append(senderName + ": " + message + "\n");
        if (history.getLineCount() > MAX_HISTORY_LINES + 1) {
            int firstLineEnd = history.getDocument().getDefaultRootElement().getElement(0).getEndOffset();
            history.replaceRange("", 0, firstLineEnd);
        }
        history.setCaretPosition(history.getDocument().getLength());
    }
}