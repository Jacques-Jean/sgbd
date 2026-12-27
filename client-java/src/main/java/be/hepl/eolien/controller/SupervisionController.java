package be.hepl.eolien.controller;

import be.hepl.eolien.model.InstantaneRequest;
import be.hepl.eolien.model.InstantaneResponse;
import be.hepl.eolien.model.JourDisponible;
import be.hepl.eolien.model.MesuresResponse;
import be.hepl.eolien.model.ReplaySession;
import be.hepl.eolien.model.StatsScada;
import be.hepl.eolien.service.ScadaApiClient;
import be.hepl.eolien.service.ScadaApiException;
import be.hepl.eolien.view.MainFrame;
import be.hepl.eolien.view.SnapshotDialog;

import javax.imageio.ImageIO;
import javax.swing.SwingUtilities;
import javax.swing.SwingWorker;
import java.awt.event.WindowAdapter;
import java.awt.event.WindowEvent;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.net.URI;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Orchestration concurrente entre la Vue Swing, le Modele (ReplaySession)
 * et le client REST ORDS. Aucun appel reseau ne s'execute dans l'EDT.
 */
public class SupervisionController {

    private static final int SNAPSHOT_WIDTH = 1200;
    private static final int SNAPSHOT_HEIGHT = 650;

    private final MainFrame view;
    private final ScadaApiClient apiClient;

    private final ScheduledExecutorService scheduler;
    private final ExecutorService statsExecutor;
    private final AtomicLong generation = new AtomicLong(0);
    private final AtomicBoolean statsInFlight = new AtomicBoolean(false);

    private ScheduledFuture<?> replayTask;
    private ReplaySession session;
    private boolean playing = false;
    private boolean paused = false;
    private boolean snapshotInFlight = false;

    public SupervisionController(MainFrame view, ScadaApiClient apiClient) {
        this.view = view;
        this.apiClient = apiClient;
        this.scheduler = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "scada-replay-scheduler");
            t.setDaemon(true);
            return t;
        });
        this.statsExecutor = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "scada-stats-worker");
            t.setDaemon(true);
            return t;
        });

        bindListeners();
        updateButtons();
    }

    public void init() {
        loadJoursAsync();
    }

    private void bindListeners() {
        view.getRefreshJoursBtn().addActionListener(e -> loadJoursAsync());
        view.getLoadBtn().addActionListener(e -> loadSelectedPeriodAsync());
        view.getStartBtn().addActionListener(e -> startReplay());
        view.getPauseResumeBtn().addActionListener(e -> togglePauseResume());
        view.getResetBtn().addActionListener(e -> resetReplay());
        view.getSpeedCombo().addActionListener(e -> onSpeedChanged());
        view.getSnapshotBtn().addActionListener(e -> captureAndSendSnapshot());

        view.addWindowListener(new WindowAdapter() {
            @Override
            public void windowClosing(WindowEvent e) {
                shutdown();
            }
        });
    }

    private void loadJoursAsync() {
        stopReplayInternal();
        generation.incrementAndGet();
        apiClient.setBaseUrl(view.getApiUrlInput());

        view.getRefreshJoursBtn().setEnabled(false);
        view.getLoadBtn().setEnabled(false);
        view.setStatus("Chargement des journées...");

        new SwingWorker<List<JourDisponible>, Void>() {
            @Override
            protected List<JourDisponible> doInBackground() throws Exception {
                return apiClient.fetchJours();
            }

            @Override
            protected void done() {
                view.getRefreshJoursBtn().setEnabled(true);
                try {
                    List<JourDisponible> jours = get();
                    view.setJoursDisponibles(jours);
                    if (jours.isEmpty()) {
                        view.setStatus("Aucune journée disponible");
                        view.showErrorDialog("L'API n'a renvoyé aucune journée disponible.");
                    } else {
                        view.setStatus(jours.size() + " journées chargées — prêt");
                    }
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    view.setStatus("Erreur de connexion ORDS");
                    view.showErrorDialog(extractCauseMessage(ex));
                } finally {
                    updateButtons();
                }
            }
        }.execute();
    }

    private void loadSelectedPeriodAsync() {
        JourDisponible jour = view.getSelectedJour();
        if (jour == null) {
            view.showErrorDialog("Veuillez d'abord charger et sélectionner une date de début disponible.");
            return;
        }

        int duree = view.getSelectedDureeJours();
        if (duree < 1 || duree > 7) {
            view.showErrorDialog("La durée doit être comprise entre 1 et 7 jours.");
            return;
        }

        stopReplayInternal();
        final long currentGen = generation.incrementAndGet();
        apiClient.setBaseUrl(view.getApiUrlInput());

        LocalDateTime debut = jour.jour().atStartOfDay();
        LocalDateTime fin = jour.jour().plusDays(duree - 1L).atTime(23, 59, 59);

        view.getLoadBtn().setEnabled(false);
        view.getStartBtn().setEnabled(false);
        view.getPauseResumeBtn().setEnabled(false);
        view.getResetBtn().setEnabled(false);
        view.getSnapshotBtn().setEnabled(false);
        view.setStatus("Récupération des mesures...");

        new SwingWorker<LoadResult, Void>() {
            @Override
            protected LoadResult doInBackground() throws Exception {
                MesuresResponse mesuresResp = apiClient.fetchMesures(debut, fin);
                if (mesuresResp.releves() == null || mesuresResp.releves().isEmpty()) {
                    throw new ScadaApiException(404, "Aucun relevé trouvé pour la période demandée.");
                }
                ReplaySession newSession = new ReplaySession(
                        mesuresResp.releves(),
                        debut,
                        ReplaySession.DEFAULT_WINDOW_SIZE
                );
                StatsScada initialStats = apiClient.fetchStats(
                        newSession.getDebutPeriode(),
                        newSession.getFinCourante()
                );
                return new LoadResult(newSession, initialStats);
            }

            @Override
            protected void done() {
                if (currentGen != generation.get()) {
                    return;
                }
                try {
                    LoadResult res = get();
                    session = res.session();
                    view.updateWindowData(
                            session.getFenetreCourante(),
                            session.getDebutCourant(),
                            session.getFinCourante(),
                            session.getDisplayedEndCount(),
                            session.getTotalCount()
                    );
                    view.updateStats(res.initialStats());
                    view.setStatus("Prêt (" + session.getTotalCount() + " relevés chargés)");
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                } catch (ExecutionException ex) {
                    session = null;
                    view.clearStatsAndChart();
                    view.setStatus("Erreur de chargement");
                    view.showErrorDialog(extractCauseMessage(ex));
                } finally {
                    updateButtons();
                }
            }
        }.execute();
    }

    private void captureAndSendSnapshot() {
        if (session == null || snapshotInFlight) {
            return;
        }

        // Met automatiquement le rejeu en pause pour figer exactement la fenêtre capturée
        if (playing && !paused) {
            paused = true;
            cancelReplayTask();
            view.setStatus("En pause (capture d'instantané)");
            updateButtons();
        }

        final LocalDateTime debutFenetre = session.getDebutCourant();
        final LocalDateTime finFenetre = session.getFinCourante();
        final BufferedImage chartImage = view.getChartPanel().captureChartImage(SNAPSHOT_WIDTH, SNAPSHOT_HEIGHT);

        final byte[] pngBytes;
        try {
            pngBytes = encodePng(chartImage);
        } catch (IOException ex) {
            view.showErrorDialog("Impossible d'encoder le graphique en PNG : " + ex.getMessage());
            return;
        }

        SnapshotDialog dialog = new SnapshotDialog(view, chartImage, pngBytes.length, debutFenetre, finFenetre);
        Optional<SnapshotDialog.FormData> formOpt = dialog.showDialog();
        if (formOpt.isEmpty()) {
            return;
        }

        SnapshotDialog.FormData form = formOpt.get();
        apiClient.setBaseUrl(view.getApiUrlInput());
        final String targetBaseUrl = apiClient.getBaseUrl();

        snapshotInFlight = true;
        view.setStatus("Envoi de l'instantané vers Oracle...");
        updateButtons();

        new SwingWorker<InstantaneResponse, Void>() {
            @Override
            protected InstantaneResponse doInBackground() throws Exception {
                String imageBase64 = Base64.getEncoder().encodeToString(pngBytes);
                InstantaneRequest payload = new InstantaneRequest(
                        debutFenetre,
                        finFenetre,
                        form.operateur(),
                        form.verdict(),
                        form.commentaire(),
                        imageBase64
                );
                return apiClient.postInstantane(payload);
            }

            @Override
            protected void done() {
                snapshotInFlight = false;
                try {
                    InstantaneResponse saved = get();
                    String fullImageUrl = resolveImageUrl(targetBaseUrl, saved.urlImage());
                    view.setStatus("Instantané #" + saved.idInstantane() + " archivé");
                    String msg = String.format(
                            Locale.FRANCE,
                            "Instantané archivé avec succès dans Oracle.\n\n"
                                    + "ID : %d\n"
                                    + "Opérateur : %s\n"
                                    + "Verdict : %s\n"
                                    + "Taille PNG : %.1f Ko (%d octets)\n"
                                    + "URL image : %s",
                            saved.idInstantane(),
                            saved.operateur(),
                            saved.verdict(),
                            saved.tailleOctets() / 1024.0,
                            saved.tailleOctets(),
                            fullImageUrl
                    );
                    view.showInfoDialog("Instantané enregistré", msg);
                } catch (InterruptedException ex) {
                    Thread.currentThread().interrupt();
                    view.setStatus("Envoi interrompu");
                } catch (ExecutionException ex) {
                    view.setStatus("Échec archivage instantané");
                    view.showErrorDialog(extractCauseMessage(ex));
                } finally {
                    updateButtons();
                }
            }
        }.execute();
    }

    private void startReplay() {
        if (session == null) {
            return;
        }
        if (!session.hasNext()) {
            session.reset();
            renderCurrentWindow();
            requestStatsAsync(session.getDebutPeriode(), session.getFinCourante(), generation.get(), true);
        }
        playing = true;
        paused = false;
        scheduleReplayTask();
        view.setStatus("Rejeu en cours...");
        updateButtons();
    }

    private void togglePauseResume() {
        if (!playing) {
            return;
        }
        paused = !paused;
        if (paused) {
            cancelReplayTask();
            view.setStatus("En pause");
        } else {
            scheduleReplayTask();
            view.setStatus("Rejeu en cours...");
        }
        updateButtons();
    }

    private void resetReplay() {
        if (session == null) {
            return;
        }
        stopReplayInternal();
        final long currentGen = generation.incrementAndGet();
        session.reset();
        renderCurrentWindow();
        view.setStatus("Réinitialisé");
        requestStatsAsync(session.getDebutPeriode(), session.getFinCourante(), currentGen, true);
        updateButtons();
    }

    private void onSpeedChanged() {
        if (playing && !paused) {
            scheduleReplayTask();
        }
    }

    private void scheduleReplayTask() {
        cancelReplayTask();
        int intervalMs = Math.min(1000, Math.max(100, view.getRefreshIntervalMs()));
        final long currentGen = generation.get();
        replayTask = scheduler.scheduleAtFixedRate(
                () -> onReplayTick(currentGen),
                intervalMs,
                intervalMs,
                TimeUnit.MILLISECONDS
        );
    }

    private void onReplayTick(long tickGen) {
        if (tickGen != generation.get()) {
            return;
        }
        SwingUtilities.invokeLater(() -> {
            if (tickGen != generation.get() || !playing || paused || session == null) {
                return;
            }
            if (!session.hasNext()) {
                finishReplay(tickGen);
                return;
            }
            session.avancer();
            renderCurrentWindow();

            boolean isFinal = !session.hasNext();
            requestStatsAsync(session.getDebutPeriode(), session.getFinCourante(), tickGen, isFinal);

            if (isFinal) {
                finishReplay(tickGen);
            }
        });
    }

    private void finishReplay(long tickGen) {
        if (tickGen != generation.get()) {
            return;
        }
        stopReplayInternal();
        view.setStatus("Terminé");
        updateButtons();
    }

    private void renderCurrentWindow() {
        view.updateWindowData(
                session.getFenetreCourante(),
                session.getDebutCourant(),
                session.getFinCourante(),
                session.getDisplayedEndCount(),
                session.getTotalCount()
        );
    }

    private void requestStatsAsync(LocalDateTime debut, LocalDateTime fin, long reqGen, boolean forceFinal) {
        if (!forceFinal && !statsInFlight.compareAndSet(false, true)) {
            return;
        }
        if (forceFinal) {
            statsInFlight.set(true);
        }

        statsExecutor.submit(() -> {
            try {
                if (reqGen != generation.get()) {
                    return;
                }
                StatsScada stats = apiClient.fetchStats(debut, fin);
                SwingUtilities.invokeLater(() -> {
                    if (reqGen == generation.get()) {
                        view.updateStats(stats);
                    }
                });
            } catch (ScadaApiException ex) {
                if (forceFinal) {
                    SwingUtilities.invokeLater(() -> {
                        if (reqGen == generation.get()) {
                            view.setStatus("Erreur calcul stats");
                            view.showErrorDialog(ex.getMessage());
                        }
                    });
                }
            } finally {
                statsInFlight.set(false);
            }
        });
    }

    private void stopReplayInternal() {
        playing = false;
        paused = false;
        cancelReplayTask();
    }

    private void cancelReplayTask() {
        if (replayTask != null) {
            replayTask.cancel(false);
            replayTask = null;
        }
    }

    private void updateButtons() {
        boolean hasSession = session != null;
        view.getLoadBtn().setEnabled(view.getSelectedJour() != null);
        view.getStartBtn().setEnabled(hasSession && !playing);
        view.getPauseResumeBtn().setEnabled(hasSession && playing);
        view.getPauseResumeBtn().setText(paused ? "Reprendre" : "Pause");
        view.getResetBtn().setEnabled(hasSession);
        view.getSnapshotBtn().setEnabled(hasSession && !snapshotInFlight);
    }

    private void shutdown() {
        generation.incrementAndGet();
        stopReplayInternal();
        scheduler.shutdownNow();
        statsExecutor.shutdownNow();
    }

    private static byte[] encodePng(BufferedImage image) throws IOException {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream()) {
            if (!ImageIO.write(image, "png", baos)) {
                throw new IOException("Encodeur PNG indisponible.");
            }
            return baos.toByteArray();
        }
    }

    private static String resolveImageUrl(String baseUrl, String urlImage) {
        if (urlImage == null || urlImage.isBlank()) {
            return "—";
        }
        try {
            return URI.create(baseUrl).resolve(urlImage).toString();
        } catch (IllegalArgumentException ex) {
            return urlImage;
        }
    }

    private static String extractCauseMessage(ExecutionException ex) {
        Throwable cause = ex.getCause();
        if (cause instanceof ScadaApiException apiEx) {
            return apiEx.getMessage();
        }
        if (cause != null && cause.getMessage() != null && !cause.getMessage().isBlank()) {
            return cause.getMessage();
        }
        return "Erreur inattendue : " + ex.getMessage();
    }

    private record LoadResult(ReplaySession session, StatsScada initialStats) {
    }
}