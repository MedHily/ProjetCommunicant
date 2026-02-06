package org.example.syscommmulticast;
import javax.swing.*;

public class AppMain {
    public static void main(String[] args) {
        String g = "230.0.0.1"; int p = 4446;
        JFrame f = new JFrame("App Launcher");
        f.setLayout(new java.awt.FlowLayout());
        JButton s = new JButton("New Sender");
        JButton r = new JButton("New Receiver");
        s.addActionListener(e -> { try { new MulticastSenderGUI("Sender", g, p).setVisible(true); } catch(Exception ex){} });
        r.addActionListener(e -> { MulticastReceiverGUI rec = new MulticastReceiverGUI("Receiver", g, p); rec.setVisible(true); rec.startListening(); });
        f.add(s); f.add(r); f.setSize(300, 100); f.setDefaultCloseOperation(3); f.setVisible(true);
    }
}