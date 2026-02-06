package org.example.syscomm;

import javax.swing.*;
import java.awt.*;

/**
 * Lance le serveur avec interface graphique et permet de saisir les noms des clients à démarrer.
 */
public class SysCommGuiRunnerWithServerGui {
    public static void main(String[] args) throws Exception {
        final int port = 23421;
        final String host = "127.0.0.1";

        // Démarrer l'interface graphique du serveur
        SwingUtilities.invokeLater(() -> {
            SysCommServerGui serverGui = new SysCommServerGui(port);
            serverGui.setLocation(50, 50);
            serverGui.setVisible(true);
        });

        // Attendre un peu que le serveur démarre
        Thread.sleep(1000);

        // Afficher une boîte de dialogue pour saisir les noms des clients
        SwingUtilities.invokeLater(() -> {
            JTextField namesField = new JTextField("Alice, Bob, Carol");
            
            JPanel panel = new JPanel();
            panel.setLayout(new BoxLayout(panel, BoxLayout.Y_AXIS));
            panel.add(new JLabel("Saisissez les noms des clients à lancer (séparés par des virgules) :"));
            panel.add(Box.createVerticalStrut(10));
            panel.add(namesField);

            int result = JOptionPane.showConfirmDialog(
                null,
                panel,
                "Lancement des clients",
                JOptionPane.OK_CANCEL_OPTION,
                JOptionPane.QUESTION_MESSAGE
            );

            if (result == JOptionPane.OK_OPTION) {
                String input = namesField.getText();
                if (input != null && !input.trim().isEmpty()) {
                    // Séparer les noms par des virgules
                    String[] names = input.split(",");
                    
                    int xOffset = 100;
                    int yOffset = 600;

                    for (String name : names) {
                        String trimmedName = name.trim();
                        if (!trimmedName.isEmpty()) {
                            SysCommGui clientGui = new SysCommGui(host, port, trimmedName);
                            clientGui.setLocation(xOffset, yOffset);
                            clientGui.setVisible(true);
                            
                            // Décalage basique des fenêtres pour ne pas qu'elles se superposent
                            xOffset += 300;
                            if (xOffset > 1000) {
                                xOffset = 100;
                                yOffset -= 200;
                            }
                        }
                    }
                }
            }
        });
    }
}