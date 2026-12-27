package be.hepl.eolien.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Reponse JSON complete de GET /scada/jours.
 */
public record JoursResponse(
        @JsonProperty("nb_jours") int nbJours,
        List<JourDisponible> jours
) {
}
