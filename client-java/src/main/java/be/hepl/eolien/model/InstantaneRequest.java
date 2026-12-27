package be.hepl.eolien.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record InstantaneRequest(
        @JsonProperty("date_debut_fenetre")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime dateDebutFenetre,

        @JsonProperty("date_fin_fenetre")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime dateFinFenetre,

        @JsonProperty("operateur")
        String operateur,

        @JsonProperty("verdict")
        String verdict,

        @JsonProperty("commentaire")
        String commentaire,

        @JsonProperty("image_base64")
        String imageBase64
) {}