package be.hepl.eolien.service;

/**
 * Exception metier levee lors d'un echec d'appel a l'API ORDS SCADA.
 */
public class ScadaApiException extends Exception {

    private final int statusCode;

    public ScadaApiException(int statusCode, String message) {
        super(message);
        this.statusCode = statusCode;
    }

    public ScadaApiException(int statusCode, String message, Throwable cause) {
        super(message, cause);
        this.statusCode = statusCode;
    }

    public int getStatusCode() {
        return statusCode;
    }
}
