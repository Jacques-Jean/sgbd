package be.hepl.eolien;

import be.hepl.eolien.controller.SupervisionController;
import be.hepl.eolien.service.ScadaApiClient;
import be.hepl.eolien.view.MainFrame;

import javax.swing.SwingUtilities;
import javax.swing.UIManager;

/**
 * Point d'entree de l'application desktop Java (Phase 3).
 */
public class Main {

    public static void main(String[] args) {
        SwingUtilities.invokeLater(() -> {
            try {
                UIManager.setLookAndFeel(UIManager.getSystemLookAndFeelClassName());
            } catch (Exception ignored) {
                // Conserve le Look & Feel par defaut
            }

            ScadaApiClient apiClient = new ScadaApiClient();
            MainFrame frame = new MainFrame(apiClient.getBaseUrl());
            SupervisionController controller = new SupervisionController(frame, apiClient);

            frame.setVisible(true);
            controller.init();
        });
    }
}
