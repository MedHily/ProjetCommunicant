package udp;

import javax.swing.*;
import javax.swing.text.BadLocationException;
import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.util.HashMap;
import java.util.Map;

public class PrivateChatWindow extends JFrame {
    private JTextPane chatArea;
    private JTextField messageField;
    private JButton sendBtn;
    private JButton voiceBtn;
    private JButton closeBtn;
    private String otherUserName;
    private ClientUI parentUI;
    private UdpClientService clientService;
    private Map<String, String> fileLinks = new HashMap<>();
    
    // Voice recording
    private boolean isRecording = false;
    private TargetDataLine microphone;
    private ByteArrayOutputStream audioBuffer;

    public PrivateChatWindow(String otherUserName, ClientUI parentUI, UdpClientService clientService) {
        this.otherUserName = otherUserName;
        this.parentUI = parentUI;
        this.clientService = clientService;

        setTitle("Chat with " + otherUserName);
        setSize(600, 500);
        setDefaultCloseOperation(JFrame.DO_NOTHING_ON_CLOSE);
        setLayout(new BorderLayout());

        // Chat area
        chatArea = new JTextPane();
        chatArea.setEditable(false);
        chatArea.setFont(new Font("Monospaced", Font.PLAIN, 11));
        
        // Add mouse listener for file clicks
        chatArea.addMouseListener(new MouseAdapter() {
            @Override
            public void mouseClicked(MouseEvent e) {
                int pos = chatArea.viewToModel2D(e.getPoint());
                String text = chatArea.getText();
                
                // Find if click is on a file link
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
        chatScrollPane.setBorder(BorderFactory.createTitledBorder("Private Chat with " + otherUserName));
        add(chatScrollPane, BorderLayout.CENTER);

        // Input panel
        JPanel inputPanel = new JPanel(new BorderLayout());
        messageField = new JTextField();
        sendBtn = new JButton("Send");
        voiceBtn = new JButton("Record Voice");
        closeBtn = new JButton("Close");

        sendBtn.addActionListener(e -> handleSendMessage());
        voiceBtn.addActionListener(e -> handleVoiceRecord());
        closeBtn.addActionListener(e -> handleClose());
        messageField.addActionListener(e -> handleSendMessage());

        JPanel buttonPanel = new JPanel(new FlowLayout(FlowLayout.RIGHT));
        buttonPanel.add(sendBtn);
        buttonPanel.add(voiceBtn);
        buttonPanel.add(closeBtn);

        inputPanel.add(messageField, BorderLayout.CENTER);
        inputPanel.add(buttonPanel, BorderLayout.EAST);
        add(inputPanel, BorderLayout.SOUTH);

        setLocationRelativeTo(parentUI);
        
        addWindowListener(new java.awt.event.WindowAdapter() {
            @Override
            public void windowClosing(java.awt.event.WindowEvent e) {
                handleClose();
            }
        });
    }

    private void handleSendMessage() {
        String text = messageField.getText().trim();
        if (text.isEmpty()) return;

        clientService.sendTextMessage(otherUserName, text);
        addMessageToChat("You: " + text);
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
                addMessageToChat("[ERROR] Microphone not supported");
                return;
            }
            
            microphone = (TargetDataLine) AudioSystem.getLine(info);
            microphone.open(format);
            microphone.start();
            
            audioBuffer = new ByteArrayOutputStream();
            isRecording = true;
            voiceBtn.setText("Stop & Send");
            voiceBtn.setBackground(Color.RED);
            addMessageToChat("[VOICE] Recording...");
            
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
            addMessageToChat("[ERROR] Failed to start recording: " + e.getMessage());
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
            // Add playback button for sender's own voice message
            final byte[] finalAudioData = audioData.clone();
            addOwnVoiceMessage(finalAudioData);
            
            clientService.sendVoiceMessage(otherUserName, audioData);
        }
    }

    private void addOwnVoiceMessage(byte[] audioData) {
        SwingUtilities.invokeLater(() -> {
            try {
                JButton playBtn = new JButton("Play (Your voice)");
                playBtn.addActionListener(e -> playAudio(audioData));
                
                chatArea.getDocument().insertString(chatArea.getDocument().getLength(), 
                    "[You sent voice message] ", null);
                chatArea.insertComponent(playBtn);
                chatArea.getDocument().insertString(chatArea.getDocument().getLength(), "\n", null);
                chatArea.setCaretPosition(chatArea.getDocument().getLength());
            } catch (Exception e) {
                addMessageToChat("[ERROR] Failed to add voice message: " + e.getMessage());
            }
        });
    }

    private void handleClose() {
        parentUI.closePrivateChat(otherUserName);
        dispose();
    }

    public void addMessageToChat(String message) {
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
                addMessageToChat("[ERROR] Failed to display image: " + e.getMessage());
            }
        });
    }

    public void addFileToChat(String filePath, String fileName) {
        SwingUtilities.invokeLater(() -> {
            try {
                String linkText = "[" + fileName + "] (Click to open)";
                fileLinks.put(linkText, filePath);
                
                chatArea.getDocument().insertString(chatArea.getDocument().getLength(), 
                    linkText + "\n", null);
                chatArea.setCaretPosition(chatArea.getDocument().getLength());
            } catch (BadLocationException e) {
                e.printStackTrace();
            }
        });
    }

    public void addVoiceMessage(String sender, byte[] audioData) {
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
                addMessageToChat("[ERROR] Failed to add voice message: " + e.getMessage());
            }
        });
    }

    private void playAudio(byte[] audioData) {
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
                addMessageToChat("[ERROR] Failed to play audio: " + e.getMessage());
            }
        }).start();
    }

    private void openFile(String filePath) {
        try {
            File file = new File(filePath);
            if (file.exists()) {
                if (Desktop.isDesktopSupported()) {
                    Desktop.getDesktop().open(file);
                } else {
                    addMessageToChat("[ERROR] Cannot open file on this system");
                }
            } else {
                addMessageToChat("[ERROR] File not found: " + filePath);
            }
        } catch (Exception e) {
            addMessageToChat("[ERROR] Failed to open file: " + e.getMessage());
        }
    }

    public String getOtherUserName() {
        return otherUserName;
    }

    public void bringToFront() {
        SwingUtilities.invokeLater(() -> {
            setVisible(true);
            toFront();
            requestFocus();
            messageField.requestFocus();
        });
    }
}
