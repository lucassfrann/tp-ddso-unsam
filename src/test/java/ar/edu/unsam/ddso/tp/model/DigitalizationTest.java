package ar.edu.unsam.ddso.tp.model;

import static org.junit.jupiter.api.Assertions.*;

import ar.edu.unsam.ddso.tp.model.exceptions.DigitalizationDescriptionRequiredException;
import ar.edu.unsam.ddso.tp.model.exceptions.InvalidDigitalizationUrlException;
import ar.edu.unsam.ddso.tp.model.exceptions.TextTooLongException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DigitalizationTest {

    private Piece piece;

    @BeforeEach
    void setUp() {
        piece = Piece.create("Letter from 1920", "Handwritten letter");
    }

    @Test
    void newDigitalizationKeepsItsDataBelongsToThePieceAndHasNoTags() {
        // When
        Digitalization digitalization =
                Digitalization.create(piece, "https://archive.org/scan-1.png", "Front scan");

        // Then
        assertEquals("https://archive.org/scan-1.png", digitalization.getUrl());
        assertEquals("Front scan", digitalization.getDescription());
        assertSame(piece, digitalization.getPiece());
        assertTrue(digitalization.getTags().isEmpty());
    }

    @Test
    void urlIsStoredWithoutSurroundingSpaces() {
        // When
        Digitalization digitalization =
                Digitalization.create(piece, "  https://archive.org/scan-1.png  ", "Front scan");

        // Then
        assertEquals("https://archive.org/scan-1.png", digitalization.getUrl());
    }

    @Test
    void pieceRegistersTheDigitalizationItAdds() {
        // When
        Digitalization digitalization =
                piece.addDigitalization("http://archive.org/scan-1.png", "Front scan");

        // Then
        assertEquals(1, piece.getDigitalizations().size());
        assertSame(digitalization, piece.getDigitalizations().get(0));
        assertSame(piece, digitalization.getPiece());
    }

    @Test
    void pieceCanHaveSeveralDigitalizations() {
        // When
        piece.addDigitalization("https://archive.org/front.png", "Front");
        piece.addDigitalization("https://archive.org/back.png", "Back");

        // Then
        assertEquals(2, piece.getDigitalizations().size());
    }

    @Test
    void acceptsHttpAndHttpsUrls() {
        assertDoesNotThrow(() -> piece.addDigitalization("http://example.org/a", "desc"));
        assertDoesNotThrow(() -> piece.addDigitalization("HTTPS://example.org/a?x=1", "desc"));
    }

    @Test
    void urlMustBeAValidHttpOrHttpsUrl() {
        assertUrlIsRejected(null);
        assertUrlIsRejected("");
        assertUrlIsRejected("  ");
        assertUrlIsRejected("not a url");
        assertUrlIsRejected("/relative/path.png");
        assertUrlIsRejected("ftp://example.org/file");
        assertUrlIsRejected("http://");
    }

    @Test
    void descriptionIsRequired() {
        assertThrows(
                DigitalizationDescriptionRequiredException.class,
                () -> piece.addDigitalization("https://example.org/a", null));
        assertThrows(
                DigitalizationDescriptionRequiredException.class,
                () -> piece.addDigitalization("https://example.org/a", ""));
        assertThrows(
                DigitalizationDescriptionRequiredException.class,
                () -> piece.addDigitalization("https://example.org/a", "   "));
    }

    @Test
    void invalidDigitalizationIsNotAddedToThePiece() {
        // When
        assertUrlIsRejected("x");

        // Then
        assertTrue(piece.getDigitalizations().isEmpty());
    }

    private void assertUrlIsRejected(String url) {
        assertThrows(
                InvalidDigitalizationUrlException.class,
                () -> piece.addDigitalization(url, "desc"));
    }

    @Test
    void tagWithAddsTheTagToTheDigitalization() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");
        Tag photo = savedTag(1L, "photo");

        // When
        digitalization.tagWith(photo);

        // Then
        assertEquals(1, digitalization.getTags().size());
        assertTrue(digitalization.getTags().contains(photo));
    }

    @Test
    void tagWithDoesNotAddTheSameTagTwice() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");
        Tag photo = savedTag(1L, "photo");

        // When
        digitalization.tagWith(photo);
        digitalization.tagWith(photo);

        // Then
        assertEquals(1, digitalization.getTags().size());
    }

    @Test
    void tagWithDoesNotDuplicateADifferentObjectWithTheSameId() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");

        // When
        digitalization.tagWith(savedTag(1L, "photo"));
        digitalization.tagWith(savedTag(1L, "photo"));

        // Then
        assertEquals(1, digitalization.getTags().size());
    }

    @Test
    void digitalizationCanHaveSeveralTags() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");

        // When
        digitalization.tagWith(savedTag(1L, "photo"));
        digitalization.tagWith(savedTag(2L, "family"));

        // Then
        assertEquals(2, digitalization.getTags().size());
    }

    @Test
    void tagsThatHaveNoIdYetAreNotTakenForTheSameTag() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");

        // When
        digitalization.tagWith(Tag.create("photo", false));
        digitalization.tagWith(Tag.create("family", false));

        // Then
        assertEquals(2, digitalization.getTags().size());
    }

    @Test
    void tagsCannotBeAddedFromOutsideTheEntity() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");

        // When / Then
        assertThrows(
                UnsupportedOperationException.class,
                () -> digitalization.getTags().add(savedTag(1L, "photo")));
    }

    @Test
    void tagWithRejectsANullTag() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");

        // When / Then
        assertThrows(NullPointerException.class, () -> digitalization.tagWith(null));
    }

    // ---------- untag ----------

    @Test
    void untagRemovesTheTag() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");
        Tag photo = savedTag(1L, "photo");
        digitalization.tagWith(photo);

        // When
        digitalization.untag(photo);

        // Then
        assertTrue(digitalization.getTags().isEmpty());
    }

    @Test
    void untagRemovesADifferentObjectWithTheSameId() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");
        digitalization.tagWith(savedTag(1L, "photo"));

        // When
        digitalization.untag(savedTag(1L, "photo"));

        // Then
        assertTrue(digitalization.getTags().isEmpty());
    }

    @Test
    void untagOfATagItDoesNotHaveChangesNothing() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");
        Tag photo = savedTag(1L, "photo");
        digitalization.tagWith(photo);

        // When
        digitalization.untag(savedTag(2L, "family"));

        // Then
        assertEquals(1, digitalization.getTags().size());
        assertTrue(digitalization.getTags().contains(photo));
    }

    @Test
    void untagDoesNotRemoveAnotherTagWithoutId() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");
        Tag photo = Tag.create("photo", false);
        digitalization.tagWith(photo);

        // When
        digitalization.untag(Tag.create("photo", false));

        // Then
        assertEquals(1, digitalization.getTags().size());
        assertTrue(digitalization.getTags().contains(photo));
    }

    @Test
    void untagRejectsANullTag() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");

        // When / Then
        assertThrows(NullPointerException.class, () -> digitalization.untag(null));
    }

    @Test
    void untagKeepsTheOtherTags() {
        // Given
        Digitalization digitalization = piece.addDigitalization("https://example.org/a", "desc");
        Tag photo = savedTag(1L, "photo");
        Tag family = savedTag(2L, "family");
        digitalization.tagWith(photo);
        digitalization.tagWith(family);

        // When
        digitalization.untag(photo);

        // Then
        assertEquals(1, digitalization.getTags().size());
        assertTrue(digitalization.getTags().contains(family));
    }

    private Tag savedTag(Long id, String name) {
        Tag tag = Tag.create(name, false);
        tag.setId(id);
        return tag;
    }

    // ---------- Largos ----------

    @Test
    void acceptsAUrlOfExactlyTheMaximumLength() {
        // Given
        String url = urlOfLength(Digitalization.MAX_URL_LENGTH);

        // When
        Digitalization digitalization = Digitalization.create(piece, url, "Front scan");

        // Then
        assertEquals(2048, digitalization.getUrl().length());
    }

    @Test
    void rejectsAUrlLongerThanTheMaximum() {
        // Given
        String url = urlOfLength(Digitalization.MAX_URL_LENGTH + 1);

        // When
        TextTooLongException error =
                assertThrows(
                        TextTooLongException.class,
                        () -> Digitalization.create(piece, url, "Front scan"));

        // Then
        assertEquals("The digitalization URL must be at most 2048 characters", error.getMessage());
    }

    @Test
    void surroundingSpacesDoNotCountForTheUrlLength() {
        // Given
        String url = "   " + urlOfLength(Digitalization.MAX_URL_LENGTH) + "   ";

        // When
        Digitalization digitalization = Digitalization.create(piece, url, "Front scan");

        // Then
        assertEquals(2048, digitalization.getUrl().length());
    }

    @Test
    void acceptsADescriptionOfExactlyTheMaximumLength() {
        // When
        Digitalization digitalization =
                Digitalization.create(piece, "https://archive.org/scan-1.png", "a".repeat(255));

        // Then
        assertEquals(255, digitalization.getDescription().length());
    }

    @Test
    void rejectsADescriptionLongerThanTheMaximum() {
        assertThrows(
                TextTooLongException.class,
                () ->
                        Digitalization.create(
                                piece, "https://archive.org/scan-1.png", "a".repeat(256)));
    }

    private static String urlOfLength(int length) {
        String prefix = "https://example.com/";
        return prefix + "a".repeat(length - prefix.length());
    }
}
