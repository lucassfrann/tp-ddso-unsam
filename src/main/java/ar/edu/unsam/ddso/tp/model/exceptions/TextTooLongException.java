package ar.edu.unsam.ddso.tp.model.exceptions;

/**
 * A text field is longer than its column allows. Checked by the entity, so the client gets a 400
 * instead of a database error (500).
 */
public class TextTooLongException extends DomainException {

    public TextTooLongException(String field, int maxLength) {
        super("The " + field + " must be at most " + maxLength + " characters");
    }
}
