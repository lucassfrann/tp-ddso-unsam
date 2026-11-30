package ar.edu.unsam.ddso.tp.exception;

/**
 * Thrown by a service when the request itself is incomplete or malformed (for example, a required
 * id is missing). It is not a business rule: it is translated to HTTP 400 by the
 * GlobalExceptionHandler.
 */
public class InvalidRequestException extends RuntimeException {

    public InvalidRequestException(String message) {
        super(message);
    }
}
