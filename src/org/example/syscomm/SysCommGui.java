package org.example.syscomm;

import javax.swing.*;
import javax.swing.text.*;
import java.awt.*;
import java.awt.event.*;
import java.io.*;
import java.util.Base64;
import javax.imageio.ImageIO;
import java.awt.image.BufferedImage;
import javax.sound.sampled.*;

public class SysCommGui extends JFrame {
    private final SysCommClient client;
    private final JTextPane messagePane = new JTextPane();
    private final StyledDocument doc;
    private final JTextField inputField = new JTextField(30);
    private final DefaultListModel<String> clientListModel = new DefaultListModel<>();
    private final JList<String> clientList = new JList<>(clientListModel);
    private String selectedClient = null;

    // Audio recording
    private TargetDataLine targetLine;
    private boolean isRecording = false;
    private ByteArrayOutputStream audioOutputStream;

    public SysCommGui(String host, int port, String name) {
        super("SysComm - " + name);
        this.client = new SysCommClient(host, port, name);
        this.doc = messagePane.getStyledDocument();

        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setSize(900, 600);
        setLayout(new BorderLayout());

        messagePane.setEditable(false);
        messagePane.setFont(new Font("Monospaced", Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(messagePane);

        JPanel rightPanel = new JPanel(new BorderLayout());
        rightPanel.setPreferredSize(new Dimension(200, 0));
        rightPanel.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        JLabel clientsLabel = new JLabel("Clients connectés:", SwingConstants.CENTER);
        clientsLabel.setFont(new Font("Arial", Font.BOLD, 12));
        rightPanel.add(clientsLabel, BorderLayout.NORTH);

        clientList.setSelectionMode(ListSelectionModel.SINGLE_SELECTION);
        clientList.setFont(new Font("Arial", Font.PLAIN, 12));
        clientList.setBorder(BorderFactory.createLineBorder(Color.GRAY));
        JScrollPane clientScroll = new JScrollPane(clientList);
        rightPanel.add(clientScroll, BorderLayout.CENTER);

        JButton allButton = new JButton("Envoyer à TOUS");
        allButton.setFont(new Font("Arial", Font.BOLD, 11));
        allButton.setBackground(new Color(220, 220, 220));
        allButton.addActionListener(e -> {
            clientList.clearSelection();
            selectedClient = null;
        });
        rightPanel.add(allButton, BorderLayout.SOUTH);

        // La liste des clients sera mise à jour dynamiquement par le serveur
        // clientListModel.addElement("Alice");
        // clientListModel.addElement("Bob");
        // clientListModel.addElement("Carol");

        clientList.addListSelectionListener(e -> {
            if (!e.getValueIsAdjusting()) {
                selectedClient = clientList.getSelectedValue();
            }
        });

        JSplitPane splitPane = new JSplitPane(JSplitPane.HORIZONTAL_SPLIT, scroll, rightPanel);
        splitPane.setResizeWeight(0.75);
        add(splitPane, BorderLayout.CENTER);

        JPanel bottom = new JPanel(new BorderLayout());
        bottom.setBorder(BorderFactory.createEmptyBorder(5, 5, 5, 5));

        JPanel fileButtonsPanel = new JPanel(new FlowLayout(FlowLayout.LEFT, 5, 0));

        JButton sendFileButton = new JButton("Fichier");
        sendFileButton.setFont(new Font("Arial", Font.BOLD, 11));
        sendFileButton.setToolTipText("Envoyer un fichier");
        sendFileButton.addActionListener(e -> sendFile());

        JButton sendImageButton = new JButton("Image");
        sendImageButton.setFont(new Font("Arial", Font.BOLD, 11));
        sendImageButton.setToolTipText("Envoyer une image");
        sendImageButton.addActionListener(e -> sendImage());

        JButton sendVoiceButton = new JButton("Vocal");
        sendVoiceButton.setFont(new Font("Arial", Font.BOLD, 11));
        sendVoiceButton.setToolTipText("Enregistrer et envoyer un message vocal");
        sendVoiceButton.addActionListener(e -> toggleVoiceRecording(sendVoiceButton));

        fileButtonsPanel.add(sendFileButton);
        fileButtonsPanel.add(sendImageButton);
        fileButtonsPanel.add(sendVoiceButton);

        JPanel messagePanel = new JPanel(new BorderLayout(5, 0));
        messagePanel.add(fileButtonsPanel, BorderLayout.WEST);
        JLabel msgLabel = new JLabel("Message: ");
        msgLabel.setFont(new Font("Arial", Font.BOLD, 12));
        messagePanel.add(msgLabel, BorderLayout.CENTER);
        messagePanel.add(inputField, BorderLayout.EAST);

        JButton sendButton = new JButton("Envoyer");
        sendButton.setFont(new Font("Arial", Font.BOLD, 14));
        sendButton.setPreferredSize(new Dimension(120, 35));
        sendButton.setBackground(new Color(70, 130, 180));
        sendButton.setForeground(Color.WHITE);
        sendButton.setFocusPainted(false);

        bottom.add(messagePanel, BorderLayout.CENTER);
        bottom.add(sendButton, BorderLayout.EAST);
        add(bottom, BorderLayout.SOUTH);

        client.setMessageHandler(line -> SwingUtilities.invokeLater(() -> handleReceivedMessage(line)));

        ActionListener sendAction = e -> sendTextMessage();
        sendButton.addActionListener(sendAction);
        inputField.addActionListener(sendAction);

        addWindowListener(new WindowAdapter() {
            public void windowClosed(WindowEvent e) {
                client.close();
            }
        });

        new Thread(() -> {
            try {
                client.start();
            } catch (IOException ex) {
                SwingUtilities.invokeLater(() -> JOptionPane.showMessageDialog(this,
                    "Connexion impossible: " + ex.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE));
            }
        }, "SysCommClient-" + name).start();
    }

    private void sendTextMessage() {
        String msg = inputField.getText();
        if (msg == null || msg.isEmpty()) return;
        try {
            if (selectedClient == null) {
                client.sendAll(msg);
                appendText("MOI -> TOUS: " + msg + "\n", Color.BLUE);
            } else {
                client.sendTo(selectedClient, msg);
                appendText("MOI -> " + selectedClient + ": " + msg + "\n", Color.BLUE);
            }
            inputField.setText("");
        } catch (IOException ex) {
            JOptionPane.showMessageDialog(this, "Erreur: " + ex.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void sendFile() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Sélectionner un fichier");
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File file = fc.getSelectedFile();
            try {
                client.sendFile(selectedClient, file);
                String target = selectedClient == null ? "TOUS" : selectedClient;
                appendText("MOI -> " + target + ": [Fichier: " + file.getName() + "]\n", Color.BLUE);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Erreur: " + ex.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void sendImage() {
        JFileChooser fc = new JFileChooser();
        fc.setDialogTitle("Sélectionner une image");
        fc.setFileFilter(new javax.swing.filechooser.FileNameExtensionFilter(
            "Images", "png", "jpg", "jpeg", "gif"));
        if (fc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            File imageFile = fc.getSelectedFile();
            try {
                client.sendImage(selectedClient, imageFile);
                String target = selectedClient == null ? "TOUS" : selectedClient;
                appendText("MOI -> " + target + ": [Image: " + imageFile.getName() + "]\n", Color.BLUE);
                displayImage(imageFile);
            } catch (IOException ex) {
                JOptionPane.showMessageDialog(this, "Erreur: " + ex.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE);
            }
        }
    }

    private void toggleVoiceRecording(JButton sendVoiceButton) {
        isRecording = !isRecording;
        if (isRecording) {
            sendVoiceButton.setText("Arrêter");
            startVoiceRecording();
        } else {
            sendVoiceButton.setText("Vocal");
            stopVoiceRecording();
        }
    }

    private void startVoiceRecording() {
        try {
            audioOutputStream = new ByteArrayOutputStream();
            AudioFormat format = new AudioFormat(16000, 16, 1, true, true);
            DataLine.Info info = new DataLine.Info(TargetDataLine.class, format);
            targetLine = (TargetDataLine) AudioSystem.getLine(info);
            targetLine.open(format);
            targetLine.start();

            Thread recordingThread = new Thread(() -> {
                byte[] buffer = new byte[4096];
                while (isRecording) {
                    int bytesRead = targetLine.read(buffer, 0, buffer.length);
                    if (bytesRead > 0) {
                        audioOutputStream.write(buffer, 0, bytesRead);
                    }
                }
            });
            recordingThread.start();
        } catch (LineUnavailableException e) {
            e.printStackTrace();
            JOptionPane.showMessageDialog(this, "Erreur d'accès au microphone: " + e.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void stopVoiceRecording() {
        isRecording = false;
        if (targetLine != null) {
            targetLine.stop();
            targetLine.close();
        }

        byte[] audioData = audioOutputStream.toByteArray();

        try {
            String target = selectedClient == null ? "TOUS" : selectedClient;
            String audioName = "vocal_" + System.currentTimeMillis() + ".wav";

            client.sendAudio(selectedClient, audioData, audioName);
            appendText("MOI -> " + target + ": [Message vocal] ", Color.BLUE);

            // Ajouter un bouton play pour réécouter
            JButton playBtn = new JButton("▶ Écouter");
            playBtn.setFont(new Font("Arial", Font.PLAIN, 10));
            playBtn.addActionListener(e -> playAudio(audioData));
            insertComponent(playBtn);
            appendText("\n", Color.BLUE);

        } catch (IOException e) {
            JOptionPane.showMessageDialog(this, "Erreur lors de l'envoi: " + e.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE);
        }
    }

    private void handleReceivedMessage(String line) {
        if (line.startsWith("FROM:")) {
            String rest = line.substring(5);
            int idx = rest.indexOf(':');
            if (idx > 0) {
                String sender = rest.substring(0, idx);
                String message = rest.substring(idx + 1);
                appendText(sender + ": " + message + "\n", Color.BLACK);
            }
        } else if (line.startsWith("CLIENTS_LIST:")) {
            updateClientsList(line.substring(13));
        } else if (line.startsWith("FILE_FROM:")) {
            handleReceivedFile(line.substring(10));
        } else if (line.startsWith("IMAGE_FROM:")) {
            handleReceivedImage(line.substring(11));
        } else if (line.startsWith("AUDIO_FROM:")) {
            handleReceivedAudio(line.substring(11));
        } else {
            appendText(line + "\n", Color.GRAY);
        }
    }

    private void updateClientsList(String clientsData) {
        SwingUtilities.invokeLater(() -> {
            clientListModel.clear();
            if (!clientsData.isEmpty()) {
                String[] clients = clientsData.split(",");
                for (String client : clients) {
                    String trimmed = client.trim();
                    if (!trimmed.isEmpty() && !trimmed.equals(this.client.getName())) {
                        clientListModel.addElement(trimmed);
                    }
                }
            }
        });
    }

    private void handleReceivedFile(String data) {
        try {
            String[] parts = data.split(":", 4);
            if (parts.length >= 4) {
                String sender = parts[0];
                String fileName = parts[1];
                String encodedFile = parts[3];

                appendText(sender + ": [Fichier: " + fileName + "] ", Color.GREEN);

                JButton downloadBtn = new JButton("Save");
                downloadBtn.addActionListener(e -> saveFile(fileName, encodedFile));
                insertComponent(downloadBtn);
                appendText("\n", Color.BLACK);
            }
        } catch (Exception ex) {
            appendText("[Erreur fichier]\n", Color.RED);
        }
    }

    private void handleReceivedImage(String data) {
        try {
            String[] parts = data.split(":", 3);
            if (parts.length >= 3) {
                String sender = parts[0];
                String imageName = parts[1];
                String encodedImage = parts[2];

                appendText(sender + ": [Image: " + imageName + "]\n", Color.GREEN);

                byte[] imageBytes = Base64.getDecoder().decode(encodedImage);
                ByteArrayInputStream bis = new ByteArrayInputStream(imageBytes);
                BufferedImage image = ImageIO.read(bis);

                if (image != null) {
                    displayBufferedImage(image);
                }
            }
        } catch (Exception ex) {
            appendText("[Erreur image]\n", Color.RED);
        }
    }

    private void handleReceivedAudio(String data) {
        try {
            String[] parts = data.split(":", 3);
            if (parts.length >= 3) {
                String sender = parts[0];
                String audioName = parts[1];
                String encodedAudio = parts[2];

                appendText(sender + ": [Message vocal] ", Color.GREEN);

                byte[] audioBytes = Base64.getDecoder().decode(encodedAudio);

                // Ajouter un bouton play pour écouter
                JButton playBtn = new JButton("▶ Écouter");
                playBtn.setFont(new Font("Arial", Font.PLAIN, 10));
                playBtn.addActionListener(e -> playAudio(audioBytes));
                insertComponent(playBtn);
                appendText("\n", Color.GREEN);
            }
        } catch (Exception ex) {
            appendText("[Erreur audio]\n", Color.RED);
            ex.printStackTrace();
        }
    }

    private void playAudio(byte[] audioData) {
        new Thread(() -> {
            try {
                ByteArrayInputStream bis = new ByteArrayInputStream(audioData);
                AudioFormat format = new AudioFormat(16000, 16, 1, true, true);
                AudioInputStream audioStream = new AudioInputStream(bis, format, audioData.length);

                Clip clip = AudioSystem.getClip();
                clip.open(audioStream);
                clip.start();

                // Attendre la fin de la lecture
                while (!clip.isRunning()) {
                    Thread.sleep(10);
                }
                while (clip.isRunning()) {
                    Thread.sleep(10);
                }
                clip.close();
            } catch (Exception ex) {
                ex.printStackTrace();
                SwingUtilities.invokeLater(() ->
                    JOptionPane.showMessageDialog(this, "Erreur lors de la lecture: " + ex.getMessage(), "Erreur", JOptionPane.ERROR_MESSAGE)
                );
            }
        }).start();
    }

    private void displayImage(File imageFile) {
        try {
            BufferedImage image = ImageIO.read(imageFile);
            if (image != null) {
                displayBufferedImage(image);
            }
        } catch (IOException ex) {
            appendText("[Erreur]\n", Color.RED);
        }
    }

    private void displayBufferedImage(BufferedImage originalImage) {
        int maxWidth = 300;
        int maxHeight = 300;

        int width = originalImage.getWidth();
        int height = originalImage.getHeight();

        if (width > maxWidth || height > maxHeight) {
            double scale = Math.min((double) maxWidth / width, (double) maxHeight / height);
            width = (int) (width * scale);
            height = (int) (height * scale);

            Image scaledImage = originalImage.getScaledInstance(width, height, Image.SCALE_SMOOTH);
            BufferedImage resized = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB);
            Graphics2D g2d = resized.createGraphics();
            g2d.drawImage(scaledImage, 0, 0, null);
            g2d.dispose();
            originalImage = resized;
        }

        JLabel imageLabel = new JLabel(new ImageIcon(originalImage));
        imageLabel.setBorder(BorderFactory.createLineBorder(Color.GRAY, 1));
        insertComponent(imageLabel);
        appendText("\n", Color.BLACK);
    }

    private void saveFile(String fileName, String encodedFile) {
        try {
            System.out.println("Début du téléchargement du fichier: " + fileName);
            System.out.println("Taille des données encodées: " + encodedFile.length());

            byte[] fileBytes = Base64.getDecoder().decode(encodedFile);
            System.out.println("Taille du fichier décodé: " + fileBytes.length + " octets");

            // Télécharger directement dans le dossier Téléchargements
            String userHome = System.getProperty("user.home");
            File downloadsFolder = new File(userHome, "Downloads");

            // Si le dossier Downloads n'existe pas, utiliser le bureau
            if (!downloadsFolder.exists()) {
                downloadsFolder = new File(userHome, "Desktop");
            }

            // Si le dossier n'existe toujours pas, utiliser le dossier personnel
            if (!downloadsFolder.exists()) {
                downloadsFolder = new File(userHome);
            }

            File file = new File(downloadsFolder, fileName);

            // Si le fichier existe déjà, ajouter un numéro
            int counter = 1;
            String nameWithoutExt = fileName;
            String extension = "";
            int lastDot = fileName.lastIndexOf('.');
            if (lastDot > 0) {
                nameWithoutExt = fileName.substring(0, lastDot);
                extension = fileName.substring(lastDot);
            }

            while (file.exists()) {
                file = new File(downloadsFolder, nameWithoutExt + " (" + counter + ")" + extension);
                counter++;
            }

            System.out.println("Chemin de téléchargement: " + file.getAbsolutePath());

            try (FileOutputStream fos = new FileOutputStream(file)) {
                fos.write(fileBytes);
                fos.flush();
            }

            System.out.println("Fichier téléchargé avec succès!");
            JOptionPane.showMessageDialog(this,
                "Fichier téléchargé avec succès!\nChemin: " + file.getAbsolutePath(),
                "Succès",
                JOptionPane.INFORMATION_MESSAGE);

            // Optionnel: ouvrir le dossier contenant le fichier
            if (Desktop.isDesktopSupported()) {
                try {
                    Desktop.getDesktop().open(downloadsFolder);
                } catch (IOException e) {
                    // Ignorer si l'ouverture échoue
                }
            }

        } catch (IllegalArgumentException ex) {
            System.err.println("Erreur de décodage Base64: " + ex.getMessage());
            JOptionPane.showMessageDialog(this,
                "Erreur de décodage du fichier: " + ex.getMessage(),
                "Erreur",
                JOptionPane.ERROR_MESSAGE);
        } catch (IOException ex) {
            System.err.println("Erreur d'écriture du fichier: " + ex.getMessage());
            ex.printStackTrace();
            JOptionPane.showMessageDialog(this,
                "Erreur lors du téléchargement:\n" + ex.getMessage(),
                "Erreur",
                JOptionPane.ERROR_MESSAGE);
        }
    }

    private void appendText(String text, Color color) {
        try {
            SimpleAttributeSet attrs = new SimpleAttributeSet();
            StyleConstants.setForeground(attrs, color);
            doc.insertString(doc.getLength(), text, attrs);
            messagePane.setCaretPosition(doc.getLength());
        } catch (BadLocationException ex) {
            ex.printStackTrace();
        }
    }

    private void insertComponent(JComponent component) {
        try {
            messagePane.setCaretPosition(doc.getLength());
            messagePane.insertComponent(component);
        } catch (Exception ex) {
            ex.printStackTrace();
        }
    }
}
