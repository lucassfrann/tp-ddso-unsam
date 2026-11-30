package ar.edu.unsam.ddso.tp.model;

import ar.edu.unsam.ddso.tp.model.exceptions.PieceNameRequiredException;
import ar.edu.unsam.ddso.tp.model.exceptions.TextTooLongException;
import jakarta.persistence.CascadeType;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.OneToMany;
import jakarta.persistence.Table;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "pieces")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Piece {

    public static final int MAX_NAME_LENGTH = 255;
    public static final int MAX_DESCRIPTION_LENGTH = 255;

    // Only the id has a setter (the in-memory repository assigns it). A piece is created only
    // through create, so the name rule cannot be bypassed.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter
    private Long id;

    @Column(nullable = false, length = MAX_NAME_LENGTH)
    private String name;

    /** Date the piece was loaded into the system (not the date of the physical material). */
    @Column(nullable = false)
    private LocalDate loadDate;

    @Column(length = MAX_DESCRIPTION_LENGTH)
    private String description;

    @OneToMany(mappedBy = "piece", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Digitalization> digitalizations = new ArrayList<>();

    /**
     * Creates a new piece. The name is required and the load date is assigned by the system (today).
     * The name and the (optional) description are at most 255 characters each.
     */
    public static Piece create(String name, String description) {
        if (name == null || name.isBlank()) {
            throw new PieceNameRequiredException();
        }
        if (name.length() > MAX_NAME_LENGTH) {
            throw new TextTooLongException("piece name", MAX_NAME_LENGTH);
        }
        if (description != null && description.length() > MAX_DESCRIPTION_LENGTH) {
            throw new TextTooLongException("piece description", MAX_DESCRIPTION_LENGTH);
        }
        Piece piece = new Piece();
        piece.name = name;
        piece.description = description;
        piece.loadDate = LocalDate.now();
        return piece;
    }

    /**
     * Adds a digitalization (URL + description) to this piece and returns it. The digitalization
     * validates its own data.
     */
    public Digitalization addDigitalization(String url, String description) {
        Digitalization digitalization = Digitalization.create(this, url, description);
        digitalizations.add(digitalization);
        return digitalization;
    }
}
