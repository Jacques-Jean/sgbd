package be.hepl.eolien.model;

import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonProperty;

import java.time.LocalDateTime;

public record InstantaneResponse(
        @JsonProperty("id_instantane")
        long idInstantane,

        @JsonProperty("date_debut_fenetre")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime dateDebutFenetre,

        @JsonProperty("date_fin_fenetre")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime dateFinFenetre,

        @JsonProperty("date_capture")
        @JsonFormat(pattern = "yyyy-MM-dd'T'HH:mm:ss")
        LocalDateTime dateCapture,

        @JsonProperty("operateur")
        String operateur,

        @JsonProperty("verdict")
        String verdict,

        @JsonProperty("taille_octets")
        long tailleOctets,

        @JsonProperty("url_image")
        String urlImage
) {}