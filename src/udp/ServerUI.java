package udp;

import javax.swing.*;
import java.awt.*;
import java.util.List;

public class ServerUI extends JFrame {
    private JTextArea logArea;
    private JList<String> clientList;
    private DefaultListModel<String> clientListModel;
    private UdpServerService server;
    private JButton startBtn;
    private JButton stopBtn;

    public ServerUI() {
        setTitle("UDP Chat Server");
        setSize(700, 500);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        // Top: Controls
        JPanel topPanel = new JPanel();
        startBtn = new JButton("Start Server");
        stopBtn = new JButton("Stop Server");
        stopBtn.setEnabled(false);
        topPanel.add(startBtn);
        topPanel.add(stopBtn);
        add(topPanel, BorderLayout.NORTH);

        // Center: Split between logs and client list
        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        
        // Log area
        logArea = new JTextArea();
        logArea.setEditable(false);
        logArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        JScrollPane logScrollPane = new JScrollPane(logArea);
        logScrollPane.setBorder(BorderFactory.createTitledBorder("Server Logs"));
        
        // Client list
        clientListModel = new DefaultListModel<>();
        clientList = new JList<>(clientListModel);
        clientList.setFont(new Font("Monospaced", Font.PLAIN, 11));
        JScrollPane clientScrollPane = new JScrollPane(clientList);
        clientScrollPane.setBorder(BorderFactory.createTitledBorder("Connected Clients"));
        
        splitPane.setLeftComponent(logScrollPane);
        splitPane.setRightComponent(clientScrollPane);
        splitPane.setDividerLocation(500);
        
        add(splitPane, BorderLayout.CENTER);

        // Event handlers
        startBtn.addActionListener(e -> startServer());
        stopBtn.addActionListener(e -> stopServer());
        
        setLocationRelativeTo(null);
    }

    private void startServer() {
        if (server == null) {
            server = new UdpServerService(9876, this);
            server.start();
            startBtn.setEnabled(false);
            stopBtn.setEnabled(true);
        }
    }

    private void stopServer() {
        if (server != null) {
            server.stop();
            server = null;
            startBtn.setEnabled(true);
            stopBtn.setEnabled(false);
            clientListModel.clear();
        }
    }

    public void log(String message) {
        SwingUtilities.invokeLater(() -> logArea.append(message + "\n"));
    }

    public void updateClientList(List<String> clients) {
        SwingUtilities.invokeLater(() -> {
            clientListModel.clear();
            for (String client : clients) {
                clientListModel.addElement(client);
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ServerUI().setVisible(true));
    }
}
