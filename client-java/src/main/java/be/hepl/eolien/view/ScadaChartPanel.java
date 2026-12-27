package be.hepl.eolien.view;

import be.hepl.eolien.model.MesureScada;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.DateAxis;
import org.jfree.chart.axis.NumberAxis;
import org.jfree.chart.axis.ValueAxis;
import org.jfree.chart.plot.DatasetRenderingOrder;
import org.jfree.chart.plot.XYPlot;
import org.jfree.chart.renderer.xy.XYDifferenceRenderer;
import org.jfree.chart.renderer.xy.XYLineAndShapeRenderer;
import org.jfree.data.time.Minute;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;

import javax.swing.JPanel;
import java.awt.BasicStroke;
import java.awt.BorderLayout;
import java.awt.Color;
import java.awt.Dimension;
import java.awt.geom.Ellipse2D;
import java.awt.image.BufferedImage;
import java.text.SimpleDateFormat;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Graphique JFreeChart a double axe Y :
 * - Axe gauche (kW)  : bande adaptative, puissance active mesuree, puissance theorique, points hors bande
 * - Axe droit (m/s)  : vitesse du vent
 */
public class ScadaChartPanel extends JPanel {

    private static final Color COLOR_ACTIVE = new Color(25, 118, 210);
    private static final Color COLOR_THEORY = new Color(230, 126, 34);
    private static final Color COLOR_WIND = new Color(39, 174, 96);
    private static final Color COLOR_BAND_FILL = new Color(76, 175, 80, 42);
    private static final Color COLOR_BAND_LINE = new Color(76, 175, 80, 110);
    private static final Color COLOR_OUT_OF_BAND = new Color(211, 47, 47);

    private final TimeSeries activePowerSeries;
    private final TimeSeries theoreticalPowerSeries;
    private final TimeSeries windSpeedSeries;
    private final TimeSeries borneSupSeries;
    private final TimeSeries borneInfSeries;
    private final TimeSeries horsBandeSeries;
    private final JFreeChart chart;

    private LocalDateTime lastFirstTimestamp;
    private LocalDateTime lastLastTimestamp;
    private boolean autoFitOnNextUpdate = true;

    public ScadaChartPanel() {
        super(new BorderLayout());

        this.activePowerSeries = new TimeSeries("Puissance mesurée (kW)");
        this.theoreticalPowerSeries = new TimeSeries("Puissance théorique (kW)");
        this.windSpeedSeries = new TimeSeries("Vitesse du vent (m/s)");
        this.borneSupSeries = new TimeSeries("Bande normale");
        this.borneInfSeries = new TimeSeries("Borne inf.");
        this.horsBandeSeries = new TimeSeries("Hors bande");

        TimeSeriesCollection bandDataset = new TimeSeriesCollection();
        bandDataset.addSeries(borneSupSeries);
        bandDataset.addSeries(borneInfSeries);

        TimeSeriesCollection powerDataset = new TimeSeriesCollection();
        powerDataset.addSeries(activePowerSeries);
        powerDataset.addSeries(theoreticalPowerSeries);

        TimeSeriesCollection windDataset = new TimeSeriesCollection();
        windDataset.addSeries(windSpeedSeries);

        TimeSeriesCollection horsBandeDataset = new TimeSeriesCollection();
        horsBandeDataset.addSeries(horsBandeSeries);

        this.chart = ChartFactory.createTimeSeriesChart(
                "Supervision éolienne — Puissance & Vent (fenêtre 6 h)",
                "Temps",
                "Puissance (kW)",
                bandDataset,
                true,
                true,
                false
        );
        chart.setBackgroundPaint(Color.WHITE);

        XYPlot plot = chart.getXYPlot();
        plot.setBackgroundPaint(new Color(250, 251, 252));
        plot.setDomainGridlinePaint(new Color(220, 224, 230));
        plot.setRangeGridlinePaint(new Color(220, 224, 230));
        plot.setDatasetRenderingOrder(DatasetRenderingOrder.FORWARD);

        DateAxis domainAxis = (DateAxis) plot.getDomainAxis();
        domainAxis.setDateFormatOverride(new SimpleDateFormat("dd/MM HH:mm"));

        // Axe gauche (0) : puissance (kW)
        NumberAxis powerAxis = (NumberAxis) plot.getRangeAxis();
        powerAxis.setAutoRangeIncludesZero(true);

        // Dataset 0 (fond, axe kW) : bande adaptative [borne_inf, borne_sup]
        XYDifferenceRenderer bandRenderer = new XYDifferenceRenderer(COLOR_BAND_FILL, COLOR_BAND_FILL, false);
        bandRenderer.setSeriesPaint(0, COLOR_BAND_LINE);
        bandRenderer.setSeriesPaint(1, COLOR_BAND_LINE);
        bandRenderer.setSeriesStroke(0, new BasicStroke(1.0f));
        bandRenderer.setSeriesStroke(1, new BasicStroke(1.0f));
        bandRenderer.setSeriesVisibleInLegend(1, false);
        bandRenderer.setRoundXCoordinates(true);
        plot.setDataset(0, bandDataset);
        plot.setRenderer(0, bandRenderer);
        plot.mapDatasetToRangeAxis(0, 0);

        // Dataset 1 (axe droit m/s) : vitesse du vent
        NumberAxis windAxis = new NumberAxis("Vitesse du vent (m/s)");
        windAxis.setAutoRangeIncludesZero(true);
        windAxis.setLabelPaint(COLOR_WIND.darker());
        windAxis.setTickLabelPaint(COLOR_WIND.darker());
        plot.setRangeAxis(1, windAxis);

        XYLineAndShapeRenderer windRenderer = new XYLineAndShapeRenderer(true, false);
        windRenderer.setSeriesPaint(0, COLOR_WIND);
        windRenderer.setSeriesStroke(0, new BasicStroke(1.6f));
        plot.setDataset(1, windDataset);
        plot.setRenderer(1, windRenderer);
        plot.mapDatasetToRangeAxis(1, 1);

        // Dataset 2 (axe kW) : puissance mesuree et puissance theorique
        XYLineAndShapeRenderer powerRenderer = new XYLineAndShapeRenderer(true, true);
        powerRenderer.setDefaultShapesVisible(false);
        powerRenderer.setSeriesPaint(0, COLOR_ACTIVE);
        powerRenderer.setSeriesStroke(0, new BasicStroke(2.2f));
        powerRenderer.setSeriesPaint(1, COLOR_THEORY);
        powerRenderer.setSeriesStroke(
                1,
                new BasicStroke(2.0f, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND,
                        1.0f, new float[]{6.0f, 4.0f}, 0.0f)
        );
        plot.setDataset(2, powerDataset);
        plot.setRenderer(2, powerRenderer);
        plot.mapDatasetToRangeAxis(2, 0);

        // Dataset 3 (devant, axe kW) : releves hors bande
        XYLineAndShapeRenderer alertRenderer = new XYLineAndShapeRenderer(false, true);
        alertRenderer.setSeriesPaint(0, COLOR_OUT_OF_BAND);
        alertRenderer.setSeriesShape(0, new Ellipse2D.Double(-4.0, -4.0, 8.0, 8.0));
        alertRenderer.setDrawOutlines(true);
        alertRenderer.setUseOutlinePaint(true);
        alertRenderer.setSeriesOutlinePaint(0, Color.WHITE);
        alertRenderer.setSeriesOutlineStroke(0, new BasicStroke(1.0f));
        plot.setDataset(3, horsBandeDataset);
        plot.setRenderer(3, alertRenderer);
        plot.mapDatasetToRangeAxis(3, 0);

        ChartPanel chartPanel = new ChartPanel(chart);
        chartPanel.setPreferredSize(new Dimension(780, 440));
        chartPanel.setMouseWheelEnabled(true);
        add(chartPanel, BorderLayout.CENTER);
    }

    public void updateWindow(List<MesureScada> fenetre) {
        if (fenetre == null || fenetre.isEmpty()) {
            clearData();
            return;
        }

        LocalDateTime newFirst = fenetre.get(0).dateHeure();
        LocalDateTime newLast = fenetre.get(fenetre.size() - 1).dateHeure();
        boolean isNewPeriod = autoFitOnNextUpdate
                || lastFirstTimestamp == null
                || lastLastTimestamp == null
                || newFirst.isBefore(lastFirstTimestamp)
                || newFirst.isAfter(lastLastTimestamp);

        activePowerSeries.setNotify(false);
        theoreticalPowerSeries.setNotify(false);
        windSpeedSeries.setNotify(false);
        borneSupSeries.setNotify(false);
        borneInfSeries.setNotify(false);
        horsBandeSeries.setNotify(false);

        try {
            activePowerSeries.clear();
            theoreticalPowerSeries.clear();
            windSpeedSeries.clear();
            borneSupSeries.clear();
            borneInfSeries.clear();
            horsBandeSeries.clear();

            LocalDateTime prev = null;
            for (MesureScada m : fenetre) {
                LocalDateTime curr = m.dateHeure();
                // Coupe visuellement les courbes et la bande s'il y a un trou (> 10 minutes)
                if (prev != null && Duration.between(prev, curr).toMinutes() > 10) {
                    Minute gap = toMinute(prev.plusMinutes(10));
                    activePowerSeries.addOrUpdate(gap, (Number) null);
                    theoreticalPowerSeries.addOrUpdate(gap, (Number) null);
                    windSpeedSeries.addOrUpdate(gap, (Number) null);
                    borneSupSeries.addOrUpdate(gap, (Number) null);
                    borneInfSeries.addOrUpdate(gap, (Number) null);
                }

                Minute t = toMinute(curr);
                activePowerSeries.addOrUpdate(t, m.puissanceActiveKw());
                theoreticalPowerSeries.addOrUpdate(t, m.puissanceTheoriqueKw());
                windSpeedSeries.addOrUpdate(t, m.vitesseVentMs());
                borneSupSeries.addOrUpdate(t, m.borneSupKw());
                borneInfSeries.addOrUpdate(t, m.borneInfKw());

                if ("O".equals(m.horsBande())) {
                    horsBandeSeries.addOrUpdate(t, m.puissanceActiveKw());
                }
                prev = curr;
            }
        } finally {
            activePowerSeries.setNotify(true);
            theoreticalPowerSeries.setNotify(true);
            windSpeedSeries.setNotify(true);
            borneSupSeries.setNotify(true);
            borneInfSeries.setNotify(true);
            horsBandeSeries.setNotify(true);
        }

        lastFirstTimestamp = newFirst;
        lastLastTimestamp = newLast;
        autoFitOnNextUpdate = false;

        if (isNewPeriod) {
            resetView();
        }
    }

    /**
     * Reactive l'auto-cadrage sur l'axe temporel (X) et tous les axes Y (kW et m/s).
     */
    public void resetView() {
        XYPlot plot = chart.getXYPlot();
        chart.setNotify(false);
        try {
            ValueAxis domainAxis = plot.getDomainAxis();
            if (domainAxis != null) {
                domainAxis.setAutoRange(true);
            }
            for (int i = 0; i < plot.getRangeAxisCount(); i++) {
                ValueAxis rangeAxis = plot.getRangeAxis(i);
                if (rangeAxis != null) {
                    rangeAxis.setAutoRange(true);
                }
            }
        } finally {
            chart.setNotify(true);
        }
    }

    public void clearData() {
        activePowerSeries.clear();
        theoreticalPowerSeries.clear();
        windSpeedSeries.clear();
        borneSupSeries.clear();
        borneInfSeries.clear();
        horsBandeSeries.clear();
        lastFirstTimestamp = null;
        lastLastTimestamp = null;
        autoFitOnNextUpdate = true;
        resetView();
    }

    /**
     * Utilisable directement en Phase 4 pour l'export PNG -> Base64 -> POST ORDS.
     */
    public BufferedImage captureChartImage(int width, int height) {
        return chart.createBufferedImage(width, height);
    }

    public JFreeChart getChart() {
        return chart;
    }

    private static Minute toMinute(LocalDateTime dt) {
        return new Minute(dt.getMinute(), dt.getHour(), dt.getDayOfMonth(), dt.getMonthValue(), dt.getYear());
    }
}