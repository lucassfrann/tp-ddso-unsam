package ar.edu.unsam.ddso.tp.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import ar.edu.unsam.ddso.tp.dto.DigitalizationCreateRequestDTO;
import ar.edu.unsam.ddso.tp.dto.DigitalizationResponseDTO;
import ar.edu.unsam.ddso.tp.dto.DigitalizationTagRequestDTO;
import ar.edu.unsam.ddso.tp.exception.InvalidRequestException;
import ar.edu.unsam.ddso.tp.exception.ResourceNotFoundException;
import ar.edu.unsam.ddso.tp.model.Digitalization;
import ar.edu.unsam.ddso.tp.model.Piece;
import ar.edu.unsam.ddso.tp.model.Tag;
import ar.edu.unsam.ddso.tp.model.exceptions.DigitalizationDescriptionRequiredException;
import ar.edu.unsam.ddso.tp.model.exceptions.InvalidDigitalizationUrlException;
import ar.edu.unsam.ddso.tp.model.exceptions.TextTooLongException;
import ar.edu.unsam.ddso.tp.repository.DigitalizationRepository;
import ar.edu.unsam.ddso.tp.repository.PieceRepository;
import ar.edu.unsam.ddso.tp.repository.TagRepository;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class DigitalizationServiceTest {

    @Mock private PieceRepository pieceRepository;
    @Mock private DigitalizationRepository digitalizationRepository;
    @Mock private TagRepository tagRepository;

    private DigitalizationService digitalizationService;
    private Piece piece;

    @BeforeEach
    void setUp() {
        digitalizationService =
                new DigitalizationService(pieceRepository, digitalizationRepository, tagRepository);
        piece = Piece.create("Letter", "Handwritten letter");
        piece.setId(1L);
    }

    @Test
    void addsADigitalizationToAnExistingPiece() {
        // Given
        DigitalizationCreateRequestDTO request =
                new DigitalizationCreateRequestDTO("https://archive.org/scan-1.png", "Front scan");
        when(pieceRepository.findById(1L)).thenReturn(Optional.of(piece));
        when(digitalizationRepository.save(any(Digitalization.class)))
                .thenAnswer(
                        invocation -> {
                            Digitalization saved = invocation.getArgument(0);
                            saved.setId(10L);
                            return saved;
                        });

        // When
        DigitalizationResponseDTO response = digitalizationService.create(1L, request);

        // Then
        assertEquals(10L, response.id());
        assertEquals(1L, response.pieceId());
        assertEquals("https://archive.org/scan-1.png", response.url());
        assertEquals("Front scan", response.description());
        assertTrue(response.tags().isEmpty());
        assertEquals(1, piece.getDigitalizations().size());
        verify(digitalizationRepository).save(any(Digitalization.class));
    }

    @Test
    void failsWithNotFoundWhenThePieceDoesNotExist() {
        // Given
        DigitalizationCreateRequestDTO request =
                new DigitalizationCreateRequestDTO("https://archive.org/scan-1.png", "Front scan");
        when(pieceRepository.findById(99L)).thenReturn(Optional.empty());

        // When / Then
        assertThrows(
                ResourceNotFoundException.class, () -> digitalizationService.create(99L, request));
        verify(digitalizationRepository, never()).save(any());
    }

    @Test
    void rejectsAnInvalidUrlAndDoesNotSaveIt() {
        // Given
        DigitalizationCreateRequestDTO request =
                new DigitalizationCreateRequestDTO("not a url", "Front scan");
        when(pieceRepository.findById(1L)).thenReturn(Optional.of(piece));

        // When / Then
        assertThrows(
                InvalidDigitalizationUrlException.class,
                () -> digitalizationService.create(1L, request));
        verify(digitalizationRepository, never()).save(any());
        assertTrue(piece.getDigitalizations().isEmpty());
    }

    @Test
    void rejectsABlankDescriptionAndDoesNotSaveIt() {
        // Given
        DigitalizationCreateRequestDTO request =
                new DigitalizationCreateRequestDTO("https://archive.org/scan-1.png", "  ");
        when(pieceRepository.findById(1L)).thenReturn(Optional.of(piece));

        // When / Then
        assertThrows(
                DigitalizationDescriptionRequiredException.class,
                () -> digitalizationService.create(1L, request));
        verify(digitalizationRepository, never()).save(any());
        assertTrue(piece.getDigitalizations().isEmpty());
    }

    // ---------- tagWith ----------

    @Test
    void tagsADigitalizationWithAnExistingTag() {
        // Given
        Digitalization digitalization = savedDigitalization(10L);
        when(digitalizationRepository.findById(10L)).thenReturn(Optional.of(digitalization));
        when(tagRepository.findById(5L)).thenReturn(Optional.of(savedTag(5L, "photo")));
        when(digitalizationRepository.save(digitalization)).thenReturn(digitalization);

        // When
        DigitalizationResponseDTO response =
                digitalizationService.tagWith(10L, new DigitalizationTagRequestDTO(5L));

        // Then
        assertEquals(10L, response.id());
        assertEquals(List.of("photo"), response.tags());
        verify(digitalizationRepository).save(digitalization);
    }

    @Test
    void tagWithTheSameTagTwiceDoesNotDuplicateIt() {
        // Given
        Digitalization digitalization = savedDigitalization(10L);
        when(digitalizationRepository.findById(10L)).thenReturn(Optional.of(digitalization));
        when(tagRepository.findById(5L)).thenReturn(Optional.of(savedTag(5L, "photo")));
        when(digitalizationRepository.save(digitalization)).thenReturn(digitalization);
        DigitalizationTagRequestDTO request = new DigitalizationTagRequestDTO(5L);

        // When
        digitalizationService.tagWith(10L, request);
        DigitalizationResponseDTO response = digitalizationService.tagWith(10L, request);

        // Then
        assertEquals(List.of("photo"), response.tags());
        verify(digitalizationRepository, times(2)).save(digitalization);
    }

    @Test
    void canTagTheSameDigitalizationWithTwoDifferentTags() {
        // Given
        Digitalization digitalization = savedDigitalization(10L);
        when(digitalizationRepository.findById(10L)).thenReturn(Optional.of(digitalization));
        when(tagRepository.findById(5L)).thenReturn(Optional.of(savedTag(5L, "photo")));
        when(tagRepository.findById(6L)).thenReturn(Optional.of(savedTag(6L, "family")));
        when(digitalizationRepository.save(digitalization)).thenReturn(digitalization);

        // When
        digitalizationService.tagWith(10L, new DigitalizationTagRequestDTO(5L));
        DigitalizationResponseDTO response =
                digitalizationService.tagWith(10L, new DigitalizationTagRequestDTO(6L));

        // Then
        assertEquals(List.of("family", "photo"), response.tags());
    }

    @Test
    void failsOnTheDigitalizationWhenNeitherTheDigitalizationNorTheTagExist() {
        // Given
        when(digitalizationRepository.findById(99L)).thenReturn(Optional.empty());

        // When
        ResourceNotFoundException error =
                assertThrows(
                        ResourceNotFoundException.class,
                        () ->
                                digitalizationService.tagWith(
                                        99L, new DigitalizationTagRequestDTO(77L)));

        // Then
        assertEquals("Digitalization not found: 99", error.getMessage());
        verify(tagRepository, never()).findById(any());
        verify(digitalizationRepository, never()).save(any());
    }

    @Test
    void failsWithNotFoundWhenTheTagDoesNotExist() {
        // Given
        Digitalization digitalization = savedDigitalization(10L);
        when(digitalizationRepository.findById(10L)).thenReturn(Optional.of(digitalization));
        when(tagRepository.findById(77L)).thenReturn(Optional.empty());

        // When / Then
        assertThrows(
                ResourceNotFoundException.class,
                () -> digitalizationService.tagWith(10L, new DigitalizationTagRequestDTO(77L)));
        verify(digitalizationRepository, never()).save(any());
        assertTrue(digitalization.getTags().isEmpty());
    }

    @Test
    void aMissingTagIdIsAnInvalidRequestAndTheRepositoryIsNotAsked() {
        // Given
        Digitalization digitalization = savedDigitalization(10L);
        when(digitalizationRepository.findById(10L)).thenReturn(Optional.of(digitalization));

        // When
        InvalidRequestException error =
                assertThrows(
                        InvalidRequestException.class,
                        () ->
                                digitalizationService.tagWith(
                                        10L, new DigitalizationTagRequestDTO(null)));

        // Then
        assertEquals("tagId is required", error.getMessage());
        verifyNoInteractions(tagRepository);
        verify(digitalizationRepository, never()).save(any());
        assertTrue(digitalization.getTags().isEmpty());
    }

    // ---------- untag ----------

    @Test
    void untagRemovesTheTagAndSaves() {
        // Given
        Digitalization digitalization = savedDigitalization(10L);
        Tag photo = savedTag(5L, "photo");
        digitalization.tagWith(photo);
        digitalization.tagWith(savedTag(6L, "family"));
        when(digitalizationRepository.findById(10L)).thenReturn(Optional.of(digitalization));
        when(tagRepository.findById(5L)).thenReturn(Optional.of(photo));
        when(digitalizationRepository.save(digitalization)).thenReturn(digitalization);

        // When
        DigitalizationResponseDTO response = digitalizationService.untag(10L, 5L);

        // Then
        assertEquals(10L, response.id());
        assertEquals(List.of("family"), response.tags());
        verify(digitalizationRepository).save(digitalization);
    }

    @Test
    void untagFailsOnAMissingDigitalizationWithoutAskingForTheTagOrSaving() {
        // Given
        when(digitalizationRepository.findById(99L)).thenReturn(Optional.empty());

        // When
        ResourceNotFoundException error =
                assertThrows(
                        ResourceNotFoundException.class,
                        () -> digitalizationService.untag(99L, 5L));

        // Then
        assertEquals("Digitalization not found: 99", error.getMessage());
        verifyNoInteractions(tagRepository);
        verify(digitalizationRepository, never()).save(any());
    }

    @Test
    void untagFailsOnAMissingTagWithoutSaving() {
        // Given
        Digitalization digitalization = savedDigitalization(10L);
        digitalization.tagWith(savedTag(5L, "photo"));
        when(digitalizationRepository.findById(10L)).thenReturn(Optional.of(digitalization));
        when(tagRepository.findById(77L)).thenReturn(Optional.empty());

        // When
        ResourceNotFoundException error =
                assertThrows(
                        ResourceNotFoundException.class,
                        () -> digitalizationService.untag(10L, 77L));

        // Then
        assertEquals("Tag not found: 77", error.getMessage());
        verify(digitalizationRepository, never()).save(any());
        assertEquals(1, digitalization.getTags().size());
    }

    @Test
    void untagOfATagTheDigitalizationDoesNotHaveKeepsTheTags() {
        // Given
        Digitalization digitalization = savedDigitalization(10L);
        digitalization.tagWith(savedTag(5L, "photo"));
        when(digitalizationRepository.findById(10L)).thenReturn(Optional.of(digitalization));
        when(tagRepository.findById(6L)).thenReturn(Optional.of(savedTag(6L, "family")));
        when(digitalizationRepository.save(digitalization)).thenReturn(digitalization);

        // When
        DigitalizationResponseDTO response = digitalizationService.untag(10L, 6L);

        // Then
        assertEquals(List.of("photo"), response.tags());
    }

    @Test
    void rejectsATooLongUrlAndDoesNotSaveIt() {
        // Given
        String url = "https://example.com/" + "a".repeat(Digitalization.MAX_URL_LENGTH);
        DigitalizationCreateRequestDTO request = new DigitalizationCreateRequestDTO(url, "Front");
        when(pieceRepository.findById(1L)).thenReturn(Optional.of(piece));

        // When / Then
        assertThrows(TextTooLongException.class, () -> digitalizationService.create(1L, request));
        verify(digitalizationRepository, never()).save(any());
        assertTrue(piece.getDigitalizations().isEmpty());
    }

    // ---------- Fixtures ----------

    private Digitalization savedDigitalization(Long id) {
        Digitalization digitalization =
                piece.addDigitalization("https://archive.org/scan-1.png", "Front scan");
        digitalization.setId(id);
        return digitalization;
    }

    private Tag savedTag(Long id, String name) {
        Tag tag = Tag.create(name, false);
        tag.setId(id);
        return tag;
    }
}
