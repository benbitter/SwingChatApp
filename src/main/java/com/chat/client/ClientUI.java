package com.chat.client;

import javax.swing.*;
import java.awt.*;
import java.awt.event.ActionEvent;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.io.IOException;
import java.util.HashSet;
import java.util.Set;

public class ClientUI extends JFrame {
    private final String host;
    private final int port;
    private ClientConnection conn;

    private final DefaultListModel<String> roomsModel = new DefaultListModel<>();
    private final JList<String> roomsList = new JList<>(roomsModel);
    private final JTextArea chatArea = new JTextArea();
    private final JTextField inputField = new JTextField();
    private final JTextField roomField = new JTextField();

    private String currentRoom = null;
    private final Set<String> joined = new HashSet<>();
    private String username = null;

    public ClientUI(String host, int port) {
        super("Java Chat Client");
        this.host = host;
        this.port = port;
        setupGUI();
        setSize(800, 600);
        setLocationRelativeTo(null);
        setVisible(true);
        addWindowListener(new WindowAdapter() {
            public void windowClosing(WindowEvent e) {
                try {
                    if (conn != null)
                        conn.close();
                } catch (IOException ignored) {
                }
                System.exit(0);
            }
        });
    }

    private void setupGUI() {
        JPanel left = new JPanel(new BorderLayout());
        left.setPreferredSize(new Dimension(220, 0));
        left.add(new JLabel("Rooms"), BorderLayout.NORTH);
        roomsList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        roomsList.addListSelectionListener(e -> {
            String sel = roomsList.getSelectedValue();
            if (sel != null)
                switchRoom(sel);
        });
        left.add(new JScrollPane(roomsList), BorderLayout.CENTER);

        JPanel roomControls = new JPanel(new BorderLayout());
        roomField.setToolTipText("Room name");
        JButton createBtn = new JButton("Create/Join");
        createBtn.addActionListener(this::onCreateRoom);
        roomControls.add(roomField, BorderLayout.CENTER);
        roomControls.add(createBtn, BorderLayout.EAST);
        left.add(roomControls, BorderLayout.SOUTH);

        JPanel center = new JPanel(new BorderLayout());
        chatArea.setEditable(false);
        center.add(new JScrollPane(chatArea), BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        inputField.addActionListener(e -> sendMessage());
        JButton sendBtn = new JButton("Send");
        sendBtn.addActionListener(e -> sendMessage());
        bottom.add(inputField, BorderLayout.CENTER);
        bottom.add(sendBtn, BorderLayout.EAST);
        center.add(bottom, BorderLayout.SOUTH);

        add(left, BorderLayout.WEST);
        add(center, BorderLayout.CENTER);

        JMenuBar mb = new JMenuBar();
        JMenu account = new JMenu("Account");
        JMenuItem loginItem = new JMenuItem("Login");
        loginItem.addActionListener(e -> showLogin());
        JMenuItem regItem = new JMenuItem("Register");
        regItem.addActionListener(e -> showRegister());
        account.add(loginItem);
        account.add(regItem);
        mb.add(account);
        setJMenuBar(mb);
    }

    private void ensureConnected() {
        if (conn != null)
            return;
        try {
            conn = new ClientConnection(host, port, this::onServerMessage);
        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Unable to connect to server: " + e.getMessage());
        }
    }

    private void showRegister() {
        JPanel p = new JPanel(new GridLayout(2, 2));
        JTextField user = new JTextField();
        JPasswordField pass = new JPasswordField();
        p.add(new JLabel("Username:"));
        p.add(user);
        p.add(new JLabel("Password:"));
        p.add(pass);
        int r = JOptionPane.showConfirmDialog(this, p, "Register", JOptionPane.OK_CANCEL_OPTION);
        if (r == JOptionPane.OK_OPTION) {
            ensureConnected();
            String u = user.getText().trim();
            String pw = new String(pass.getPassword());
            conn.sendRaw("REGISTER|" + u + ":" + pw);
            // response handled asynchronously
        }
    }

    private void showLogin() {
        JPanel p = new JPanel(new GridLayout(2, 2));
        JTextField user = new JTextField();
        JPasswordField pass = new JPasswordField();
        p.add(new JLabel("Username:"));
        p.add(user);
        p.add(new JLabel("Password:"));
        p.add(pass);
        int r = JOptionPane.showConfirmDialog(this, p, "Login", JOptionPane.OK_CANCEL_OPTION);
        if (r == JOptionPane.OK_OPTION) {
            ensureConnected();
            String u = user.getText().trim();
            String pw = new String(pass.getPassword());
            username = u;
            conn.sendRaw("LOGIN|" + u + ":" + pw);
        }
    }

    private void onCreateRoom(ActionEvent ev) {
        String room = roomField.getText().trim();
        if (room.isEmpty())
            return;
        ensureConnected();
        conn.sendRaw("CREATE_ROOM|" + room);
        // also add locally
        if (!roomsModel.contains(room))
            roomsModel.addElement(room);
        roomsList.setSelectedValue(room, true);
    }

    private void switchRoom(String room) {
        currentRoom = room;
        chatArea.append("--- Switched to room: " + room + " ---\n");
    }

    private void sendMessage() {
        if (currentRoom == null) {
            JOptionPane.showMessageDialog(this, "Select or create a room first.");
            return;
        }
        String text = inputField.getText().trim();
        if (text.isEmpty())
            return;
        conn.sendRaw("MSG|" + currentRoom + ":" + text);
        chatArea.append("Me: " + text + "\n");
        inputField.setText("");
    }

    private void onServerMessage(String raw) {
        // Runs on background thread; update Swing on EDT
        SwingUtilities.invokeLater(() -> {
            if (raw.startsWith("REGISTER_OK")) {
                JOptionPane.showMessageDialog(this, "Registration successful. You can now login.");
            } else if (raw.startsWith("REGISTER_FAIL")) {
                JOptionPane.showMessageDialog(this, "Registration failed: username already exists.");
            } else if (raw.startsWith("LOGIN_OK")) {
                JOptionPane.showMessageDialog(this, "Login successful. Welcome, " + username);
            } else if (raw.startsWith("LOGIN_FAIL")) {
                JOptionPane.showMessageDialog(this, "Login failed. Check credentials.");
            } else if (raw.startsWith("ROOM_CREATED|") || raw.startsWith("JOINED_ROOM|")) {
                String room = raw.split("\\|", 2)[1];
                if (!roomsModel.contains(room))
                    roomsModel.addElement(room);
                joined.add(room);
            } else if (raw.startsWith("MSG|")) {
                // MSG|room:sender:message
                String body = raw.substring(4);
                String[] p = body.split(":", 3);
                if (p.length == 3) {
                    String room = p[0];
                    String sender = p[1];
                    String msg = p[2];
                    if (room.equals(currentRoom)) {
                        chatArea.append(sender + ": " + msg + "\n");
                    } else {
                        // Optionally show notification
                        if (!roomsModel.contains(room))
                            roomsModel.addElement(room);
                    }
                }
            } else {
                // unknown messages
                System.out.println("Server: " + raw);
            }
        });
    }
}