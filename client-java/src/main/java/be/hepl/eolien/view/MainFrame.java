package be.hepl.eolien.view;

import be.hepl.eolien.model.JourDisponible;
import be.hepl.eolien.model.MesureScada;
import be.hepl.eolien.model.StatsScada;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JSpinner;
import javax.swing.JTextField;
import javax.swing.SpinnerNumberModel;
import javax.swing.SwingConstants;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridLayout;
import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/**
 * Fenetre principale Swing separant strictement la vue de la logique metier/reseau.
 */
public class MainFrame extends JFrame {

    private static final DateTimeFormatter WINDOW_FMT = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final DecimalFormat df;

    private final JTextField apiUrlField;
    private final JComboBox<JourDisponible> jourCombo;
    private final JSpinner dureeSpinner;
    private final JButton refreshJoursBtn;
    private final JButton loadBtn;

    private final ScadaChartPanel chartPanel;
    private final WindRosePanel windRosePanel;

    private final JLabel energieValueLabel;
    private final JLabel facteurValueLabel;
    private final JLabel ecartValueLabel;

    private final JButton startBtn;
    private final JButton pauseResumeBtn;
    private final JButton resetBtn;
    private final JComboBox<Integer> speedCombo;
    private final JButton snapshotBtn;

    private final JLabel windowLabel;
    private final JLabel progressLabel;
    private final JLabel statusLabel;

    public MainFrame(String initialApiUrl) {
        super("Supervision Éolienne SCADA — Phase 4 (ORDS + JFreeChart + Instantanés)");
        setDefaultCloseOperation(JFrame.DISPOSE_ON_CLOSE);
        setLayout(new BorderLayout(8, 8));

        DecimalFormatSymbols symbols = new DecimalFormatSymbols(Locale.FRANCE);
        symbols.setGroupingSeparator(' ');
        symbols.setDecimalSeparator(',');
        this.df = new DecimalFormat("#,##0.00", symbols);

        // ----- Barre haute : URL API + selection periode -----
        JPanel northContainer = new JPanel(new GridLayout(2, 1, 0, 2));
        northContainer.setBorder(BorderFactory.createEmptyBorder(8, 10, 0, 10));

        JPanel apiBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        apiBar.add(new JLabel("API ORDS :"));
        this.apiUrlField = new JTextField(initialApiUrl, 40);
        apiBar.add(apiUrlField);
        this.refreshJoursBtn = new JButton("Actualiser journées");
        apiBar.add(refreshJoursBtn);

        JPanel filterBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 8, 2));
        filterBar.add(new JLabel("Date de début :"));
        this.jourCombo = new JComboBox<>();
        jourCombo.setPrototypeDisplayValue(new JourDisponible(java.time.LocalDate.of(2018, 12, 31), 144));
        filterBar.add(jourCombo);

        filterBar.add(new JLabel("Durée (jours) :"));
        this.dureeSpinner = new JSpinner(new SpinnerNumberModel(1, 1, 7, 1));
        filterBar.add(dureeSpinner);

        this.loadBtn = new JButton("Charger");
        filterBar.add(loadBtn);

        northContainer.add(apiBar);
        northContainer.add(filterBar);
        add(northContainer, BorderLayout.NORTH);

        // ----- Centre : graphique double axe + rose des vents (bonus) -----
        JPanel centerPanel = new JPanel(new BorderLayout(10, 0));
        centerPanel.setBorder(BorderFactory.createEmptyBorder(0, 10, 0, 10));
        this.chartPanel = new ScadaChartPanel();
        this.windRosePanel = new WindRosePanel();
        centerPanel.add(chartPanel, BorderLayout.CENTER);
        centerPanel.add(windRosePanel, BorderLayout.EAST);
        add(centerPanel, BorderLayout.CENTER);

        // ----- Bas : 3 KPI (calcules par Oracle) + controles rejeu + statut -----
        JPanel southContainer = new JPanel(new BorderLayout(0, 6));
        southContainer.setBorder(BorderFactory.createEmptyBorder(4, 10, 10, 10));

        JPanel kpiPanel = new JPanel(new GridLayout(1, 3, 12, 0));
        this.energieValueLabel = createKpiValueLabel();
        this.facteurValueLabel = createKpiValueLabel();
        this.ecartValueLabel = createKpiValueLabel();
        kpiPanel.add(createKpiCard("Énergie produite (depuis début)", energieValueLabel));
        kpiPanel.add(createKpiCard("Facteur de charge", facteurValueLabel));
        kpiPanel.add(createKpiCard("Écart moyen (réel − théorique)", ecartValueLabel));

        JPanel controlBar = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        this.startBtn = new JButton("Démarrer");
        this.pauseResumeBtn = new JButton("Pause");
        this.resetBtn = new JButton("Réinitialiser");
        controlBar.add(startBtn);
        controlBar.add(pauseResumeBtn);
        controlBar.add(resetBtn);

        controlBar.add(new JLabel("Rafraîchissement (ms) :"));
        this.speedCombo = new JComboBox<>(new Integer[]{200, 500, 1000});
        speedCombo.setSelectedItem(1000);
        controlBar.add(speedCombo);

        controlBar.add(Box.createHorizontalStrut(10));
        this.snapshotBtn = new JButton("Prendre un instantané");
        snapshotBtn.setToolTipText("Capture le graphique affiché en PNG et l'archive dans Oracle");
        controlBar.add(snapshotBtn);

        this.windowLabel = new JLabel("Fenêtre : —");
        this.progressLabel = new JLabel("Relevés : 0 / 0");
        this.statusLabel = new JLabel("Initialisation...");
        statusLabel.setForeground(new Color(44, 62, 80));

        JPanel statusBar = new JPanel(new BorderLayout(12, 0));
        statusBar.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createMatteBorder(1, 0, 0, 0, new Color(215, 220, 225)),
                BorderFactory.createEmptyBorder(5, 4, 0, 4)
        ));
        statusBar.add(windowLabel, BorderLayout.WEST);
        statusBar.add(progressLabel, BorderLayout.CENTER);
        statusBar.add(statusLabel, BorderLayout.EAST);

        southContainer.add(kpiPanel, BorderLayout.NORTH);
        southContainer.add(controlBar, BorderLayout.CENTER);
        southContainer.add(statusBar, BorderLayout.SOUTH);
        add(southContainer, BorderLayout.SOUTH);

        pack();
        setMinimumSize(getSize());
        setLocationRelativeTo(null);
    }

    private static JLabel createKpiValueLabel() {
        JLabel label = new JLabel("—", SwingConstants.CENTER);
        label.setFont(new Font(Font.SANS_SERIF, Font.BOLD, 18));
        label.setForeground(new Color(25, 65, 115));
        return label;
    }

    private static JPanel createKpiCard(String title, JLabel valueLabel) {
        JPanel card = new JPanel(new BorderLayout(0, 4));
        card.setBackground(new Color(246, 248, 251));
        card.setBorder(BorderFactory.createCompoundBorder(
                BorderFactory.createLineBorder(new Color(210, 218, 226)),
                BorderFactory.createEmptyBorder(8, 12, 8, 12)
        ));
        JLabel titleLabel = new JLabel(title, SwingConstants.CENTER);
        titleLabel.setFont(new Font(Font.SANS_SERIF, Font.PLAIN, 12));
        titleLabel.setForeground(new Color(90, 98, 108));
        card.add(titleLabel, BorderLayout.NORTH);
        card.add(valueLabel, BorderLayout.CENTER);
        return card;
    }

    public void setJoursDisponibles(List<JourDisponible> jours) {
        jourCombo.removeAllItems();
        for (JourDisponible j : jours) {
            jourCombo.addItem(j);
        }
        if (!jours.isEmpty()) {
            jourCombo.setSelectedIndex(0);
        }
    }

    public void updateWindowData(List<MesureScada> fenetre, LocalDateTime debut, LocalDateTime fin, int displayedEnd, int total) {
        chartPanel.updateWindow(fenetre);
        windRosePanel.updateWindow(fenetre);
        windowLabel.setText("Fenêtre : " + debut.format(WINDOW_FMT) + " → " + fin.format(WINDOW_FMT));
        progressLabel.setText("Relevés : " + displayedEnd + " / " + total);
    }

    public void updateStats(StatsScada stats) {
        energieValueLabel.setText(df.format(stats.energieProduiteKwh()) + " kWh");
        facteurValueLabel.setText(df.format(stats.facteurChargePct()) + " %");
        String prefix = stats.ecartMoyenKw() > 0 ? "+" : "";
        ecartValueLabel.setText(prefix + df.format(stats.ecartMoyenKw()) + " kW");
    }

    public void clearStatsAndChart() {
        chartPanel.clearData();
        windRosePanel.clearData();
        energieValueLabel.setText("—");
        facteurValueLabel.setText("—");
        ecartValueLabel.setText("—");
        windowLabel.setText("Fenêtre : —");
        progressLabel.setText("Relevés : 0 / 0");
    }

    public void setStatus(String status) {
        statusLabel.setText(status);
    }

    public void showErrorDialog(String message) {
        JOptionPane.showMessageDialog(this, message, "Erreur API SCADA", JOptionPane.ERROR_MESSAGE);
    }

    public void showInfoDialog(String title, String message) {
        JOptionPane.showMessageDialog(this, message, title, JOptionPane.INFORMATION_MESSAGE);
    }

    public String getApiUrlInput() {
        return apiUrlField.getText();
    }

    public JourDisponible getSelectedJour() {
        return (JourDisponible) jourCombo.getSelectedItem();
    }

    public int getSelectedDureeJours() {
        return (Integer) dureeSpinner.getValue();
    }

    public int getRefreshIntervalMs() {
        Integer selected = (Integer) speedCombo.getSelectedItem();
        return selected == null ? 1000 : selected;
    }

    public JButton getRefreshJoursBtn() {
        return refreshJoursBtn;
    }

    public JButton getLoadBtn() {
        return loadBtn;
    }

    public JButton getStartBtn() {
        return startBtn;
    }

    public JButton getPauseResumeBtn() {
        return pauseResumeBtn;
    }

    public JButton getResetBtn() {
        return resetBtn;
    }

    public JComboBox<Integer> getSpeedCombo() {
        return speedCombo;
    }

    public JButton getSnapshotBtn() {
        return snapshotBtn;
    }

    public ScadaChartPanel getChartPanel() {
        return chartPanel;
    }
}