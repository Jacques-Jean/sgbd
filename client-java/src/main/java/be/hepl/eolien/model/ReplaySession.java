package be.hepl.eolien.model;

import java.time.LocalDateTime;
import java.util.List;

/**
 * Etat metier du rejeu par fenetre glissante (36 releves = 6 heures).
 * Aucun import graphique ou reseau.
 */
public class ReplaySession {

    public static final int DEFAULT_WINDOW_SIZE = 36;

    private final List<MesureScada> mesures;
    private final LocalDateTime debutPeriode;
    private final int windowSize;
    private int startIndex;

    public ReplaySession(List<MesureScada> mesures, LocalDateTime debutPeriode, int windowSize) {
        if (mesures == null || mesures.isEmpty()) {
            throw new IllegalArgumentException("La liste des mesures ne peut pas être vide.");
        }
        if (debutPeriode == null) {
            throw new IllegalArgumentException("La date de début de période est obligatoire.");
        }
        if (windowSize <= 0) {
            throw new IllegalArgumentException("La taille de fenêtre doit être strictement positive.");
        }
        this.mesures = List.copyOf(mesures);
        this.debutPeriode = debutPeriode;
        this.windowSize = windowSize;
        this.startIndex = 0;
    }

    public int getEndIndex() {
        return Math.min(startIndex + windowSize - 1, mesures.size() - 1);
    }

    public List<MesureScada> getFenetreCourante() {
        return mesures.subList(startIndex, getEndIndex() + 1);
    }

    public boolean hasNext() {
        return getEndIndex() < mesures.size() - 1;
    }

    public boolean avancer() {
        if (!hasNext()) {
            return false;
        }
        startIndex++;
        return true;
    }

    public void reset() {
        startIndex = 0;
    }

    public LocalDateTime getDebutPeriode() {
        return debutPeriode;
    }

    public LocalDateTime getDebutCourant() {
        return mesures.get(startIndex).dateHeure();
    }

    public LocalDateTime getFinCourante() {
        return mesures.get(getEndIndex()).dateHeure();
    }

    public int getStartIndex() {
        return startIndex;
    }

    public int getDisplayedEndCount() {
        return getEndIndex() + 1;
    }

    public int getTotalCount() {
        return mesures.size();
    }

    public int getWindowSize() {
        return windowSize;
    }
}
