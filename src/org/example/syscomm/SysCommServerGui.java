package org.example.syscomm;

import javax.swing.*;
import java.awt.*;
import java.io.IOException;

/**
 * Interface graphique pour le serveur SysCommTCP.
 * Affiche les clients connectés et les messages échangés.
 */
public class SysCommServerGui extends JFrame {
    private final SysCommTCP server;
    private final JTextArea logArea = new JTextArea();
    private final DefaultListModel<String> clientListModel = new DefaultListModel<>();
    private final JList<String> clientList = new JList<>(clientListModel);
    private final JLabel statusLabel = new JLabel("Serveur: Arrêté");
    private final JButton startButton = new JButton("Démarrer");
    private final JButton stopButton = new JButton("Arrêter");
    private final int port;

    public SysCommServerGui(int port) {
        super("SysComm - Serveur TCP");
        this.port = port;
        this.server = new SysCommTCPWithGui(port, this);

        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setSize(700, 500);
        setLayout(new BorderLayout());

        // Panel supérieur - Contrôles
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        statusLabel.setFont(new Font("Arial", Font.BOLD, 14));
        statusLabel.setForeground(Color.RED);
        topPanel.add(statusLabel);
        topPanel.add(Box.createHorizontalStrut(20));

        startButton.setBackground(new Color(34, 139, 34));
        startButton.setForeground(Color.WHITE);
        startButton.setFont(new Font("Arial", Font.BOLD, 12));
        startButton.setFocusPainted(false);

        stopButton.setBackground(new Color(220, 20, 60));
        stopButton.setForeground(Color.WHITE);
        stopButton.setFont(new Font("Arial", Font.BOLD, 12));
        stopButton.setFocusPainted(false);
        stopButton.setEnabled(false);

        topPanel.add(startButton);
        topPanel.add(stopButton);
        topPanel.add(new JLabel("  Port: " + port));

        add(topPanel, BorderLayout.NORTH);

        // Zone centrale - Split entre logs et liste clients
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);

        // Zone de logs (gauche)
        logArea.setEditable(false);
        logArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        JScrollPane logScroll = new JScrollPane(logArea);
        logScroll.setBorder(BorderFactory.createTitledBorder("Logs du serveur"));

        // Liste des clients (droite)
        clientList.setFont(new Font("Arial", Font.PLAIN, 12));
        clientList.setBorder(BorderFactory.createLineBorder(Color.GRAY));
        JScrollPane clientScroll = new JScrollPane(clientList);
        JPanel clientPanel = new JPanel(new BorderLayout());
        clientPanel.setBorder(BorderFactory.createTitledBorder("Clients connectés"));
        clientPanel.add(clientScroll, BorderLayout.CENTER);
        clientPanel.setPreferredSize(new Dimension(200, 0));

        splitPane.setLeftComponent(logScroll);
        splitPane.setRightComponent(clientPanel);
        splitPane.setResizeWeight(0.7);

        add(splitPane, BorderLayout.CENTER);

        // Actions des boutons
        startButton.addActionListener(e -> startServer());
        stopButton.addActionListener(e -> stopServer());

        // Démarrage automatique
        SwingUtilities.invokeLater(this::startServer);
    }

    private void startServer() {
        try {
            server.start();
            statusLabel.setText("Serveur: Démarré sur le port " + port);
            statusLabel.setForeground(new Color(34, 139, 34));
            startButton.setEnabled(false);
            stopButton.setEnabled(true);
            addLog("Serveur démarré sur le port " + port);
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this,
                "Impossible de démarrer le serveur: " + ex.getMessage(),
                "Erreur",
                JOptionPane.ERROR_MESSAGE);
            addLog("ERREUR: " + ex.getMessage());
        }
    }

    private void stopServer() {
        server.stop();
        statusLabel.setText("Serveur: Arrêté");
        statusLabel.setForeground(Color.RED);
        startButton.setEnabled(true);
        stopButton.setEnabled(false);
        addLog("Serveur arrêté");
        clientListModel.clear();
    }

    public void addLog(String message) {
        SwingUtilities.invokeLater(() -> {
            logArea.append("[" + java.time.LocalTime.now().format(
                java.time.format.DateTimeFormatter.ofPattern("HH:mm:ss")) + "] " + message + "\n");
            logArea.setCaretPosition(logArea.getDocument().getLength());
        });
    }

    public void addClient(String clientName) {
        SwingUtilities.invokeLater(() -> {
            if (!clientListModel.contains(clientName)) {
                clientListModel.addElement(clientName);
            }
        });
    }

    public void removeClient(String clientName) {
        SwingUtilities.invokeLater(() -> clientListModel.removeElement(clientName));
    }

    // Classe interne pour étendre SysCommTCP avec callbacks GUI
    private static class SysCommTCPWithGui extends SysCommTCP {
        private final SysCommServerGui gui;

        public SysCommTCPWithGui(int port, SysCommServerGui gui) {
            super(port);
            this.gui = gui;
        }

        @Override
        protected void registerClient(String name, ClientHandler handler) {
            super.registerClient(name, handler);
            gui.addClient(name);
            gui.addLog("Client connecté: " + name);
        }

        @Override
        protected void unregisterClient(String name) {
            super.unregisterClient(name);
            gui.removeClient(name);
            gui.addLog("Client déconnecté: " + name);
        }

        @Override
        protected void broadcast(String from, String message) {
            super.broadcast(from, message);
            gui.addLog(from + " -> TOUS: " + message);
        }

        @Override
        protected void sendTo(String from, String to, String message) {
            super.sendTo(from, to, message);
            gui.addLog(from + " -> " + to + ": " + message);
        }
    }
}

