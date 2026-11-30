package ar.edu.unsam.ddso.tp.model;

import ar.edu.unsam.ddso.tp.model.exceptions.DigitalizationDescriptionRequiredException;
import ar.edu.unsam.ddso.tp.model.exceptions.InvalidDigitalizationUrlException;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.JoinTable;
import jakarta.persistence.ManyToMany;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import java.net.URI;
import java.net.URISyntaxException;
import java.util.Collections;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity
@Table(name = "digitalizations")
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Digitalization {

    // Only the id has a setter (the in-memory repository assigns it). The url and description
    // can only be set through create, so their rules cannot be bypassed.
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Setter
    private Long id;

    @Column(nullable = false)
    private String url;

    @Column(nullable = false)
    private String description;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "piece_id", nullable = false)
    private Piece piece;

    @ManyToMany
    @JoinTable(
            name = "digitalization_tag",
            joinColumns = @JoinColumn(name = "digitalization_id"),
            inverseJoinColumns = @JoinColumn(name = "tag_id"))
    private Set<Tag> tags = new HashSet<>();

    /**
     * Read-only view of the tags: they are added only through tagWith and removed through untag.
     * Written by hand because Lombok would expose the mutable set. Hibernate reads the field, so
     * this does not affect it.
     */
    public Set<Tag> getTags() {
        return Collections.unmodifiableSet(tags);
    }

    /**
     * Creates a digitalization of the given piece, with no tags. The URL must be a valid http or
     * https URL and the description is required.
     */
    public static Digitalization create(Piece piece, String url, String description) {
        if (!isValidUrl(url)) {
            throw new InvalidDigitalizationUrlException();
        }
        if (description == null || description.isBlank()) {
            throw new DigitalizationDescriptionRequiredException();
        }
        Digitalization digitalization = new Digitalization();
        digitalization.piece = piece;
        digitalization.url = url.trim();
        digitalization.description = description;
        return digitalization;
    }

    /**
     * Catalogs this digitalization with a tag. A tag that is already there is not added again. Two
     * tags are the same when they are the same object or when both have an id and it is the same
     * (Tag does not define equals, and two objects can stand for the same saved tag).
     */
    public void tagWith(Tag tag) {
        Objects.requireNonNull(tag);
        boolean alreadyTagged = tags.stream().anyMatch(existing -> isSameTag(existing, tag));
        if (!alreadyTagged) {
            tags.add(tag);
        }
    }

    /**
     * Removes a tag from this digitalization. Uses the same criterion as tagWith: the same object,
     * or both with the same id. Removing a tag the digitalization does not have changes nothing (it
     * is idempotent, like tagWith).
     */
    public void untag(Tag tag) {
        Objects.requireNonNull(tag);
        tags.removeIf(existing -> isSameTag(existing, tag));
    }

    private static boolean isSameTag(Tag first, Tag second) {
        return first == second || (first.getId() != null && first.getId().equals(second.getId()));
    }

    private static boolean isValidUrl(String url) {
        if (url == null || url.isBlank()) {
            return false;
        }
        try {
            URI uri = new URI(url.trim());
            String scheme = uri.getScheme();
            boolean isHttp = "http".equalsIgnoreCase(scheme);
            boolean isHttps = "https".equalsIgnoreCase(scheme);
            return (isHttp || isHttps) && uri.getHost() != null;
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
