package org.example.syscommmulticast;

import javax.imageio.ImageIO;
import javax.sound.sampled.*;
import javax.swing.*;
import java.awt.*;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import java.awt.image.BufferedImage;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;

public class MulticastReceiverGUI extends JFrame {
    private final String groupAddress;
    private final int port;
    private MulticastSocket socket;
    private volatile boolean running = false;
    private final JPanel chatPanel;
    private final JScrollPane scrollPane;

    public MulticastReceiverGUI(String title, String groupAddress, int port) {
        super(title);
        this.groupAddress = groupAddress;
        this.port = port;
        this.chatPanel = new JPanel();
        this.chatPanel.setLayout(new BoxLayout(chatPanel, BoxLayout.Y_AXIS));
        this.chatPanel.setBackground(Color.WHITE);
        this.scrollPane = new JScrollPane(chatPanel);
        initUI();
    }

    private void initUI() {
        scrollPane.setPreferredSize(new Dimension(500, 600));
        add(scrollPane, BorderLayout.CENTER);
        pack();
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
    }

    public void startListening() {
        if (running) return;
        running = true;
        new Thread(() -> {
            try {
                InetAddress group = InetAddress.getByName(groupAddress);
                socket = new MulticastSocket(port);
                NetworkInterface ni = NetworkInterface.getByInetAddress(InetAddress.getLoopbackAddress());
                socket.joinGroup(new InetSocketAddress(group, port), ni);

                byte[] buf = new byte[65535];
                while (running) {
                    DatagramPacket packet = new DatagramPacket(buf, buf.length);
                    socket.receive(packet);
                    byte[] data = new byte[packet.getLength()];
                    System.arraycopy(packet.getData(), 0, data, 0, packet.getLength());
                    processData(data);
                }
            } catch (Exception e) { if (running) e.printStackTrace(); }
        }).start();
    }

    private void processData(byte[] data) {
        String head = new String(data, 0, Math.min(10, data.length), StandardCharsets.UTF_8);
        if (head.startsWith("TXT:")) {
            addItem(new JLabel("Message: " + new String(data, StandardCharsets.UTF_8).substring(4)));
        } else if (head.startsWith("IMG:")) {
            handleImage(data);
        } else if (head.startsWith("FILE:")) {
            handleFile(data);
        } else if (head.startsWith("VOICE:")) {
            handleVoice(data);
        }
    }

    private void handleVoice(byte[] data) {
        // Extract audio bytes (skipping "VOICE:")
        byte[] audioBytes = java.util.Arrays.copyOfRange(data, 6, data.length);
        
        JButton playBtn = new JButton("▶ Play Voice Message (" + (audioBytes.length / 1024) + " KB)");
        playBtn.setBackground(new Color(220, 248, 198));
        playBtn.addActionListener(e -> new Thread(() -> playAudio(audioBytes)).start());
        addItem(playBtn);
    }

    private void playAudio(byte[] audioData) {
        try {
            AudioFormat format = new AudioFormat(8000, 8, 1, true, false);
            SourceDataLine line = AudioSystem.getSourceDataLine(format);
            line.open(format);
            line.start();
            line.write(audioData, 0, audioData.length);
            line.drain();
            line.close();
        } catch (Exception e) { e.printStackTrace(); }
    }

    private void handleImage(byte[] data) {
        try {
            String str = new String(data, StandardCharsets.UTF_8);
            String name = str.split(":")[1];
            int offset = ("IMG:" + name + ":").getBytes(StandardCharsets.UTF_8).length;
            byte[] raw = java.util.Arrays.copyOfRange(data, offset, data.length);
            BufferedImage img = ImageIO.read(new ByteArrayInputStream(raw));
            ImageIcon small = new ImageIcon(img.getScaledInstance(150, -1, Image.SCALE_SMOOTH));
            ImageIcon large = new ImageIcon(img.getScaledInstance(400, -1, Image.SCALE_SMOOTH));
            JLabel lbl = new JLabel(small);
            lbl.addMouseListener(new MouseAdapter() {
                boolean zoomed = false;
                public void mouseClicked(MouseEvent e) {
                    zoomed = !zoomed;
                    lbl.setIcon(zoomed ? large : small);
                    chatPanel.revalidate();
                }
            });
            addItem(lbl);
        } catch (Exception e) {}
    }

    private void handleFile(byte[] data) {
        try {
            String str = new String(data, StandardCharsets.UTF_8);
            String name = str.split(":")[1];
            int offset = ("FILE:" + name + ":").getBytes(StandardCharsets.UTF_8).length;
            byte[] content = java.util.Arrays.copyOfRange(data, offset, data.length);
            JButton btn = new JButton("⬇ Download: " + name);
            btn.addActionListener(e -> {
                JFileChooser jfc = new JFileChooser();
                if (jfc.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
                    try { Files.write(jfc.getSelectedFile().toPath(), content); } catch (Exception ex) {}
                }
            });
            addItem(btn);
        } catch (Exception e) {}
    }

    private void addItem(Component c) {
        SwingUtilities.invokeLater(() -> {
            chatPanel.add(Box.createRigidArea(new Dimension(0, 10)));
            chatPanel.add(c); chatPanel.revalidate();
            scrollPane.getVerticalScrollBar().setValue(scrollPane.getVerticalScrollBar().getMaximum());
        });
    }

    public void stopListening() { running = false; if (socket != null) socket.close(); }
}