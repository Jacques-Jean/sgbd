package be.hepl.eolien.view;

import javax.swing.*;
import javax.swing.border.EmptyBorder;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Optional;

public class SnapshotDialog extends JDialog {

    public record FormData(String operateur, String verdict, String commentaire) {}

    private static final String[] VERDICTS = {"NORMAL", "À SURVEILLER", "DÉFAUT"};
    private static final DateTimeFormatter DISPLAY_FMT =
            DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final JTextField operateurField = new JTextField(25);
    private final JComboBox<String> verdictCombo = new JComboBox<>(VERDICTS);
    private final JTextArea commentaireArea = new JTextArea(4, 30);
    private FormData result;

    public SnapshotDialog(
            Window owner,
            BufferedImage previewImage,
            int pngByteLength,
            LocalDateTime debutFenetre,
            LocalDateTime finFenetre
    ) {
        super(owner, "Enregistrer un instantané PNG", ModalityType.APPLICATION_MODAL);
        setDefaultCloseOperation(DISPOSE_ON_CLOSE);

        JPanel root = new JPanel(new BorderLayout(12, 12));
        root.setBorder(new EmptyBorder(12, 12, 12, 12));

        // Aperçu miniature du graphique capturé
        JPanel previewPanel = new JPanel(new BorderLayout(4, 4));
        previewPanel.setBorder(BorderFactory.createTitledBorder("Aperçu de la capture"));
        JLabel imgLabel = new JLabel(new ImageIcon(createThumbnail(previewImage, 540, 280)));
        imgLabel.setHorizontalAlignment(SwingConstants.CENTER);
        previewPanel.add(imgLabel, BorderLayout.CENTER);

        String infoTxt = String.format(
                Locale.FRANCE,
                "%d × %d px — %.1f Ko (PNG)",
                previewImage.getWidth(),
                previewImage.getHeight(),
                pngByteLength / 1024.0
        );
        JLabel sizeLabel = new JLabel(infoTxt, SwingConstants.RIGHT);
        sizeLabel.setFont(sizeLabel.getFont().deriveFont(Font.PLAIN, 11f));
        previewPanel.add(sizeLabel, BorderLayout.SOUTH);

        root.add(previewPanel, BorderLayout.NORTH);

        // Formulaire d'expertise
        JPanel form = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.anchor = GridBagConstraints.WEST;

        // Ligne 0 : fenêtre capturée (lecture seule)
        gbc.gridx = 0;
        gbc.gridy = 0;
        form.add(new JLabel("Fenêtre capturée :"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        String fenetreTxt = debutFenetre.format(DISPLAY_FMT) + " → " + finFenetre.format(DISPLAY_FMT);
        JTextField fenetreField = new JTextField(fenetreTxt);
        fenetreField.setEditable(false);
        form.add(fenetreField, gbc);

        // Ligne 1 : opérateur
        gbc.gridx = 0;
        gbc.gridy = 1;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(new JLabel("Opérateur * :"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        form.add(operateurField, gbc);

        // Ligne 2 : verdict
        gbc.gridx = 0;
        gbc.gridy = 2;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(new JLabel("Verdict * :"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.weightx = 1.0;
        form.add(verdictCombo, gbc);

        // Ligne 3 : commentaire
        gbc.gridx = 0;
        gbc.gridy = 3;
        gbc.anchor = GridBagConstraints.NORTHWEST;
        gbc.fill = GridBagConstraints.NONE;
        gbc.weightx = 0.0;
        form.add(new JLabel("Commentaire :"), gbc);
        gbc.gridx = 1;
        gbc.fill = GridBagConstraints.BOTH;
        gbc.weightx = 1.0;
        gbc.weighty = 1.0;
        commentaireArea.setLineWrap(true);
        commentaireArea.setWrapStyleWord(true);
        form.add(new JScrollPane(commentaireArea), gbc);

        root.add(form, BorderLayout.CENTER);

        // Boutons d'action
        JPanel buttons = new JPanel(new FlowLayout(FlowLayout.RIGHT, 8, 0));
        JButton cancelBtn = new JButton("Annuler");
        JButton saveBtn = new JButton("Envoyer vers Oracle");

        cancelBtn.addActionListener(e -> dispose());
        saveBtn.addActionListener(e -> onSubmit());

        buttons.add(cancelBtn);
        buttons.add(saveBtn);
        root.add(buttons, BorderLayout.SOUTH);

        setContentPane(root);
        pack();
        setResizable(false);
        setLocationRelativeTo(owner);
        SwingUtilities.invokeLater(operateurField::requestFocusInWindow);
    }

    private void onSubmit() {
        String operateur = operateurField.getText().trim();
        if (operateur.isEmpty()) {
            JOptionPane.showMessageDialog(
                    this,
                    "Veuillez saisir le nom de l'opérateur.",
                    "Champ obligatoire",
                    JOptionPane.WARNING_MESSAGE
            );
            operateurField.requestFocusInWindow();
            return;
        }
        if (operateur.length() > 100) {
            JOptionPane.showMessageDialog(
                    this,
                    "Le nom de l'opérateur ne doit pas dépasser 100 caractères.",
                    "Valeur trop longue",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }

        String commentaire = commentaireArea.getText().trim();
        if (commentaire.length() > 2000) {
            JOptionPane.showMessageDialog(
                    this,
                    "Le commentaire ne doit pas dépasser 2000 caractères.",
                    "Valeur trop longue",
                    JOptionPane.WARNING_MESSAGE
            );
            return;
        }

        String verdict = (String) verdictCombo.getSelectedItem();
        result = new FormData(operateur, verdict, commentaire.isEmpty() ? null : commentaire);
        dispose();
    }

    public Optional<FormData> showDialog() {
        setVisible(true);
        return Optional.ofNullable(result);
    }

    private static BufferedImage createThumbnail(BufferedImage src, int maxW, int maxH) {
        double scale = Math.min((double) maxW / src.getWidth(), (double) maxH / src.getHeight());
        scale = Math.min(scale, 1.0);
        int targetW = Math.max(1, (int) Math.round(src.getWidth() * scale));
        int targetH = Math.max(1, (int) Math.round(src.getHeight() * scale));

        BufferedImage thumb = new BufferedImage(targetW, targetH, BufferedImage.TYPE_INT_ARGB);
        Graphics2D g2 = thumb.createGraphics();
        try {
            g2.setRenderingHint(
                    RenderingHints.KEY_INTERPOLATION,
                    RenderingHints.VALUE_INTERPOLATION_BILINEAR
            );
            g2.drawImage(src, 0, 0, targetW, targetH, null);
        } finally {
            g2.dispose();
        }
        return thumb;
    }
}