package be.hepl.eolien.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.LocalDateTime;

/**
 * Indicateurs agreges calcules par Oracle via GET /scada/stats.
 */
public record StatsScada(
        @JsonProperty("date_debut") LocalDateTime dateDebut,
        @JsonProperty("date_fin") LocalDateTime dateFin,
        @JsonProperty("nb_releves") int nbReleves,
        @JsonProperty("puissance_nominale_kw") double puissanceNominaleKw,
        @JsonProperty("energie_produite_kwh") double energieProduiteKwh,
        @JsonProperty("facteur_charge_pct") double facteurChargePct,
        @JsonProperty("ecart_moyen_kw") double ecartMoyenKw,
        @JsonProperty("ecart_absolu_moyen_kw") double ecartAbsoluMoyenKw,
        @JsonProperty("vitesse_vent_moyenne_ms") double vitesseVentMoyenneMs
) {
}
