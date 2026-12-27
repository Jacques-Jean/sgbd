package be.hepl.eolien.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;
import java.util.List;

/**
 * Reponse JSON complete de GET /scada/mesures.
 */
public record MesuresResponse(
        @JsonProperty("date_debut") LocalDateTime dateDebut,
        @JsonProperty("date_fin") LocalDateTime dateFin,
        @JsonProperty("nb_releves") int nbReleves,
        List<MesureScada> releves
) {
}
