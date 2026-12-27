package be.hepl.eolien.service;

import be.hepl.eolien.model.InstantaneRequest;
import be.hepl.eolien.model.InstantaneResponse;
import be.hepl.eolien.model.JourDisponible;
import be.hepl.eolien.model.JoursResponse;
import be.hepl.eolien.model.MesuresResponse;
import be.hepl.eolien.model.StatsScada;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.io.IOException;
import java.io.InputStream;
import java.net.ConnectException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.net.http.HttpTimeoutException;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Properties;

/**
 * Client HTTP REST (java.net.http.HttpClient) consommant l'API ORDS SCADA (GET / POST).
 */
public class ScadaApiClient {

    private static final String DEFAULT_BASE_URL = "http://localhost:8080/ords/supervision/scada";
    private static final DateTimeFormatter ISO_FORMATTER = DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss");
    private static final Duration REQUEST_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration POST_REQUEST_TIMEOUT = Duration.ofSeconds(15);

    private final HttpClient httpClient;
    private final ObjectMapper objectMapper;
    private volatile String baseUrl;

    public ScadaApiClient() {
        this(resolveInitialBaseUrl());
    }

    public ScadaApiClient(String baseUrl) {
        this.httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        this.objectMapper = new ObjectMapper()
                .registerModule(new JavaTimeModule())
                .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS)
                .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public void setBaseUrl(String baseUrl) {
        this.baseUrl = normalizeBaseUrl(baseUrl);
    }

    public List<JourDisponible> fetchJours() throws ScadaApiException {
        String body = getJson(baseUrl + "/jours");
        try {
            JoursResponse response = objectMapper.readValue(body, JoursResponse.class);
            if (response.jours() == null) {
                return List.of();
            }
            return response.jours();
        } catch (IOException ex) {
            throw new ScadaApiException(0, "Réponse JSON invalide pour /jours : " + ex.getMessage(), ex);
        }
    }

    public MesuresResponse fetchMesures(LocalDateTime debut, LocalDateTime fin) throws ScadaApiException {
        String url = buildPeriodUrl("/mesures", debut, fin);
        String body = getJson(url);
        try {
            return objectMapper.readValue(body, MesuresResponse.class);
        } catch (IOException ex) {
            throw new ScadaApiException(0, "Réponse JSON invalide pour /mesures : " + ex.getMessage(), ex);
        }
    }

    public StatsScada fetchStats(LocalDateTime debut, LocalDateTime fin) throws ScadaApiException {
        String url = buildPeriodUrl("/stats", debut, fin);
        String body = getJson(url);
        try {
            return objectMapper.readValue(body, StatsScada.class);
        } catch (IOException ex) {
            throw new ScadaApiException(0, "Réponse JSON invalide pour /stats : " + ex.getMessage(), ex);
        }
    }

    public InstantaneResponse postInstantane(InstantaneRequest payload) throws ScadaApiException {
        String jsonBody;
        try {
            jsonBody = objectMapper.writeValueAsString(payload);
        } catch (IOException ex) {
            throw new ScadaApiException(0, "Impossible de sérialiser l'instantané en JSON : " + ex.getMessage(), ex);
        }

        String url = baseUrl + "/instantanes";
        String body = sendHttp(url, "POST", jsonBody, POST_REQUEST_TIMEOUT, 201, 200);
        try {
            return objectMapper.readValue(body, InstantaneResponse.class);
        } catch (IOException ex) {
            throw new ScadaApiException(0, "Réponse JSON invalide pour POST /instantanes : " + ex.getMessage(), ex);
        }
    }

    private String buildPeriodUrl(String endpoint, LocalDateTime debut, LocalDateTime fin) {
        String d1 = URLEncoder.encode(debut.format(ISO_FORMATTER), StandardCharsets.UTF_8);
        String d2 = URLEncoder.encode(fin.format(ISO_FORMATTER), StandardCharsets.UTF_8);
        return baseUrl + endpoint + "?date_debut=" + d1 + "&date_fin=" + d2;
    }

    private String getJson(String fullUrl) throws ScadaApiException {
        return sendHttp(fullUrl, "GET", null, REQUEST_TIMEOUT, 200);
    }

    private String sendHttp(
            String fullUrl,
            String method,
            String jsonBody,
            Duration timeout,
            int... acceptedCodes
    ) throws ScadaApiException {
        HttpResponse<String> response;
        try {
            HttpRequest.Builder builder = HttpRequest.newBuilder()
                    .uri(URI.create(fullUrl))
                    .timeout(timeout)
                    .header("Accept", "application/json");

            if ("POST".equals(method)) {
                builder.header("Content-Type", "application/json; charset=UTF-8")
                        .POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8));
            } else {
                builder.GET();
            }

            response = httpClient.send(builder.build(), HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        } catch (ConnectException ex) {
            throw new ScadaApiException(
                    0,
                    "Serveur ORDS inaccessible sur " + baseUrl + ".\n"
                            + "Vérifiez que la VM Oracle/ORDS est démarrée et que le port 8080 est redirigé.",
                    ex
            );
        } catch (HttpTimeoutException ex) {
            throw new ScadaApiException(0, "Délai d'attente dépassé lors de l'appel à ORDS.", ex);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ScadaApiException(0, "Requête interrompue.", ex);
        } catch (IllegalArgumentException ex) {
            throw new ScadaApiException(0, "URL API invalide : " + fullUrl, ex);
        } catch (IOException ex) {
            throw new ScadaApiException(0, "Erreur réseau : " + ex.getMessage(), ex);
        }

        int code = response.statusCode();
        String body = response.body() == null ? "" : response.body();

        for (int accepted : acceptedCodes) {
            if (code == accepted) {
                return body;
            }
        }

        String apiMessage = extractErrorMessage(body);
        if (apiMessage != null && !apiMessage.isBlank()) {
            throw new ScadaApiException(code, "Erreur HTTP " + code + " : " + apiMessage);
        }
        throw new ScadaApiException(code, "Erreur HTTP " + code + " renvoyée par ORDS.");
    }

    private String extractErrorMessage(String body) {
        if (body.isBlank()) {
            return null;
        }
        try {
            JsonNode node = objectMapper.readTree(body);
            if (node.hasNonNull("erreur")) {
                return node.get("erreur").asText();
            }
            if (node.hasNonNull("message")) {
                return node.get("message").asText();
            }
        } catch (IOException ignored) {
            // Corps non JSON (ex: erreur proxy ou HTML)
        }
        return null;
    }

    private static String resolveInitialBaseUrl() {
        String sysProp = System.getProperty("scada.api.base");
        if (sysProp != null && !sysProp.isBlank()) {
            return sysProp.trim();
        }
        Properties props = new Properties();
        try (InputStream in = ScadaApiClient.class.getResourceAsStream("/config.properties")) {
            if (in != null) {
                props.load(in);
                String configured = props.getProperty("scada.api.base");
                if (configured != null && !configured.isBlank()) {
                    return configured.trim();
                }
            }
        } catch (IOException ignored) {
            // Utilise la valeur par defaut
        }
        return DEFAULT_BASE_URL;
    }

    private static String normalizeBaseUrl(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        String trimmed = raw.trim();
        while (trimmed.endsWith("/")) {
            trimmed = trimmed.substring(0, trimmed.length() - 1);
        }
        return trimmed;
    }
}