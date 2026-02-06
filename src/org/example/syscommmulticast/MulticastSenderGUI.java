package org.example.syscommmulticast;

import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class MulticastSenderGUI extends JFrame {
    private final InetAddress group;
    private final int port;
    private MulticastSocket socket;
    private final JPanel chatPanel = new JPanel();
    private final JScrollPane scrollPane = new JScrollPane(chatPanel);
    private final JTextField msgInput = new JTextField(20);
    
    private TargetDataLine microphone;
    private volatile boolean isRecording = false;
    private ByteArrayOutputStream voiceBuffer;

    public MulticastSenderGUI(String title, String groupAddr, int port) throws Exception {
        super(title);
        this.group = InetAddress.getByName(groupAddr);
        this.port = port;
        this.socket = new MulticastSocket();
        socket.setLoopbackMode(true);
        socket.setNetworkInterface(NetworkInterface.getByInetAddress(InetAddress.getLoopbackAddress()));

        chatPanel.setLayout(new BoxLayout(chatPanel, BoxLayout.Y_AXIS));
        chatPanel.setBackground(Color.WHITE);
        initUI();
    }

    private void initUI() {
        JPanel bottom = new JPanel(new GridLayout(3, 1));
        
        JButton btnSend = new JButton("Send");
        JPanel textRow = new JPanel(new BorderLayout());
        textRow.add(msgInput, BorderLayout.CENTER); textRow.add(btnSend, BorderLayout.EAST);

        JButton btnImg = new JButton("📷 Image");
        JButton btnFile = new JButton("📁 File");
        JPanel fileRow = new JPanel(); fileRow.add(btnImg); fileRow.add(btnFile);

        JButton btnStart = new JButton("🎤 Start Recording");
        JButton btnStop = new JButton("🛑 Stop & Send");
        btnStop.setEnabled(false);
        JPanel voiceRow = new JPanel(); voiceRow.add(btnStart); voiceRow.add(btnStop);

        btnSend.addActionListener(e -> sendText(msgInput.getText()));
        btnImg.addActionListener(e -> selectAndSend("IMG"));
        btnFile.addActionListener(e -> selectAndSend("FILE"));

        btnStart.addActionListener(e -> {
            isRecording = true;
            voiceBuffer = new ByteArrayOutputStream();
            btnStart.setEnabled(false);
            btnStop.setEnabled(true);
            btnStart.setText("🔴 Recording...");
            new Thread(this::recordVoiceTask).start();
        });

        btnStop.addActionListener(e -> {
            isRecording = false;
            btnStart.setEnabled(true);
            btnStop.setEnabled(false);
            btnStart.setText("🎤 Start Recording");
            sendVoiceMessage();
        });

        bottom.add(textRow); bottom.add(fileRow); bottom.add(voiceRow);
        add(scrollPane, BorderLayout.CENTER); add(bottom, BorderLayout.SOUTH);
        setSize(500, 600);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);
    }

    private void recordVoiceTask() {
        try {
            AudioFormat format = new AudioFormat(8000, 8, 1, true, false);
            microphone = AudioSystem.getTargetDataLine(format);
            microphone.open(format);
            microphone.start();
            byte[] data = new byte[1024];
            while (isRecording) {
                int numRead = microphone.read(data, 0, data.length);
                voiceBuffer.write(data, 0, numRead);
            }
            microphone.stop();
            microphone.close();
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void sendVoiceMessage() {
        try {
            byte[] audioData = voiceBuffer.toByteArray();
            if (audioData.length == 0) return;

            ByteArrayOutputStream baos = new ByteArrayOutputStream();
            baos.write("VOICE:".getBytes(StandardCharsets.UTF_8));
            baos.write(audioData);
            byte[] fullPacket = baos.toByteArray();

            // Note: If voice is > 64KB, you'd need fragmentation logic like the images.
            socket.send(new DatagramPacket(fullPacket, fullPacket.length, group, port));
            addItem(new JLabel("🎤 You sent a voice message (" + (audioData.length/1024) + " KB)"));
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void sendText(String txt) {
        if (txt.isEmpty()) return;
        try {
            byte[] d = ("TXT:" + txt).getBytes(StandardCharsets.UTF_8);
            socket.send(new DatagramPacket(d, d.length, group, port));
            addItem(new JLabel("You: " + txt));
            msgInput.setText("");
        } catch (Exception e) {}
    }

    private void selectAndSend(String type) {
        JFileChooser jfc = new JFileChooser();
        if (jfc.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            new Thread(() -> {
                try {
                    File f = jfc.getSelectedFile();
                    byte[] content = Files.readAllBytes(f.toPath());
                    byte[] header = (type + ":" + f.getName() + ":").getBytes(StandardCharsets.UTF_8);
                    ByteArrayOutputStream baos = new ByteArrayOutputStream();
                    baos.write(header); baos.write(content);
                    byte[] full = baos.toByteArray();
                    socket.send(new DatagramPacket(full, full.length, group, port));

                    if (type.equals("IMG")) {
                        ImageIcon icon = new ImageIcon(ImageIO.read(new ByteArrayInputStream(content)).getScaledInstance(150, -1, Image.SCALE_SMOOTH));
                        addItem(new JLabel("Sent Image:", icon, JLabel.LEFT));
                    } else {
                        addItem(new JLabel("Sent File: " + f.getName()));
                    }
                } catch (Exception ex) {}
            }).start();
        }
    }

    private void addItem(Component c) {
        SwingUtilities.invokeLater(() -> {
            chatPanel.add(c); chatPanel.revalidate();
            scrollPane.getVerticalScrollBar().setValue(scrollPane.getVerticalScrollBar().getMaximum());
        });
    }
}