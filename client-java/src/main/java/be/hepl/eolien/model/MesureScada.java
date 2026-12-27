package be.hepl.eolien.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;

/**
 * Un releve SCADA au pas de 10 minutes (retourne par GET /scada/mesures).
 */
public record MesureScada(
        @JsonProperty("date_heure") LocalDateTime dateHeure,
        @JsonProperty("puissance_active_kw") double puissanceActiveKw,
        @JsonProperty("vitesse_vent_ms") double vitesseVentMs,
        @JsonProperty("puissance_theorique_kw") double puissanceTheoriqueKw,
        @JsonProperty("direction_vent_deg") double directionVentDeg,
        @JsonProperty("classe_vent") Integer classeVent,
        @JsonProperty("borne_inf_kw") Double borneInfKw,
        @JsonProperty("borne_sup_kw") Double borneSupKw,
        @JsonProperty("seuil_exploitable") String seuilExploitable,
        @JsonProperty("hors_bande") String horsBande
) {
}
