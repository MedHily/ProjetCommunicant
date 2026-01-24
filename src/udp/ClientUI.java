package udp;

import javax.swing.*;
import javax.swing.filechooser.FileNameExtensionFilter;
import javax.swing.text.BadLocationException;
import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.File;
import java.io.ByteArrayOutputStream;
import java.util.HashMap;
import java.util.Map;

public class ClientUI extends JFrame {
    private JTextPane chatArea;
    private JTextField messageField;
    private JComboBox<String> recipientBox;
    private JButton sendBtn;
    private JButton fileBtn;
    private JButton voiceBtn;
    private JButton connectBtn;
    private JButton disconnectBtn;
    private JTextField nameField;
    private JTextField serverField;
    private JList<String> clientList;
    private DefaultListModel<String> clientListModel;
    private UdpClientService client;
    private DefaultComboBoxModel<String> recipientModel;
    private Map<String, PrivateChatWindow> privateChatWindows = new HashMap<>();
    private Map<String, String> fileLinks = new HashMap<>();
    
    // Voice recording
    private boolean isRecording = false;
    private TargetDataLine microphone;
    private ByteArrayOutputStream audioBuffer;

    public ClientUI() {
        setTitle("UDP Chat Client - Main");
        setSize(1000, 700);
        setDefaultCloseOperation(JFrame.EXIT_ON_CLOSE);
        setLayout(new BorderLayout());

        client = new UdpClientService(this);

        // Top panel: Connection setup
        JPanel topPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        topPanel.add(new JLabel("Name:"));
        nameField = new JTextField("User" + System.currentTimeMillis() % 1000, 10);
        topPanel.add(nameField);
        
        topPanel.add(new JLabel("Server:"));
        serverField = new JTextField("localhost", 10);
        topPanel.add(serverField);
        
        connectBtn = new JButton("Connect");
        disconnectBtn = new JButton("Disconnect");
        disconnectBtn.setEnabled(false);
        topPanel.add(connectBtn);
        topPanel.add(disconnectBtn);
        add(topPanel, BorderLayout.NORTH);

        // Main split pane: Chat area on left, client list on right
        JSplitPane mainSplit = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT);
        
        // Left side: Chat area for broadcast messages
        chatArea = new JTextPane();
        chatArea.setEditable(false);
        chatArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        
        // Add mouse listener for file clicks
        chatArea.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int pos = chatArea.viewToModel2D(e.getPoint());
                String text = chatArea.getText();
                
                for (String fileLink : fileLinks.keySet()) {
                    int index = text.indexOf(fileLink);
                    if (index >= 0 && index <= pos && pos <= index + fileLink.length()) {
                        openFile(fileLinks.get(fileLink));
                        return;
                    }
                }
            }
        });
        
        JScrollPane chatScrollPane = new JScrollPane(chatArea);
        chatScrollPane.setBorder(BorderFactory.createTitledBorder("Broadcast Chat"));
        mainSplit.setLeftComponent(chatScrollPane);

        // Right side: Connected clients list
        clientListModel = new DefaultListModel<>();
        clientListModel.addElement("All (Broadcast)");
        clientList = new JList<>(clientListModel);
        clientList.setFont(new Font("Monospaced", Font.PLAIN, 11));
        clientList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        clientList.setSelectedIndex(0); // Select "All" by default
        clientList.addListSelectionListener(e -> updateRecipientBox());
        JScrollPane clientScrollPane = new JScrollPane(clientList);
        clientScrollPane.setBorder(BorderFactory.createTitledBorder("Connected Clients"));
        mainSplit.setRightComponent(clientScrollPane);
        
        mainSplit.setDividerLocation(650);
        add(mainSplit, BorderLayout.CENTER);

        // Bottom panel: Message input
        JPanel bottomPanel = new JPanel(new BorderLayout());
        
        JPanel inputPanel = new JPanel(new FlowLayout(FlowLayout.LEFT));
        inputPanel.add(new JLabel("To:"));
        recipientModel = new DefaultComboBoxModel<>();
        recipientModel.addElement("All (Broadcast)");
        recipientBox = new JComboBox<>(recipientModel);
        recipientBox.setPreferredSize(new Dimension(180, 25));
        inputPanel.add(recipientBox);
        
        messageField = new JTextField();
        messageField.setPreferredSize(new Dimension(350, 25));
        inputPanel.add(messageField);
        
        sendBtn = new JButton("Send");
        sendBtn.setEnabled(false);
        sendBtn.setPreferredSize(new Dimension(80, 25));
        inputPanel.add(sendBtn);
        
        fileBtn = new JButton("Send File");
        fileBtn.setEnabled(false);
        fileBtn.setPreferredSize(new Dimension(100, 25));
        inputPanel.add(fileBtn);
        
        voiceBtn = new JButton("Record Voice");
        voiceBtn.setEnabled(false);
        voiceBtn.setPreferredSize(new Dimension(110, 25));
        inputPanel.add(voiceBtn);
        
        bottomPanel.add(inputPanel, BorderLayout.CENTER);
        add(bottomPanel, BorderLayout.SOUTH);

        // Event handlers
        connectBtn.addActionListener(e -> handleConnect());
        disconnectBtn.addActionListener(e -> handleDisconnect());
        sendBtn.addActionListener(e -> handleSendMessage());
        fileBtn.addActionListener(e -> handleSendFile());
        voiceBtn.addActionListener(e -> handleVoiceRecord());
        messageField.addActionListener(e -> handleSendMessage());

        setLocationRelativeTo(null);
    }

    private void updateRecipientBox() {
        int selectedIndex = clientList.getSelectedIndex();
        if (selectedIndex >= 0) {
            recipientBox.setSelectedIndex(selectedIndex);
        }
    }

    private void handleConnect() {
        String name = nameField.getText().trim();
        String server = serverField.getText().trim();
        
        if (name.isEmpty() || server.isEmpty()) {
            log("[ERROR] Name and server address required");
            return;
        }

        client.connect(name, server);
        
        // Check connection status after a delay
        Timer timer = new Timer(1000, e -> {
            if (client.isConnected()) {
                connectBtn.setEnabled(false);
                disconnectBtn.setEnabled(true);
                sendBtn.setEnabled(true);
                fileBtn.setEnabled(true);
                voiceBtn.setEnabled(true);
                nameField.setEnabled(false);
                serverField.setEnabled(false);
                ((Timer)e.getSource()).stop();
            }
        });
        timer.setRepeats(true);
        timer.start();
    }

    private void handleDisconnect() {
        client.disconnect();
        connectBtn.setEnabled(true);
        disconnectBtn.setEnabled(false);
        sendBtn.setEnabled(false);
        fileBtn.setEnabled(false);
        voiceBtn.setEnabled(false);
        nameField.setEnabled(true);
        serverField.setEnabled(true);
        
        // Close all private chat windows
        for (PrivateChatWindow window : privateChatWindows.values()) {
            window.dispose();
        }
        privateChatWindows.clear();
        
        clientListModel.clear();
        clientListModel.addElement("All (Broadcast)");
        recipientModel.removeAllElements();
        recipientModel.addElement("All (Broadcast)");
    }

    private void handleSendMessage() {
        String text = messageField.getText().trim();
        if (text.isEmpty()) return;

        String recipient = (String) recipientBox.getSelectedItem();
        if (recipient.equals("All (Broadcast)")) {
            recipient = null;
        }

        client.sendTextMessage(recipient, text);
        messageField.setText("");
    }

    private void handleVoiceRecord() {
        if (!isRecording) {
            startRecording();
        } else {
            stopRecording();
        }
    }

    private void startRecording() {
        try {
            AudioFormat format = new AudioFormat(16000, 16, 1, true, false);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
            
            if (!AudioSystem.isLineSupported(info)) {
                log("[ERROR] Microphone not supported");
                return;
            }
            
            microphone = (TargetDataLine) AudioSystem.getLine(info);
            microphone.open(format);
            microphone.start();
            
            audioBuffer = new ByteArrayOutputStream();
            isRecording = true;
            voiceBtn.setText("Stop & Send");
            voiceBtn.setBackground(Color.RED);
            log("[VOICE] Recording...");
            
            new Thread(() -> {
                byte[] buffer = new byte[1024];
                while (isRecording) {
                    int bytesRead = microphone.read(buffer, 0, buffer.length);
                    if (bytesRead > 0) {
                        audioBuffer.write(buffer, 0, bytesRead);
                    }
                }
            }).start();
            
        } catch (Exception e) {
            log("[ERROR] Failed to start recording: " + e.getMessage());
        }
    }

    private void stopRecording() {
        if (!isRecording) return;
        
        isRecording = false;
        voiceBtn.setText("Record Voice");
        voiceBtn.setBackground(null);
        
        if (microphone != null) {
            microphone.stop();
            microphone.close();
        }
        
        byte[] audioData = audioBuffer.toByteArray();
        if (audioData.length > 0) {
            String recipient = (String) recipientBox.getSelectedItem();
            String recipientName = recipient;
            if (recipient.equals("All (Broadcast)")) {
                recipientName = null;
            }
            
            // Add playback button for sender's own voice message
            final byte[] finalAudioData = audioData.clone();
            addOwnVoiceMessage(finalAudioData, recipientName);
            
            client.sendVoiceMessage(recipientName, audioData);
        }
    }

    private void addOwnVoiceMessage(byte[] audioData, String recipient) {
        SwingUtilities.invokeLater(() -> {
            try {
                String targetText = recipient == null ? "all" : recipient;
                JButton playBtn = new JButton("Play (Your voice)");
                playBtn.addActionListener(e -> playAudio(audioData));
                
                chatArea.getDocument().insertString(chatArea.getDocument().getLength(), 
                    "[You sent voice to " + targetText + "] ", null);
                chatArea.insertComponent(playBtn);
                chatArea.getDocument().insertString(chatArea.getDocument().getLength(), "\n", null);
                chatArea.setCaretPosition(chatArea.getDocument().getLength());
            } catch (Exception e) {
                log("[ERROR] Failed to add voice message: " + e.getMessage());
            }
        });
    }

    private void handleSendFile() {
        JFileChooser fileChooser = new JFileChooser();
        FileNameExtensionFilter filter = new FileNameExtensionFilter(
            "Supported Files (PDF, PNG, JPG, DOC)", "pdf", "png", "jpg", "jpeg", "doc", "docx", "gif", "bmp");
        fileChooser.setFileFilter(filter);
        fileChooser.setDialogTitle("Select file to send");

        if (fileChooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File selectedFile = fileChooser.getSelectedFile();
            
            String recipient = (String) recipientBox.getSelectedItem();
            if (recipient.equals("All (Broadcast)")) {
                recipient = null;
            }

            client.sendFile(recipient, selectedFile.getAbsolutePath());
        }
    }

    public void log(String message) {
        SwingUtilities.invokeLater(() -> {
            try {
                chatArea.getDocument().insertString(chatArea.getDocument().getLength(), 
                    message + "\n", null);
                chatArea.setCaretPosition(chatArea.getDocument().getLength());
            } catch (BadLocationException e) {
                e.printStackTrace();
            }
        });
    }

    public void addMessageToChat(String message) {
        log(message);
    }

    public void addPrivateMessage(String fromUser, String message) {
        PrivateChatWindow window = getOrCreatePrivateChat(fromUser);
        window.addMessageToChat(fromUser + ": " + message);
        window.bringToFront();
    }

    public void addImageToChat(String imagePath, String sender) {
        SwingUtilities.invokeLater(() -> {
            try {
                File imageFile = new File(imagePath);
                if (imageFile.exists()) {
                    java.awt.image.BufferedImage bufferedImage = ImageIO.read(imageFile);
                    if (bufferedImage != null) {
                        ImageIcon imageIcon = new ImageIcon(bufferedImage);
                        if (imageIcon.getIconWidth() > 400) {
                            Image scaled = imageIcon.getImage().getScaledInstance(400, -1, Image.SCALE_SMOOTH);
                            imageIcon = new ImageIcon(scaled);
                        }
                        chatArea.getDocument().insertString(chatArea.getDocument().getLength(), 
                            "[" + sender + " sent image: " + imageFile.getName() + "]\n", null);
                        chatArea.insertIcon(imageIcon);
                        chatArea.getDocument().insertString(chatArea.getDocument().getLength(), "\n\n", null);
                        chatArea.setCaretPosition(chatArea.getDocument().getLength());
                    }
                }
            } catch (Exception e) {
                log("[ERROR] Failed to display image: " + e.getMessage());
            }
        });
    }

    public void addFileToChat(String filePath, String fileName, String sender) {
        SwingUtilities.invokeLater(() -> {
            try {
                String linkText = "[" + fileName + "] (Click to open)";
                fileLinks.put(linkText, filePath);
                
                chatArea.getDocument().insertString(chatArea.getDocument().getLength(), 
                    sender + " sent file: " + linkText + "\n", null);
                chatArea.setCaretPosition(chatArea.getDocument().getLength());
            } catch (BadLocationException e) {
                e.printStackTrace();
            }
        });
    }

    public void addPrivateImage(String fromUser, String imagePath) {
        PrivateChatWindow window = getOrCreatePrivateChat(fromUser);
        window.addImageToChat(imagePath, fromUser);
        window.bringToFront();
    }

    public void addPrivateFile(String fromUser, String filePath, String fileName) {
        PrivateChatWindow window = getOrCreatePrivateChat(fromUser);
        window.addFileToChat(filePath, fileName);
        window.bringToFront();
    }

    public void addVoiceMessage(String sender, byte[] audioData, boolean isPrivate) {
        if (isPrivate) {
            PrivateChatWindow window = getOrCreatePrivateChat(sender);
            window.addVoiceMessage(sender, audioData);
            window.bringToFront();
        } else {
            SwingUtilities.invokeLater(() -> {
                try {
                    JButton playBtn = new JButton("Play voice from " + sender);
                    playBtn.addActionListener(e -> playAudio(audioData));
                    
                    chatArea.getDocument().insertString(chatArea.getDocument().getLength(), 
                        "[" + sender + " sent voice message] ", null);
                    chatArea.insertComponent(playBtn);
                    chatArea.getDocument().insertString(chatArea.getDocument().getLength(), "\n", null);
                    chatArea.setCaretPosition(chatArea.getDocument().getLength());
                } catch (Exception e) {
                    log("[ERROR] Failed to add voice message: " + e.getMessage());
                }
            });
        }
    }

    public void playAudio(byte[] audioData) {
        new Thread(() -> {
            try {
                AudioFormat format = new AudioFormat(16000, 16, 1, true, false);
                DataLine.Info info = new DataLine.Info(SourceDataLine.class, format);
                SourceDataLine speakers = (SourceDataLine) AudioSystem.getLine(info);
                speakers.open(format);
                speakers.start();
                speakers.write(audioData, 0, audioData.length);
                speakers.drain();
                speakers.close();
            } catch (Exception e) {
                log("[ERROR] Failed to play audio: " + e.getMessage());
            }
        }).start();
    }

    private PrivateChatWindow getOrCreatePrivateChat(String userName) {
        if (!privateChatWindows.containsKey(userName)) {
            PrivateChatWindow window = new PrivateChatWindow(userName, this, client);
            privateChatWindows.put(userName, window);
            window.setVisible(true);
        }
        return privateChatWindows.get(userName);
    }

    public void closePrivateChat(String userName) {
        privateChatWindows.remove(userName);
    }

    private void openFile(String filePath) {
        try {
            File file = new File(filePath);
            if (file.exists()) {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(file);
                } else {
                    log("[ERROR] Cannot open file on this system");
                }
            } else {
                log("[ERROR] File not found: " + filePath);
            }
        } catch (Exception e) {
            log("[ERROR] Failed to open file: " + e.getMessage());
        }
    }

    public void updateClientList(java.util.List<String> clients) {
        SwingUtilities.invokeLater(() -> {
            clientListModel.clear();
            clientListModel.addElement("All (Broadcast)");
            for (String client : clients) {
                clientListModel.addElement(client);
            }
            
            recipientModel.removeAllElements();
            recipientModel.addElement("All (Broadcast)");
            for (String client : clients) {
                recipientModel.addElement(client);
            }
        });
    }

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> new ClientUI().setVisible(true));
    }
}
