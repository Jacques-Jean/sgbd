package be.hepl.eolien.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDate;

/**
 * Une journee disponible dans scada_mesures (retournee par GET /scada/jours).
 */
public record JourDisponible(
        LocalDate jour,
        @JsonProperty("nb_releves") int nbReleves
) {
    @Override
    public String toString() {
        return String.format("%s (%d relevés)", jour, nbReleves);
    }
}
