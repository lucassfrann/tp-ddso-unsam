package ar.edu.unsam.ddso.tp.service;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import ar.edu.unsam.ddso.tp.dto.DigitalizationResponseDTO;
import ar.edu.unsam.ddso.tp.dto.PieceCreateRequestDTO;
import ar.edu.unsam.ddso.tp.dto.PieceDetailResponseDTO;
import ar.edu.unsam.ddso.tp.dto.PieceResponseDTO;
import ar.edu.unsam.ddso.tp.exception.ResourceNotFoundException;
import ar.edu.unsam.ddso.tp.model.Digitalization;
import ar.edu.unsam.ddso.tp.model.Piece;
import ar.edu.unsam.ddso.tp.model.Tag;
import ar.edu.unsam.ddso.tp.model.exceptions.PieceNameRequiredException;
import ar.edu.unsam.ddso.tp.model.exceptions.TextTooLongException;
import ar.edu.unsam.ddso.tp.repository.PieceRepository;
import java.time.LocalDate;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class PieceServiceTest {

    @Mock private PieceRepository pieceRepository;

    private PieceService pieceService;

    @BeforeEach
    void setUp() {
        pieceService = new PieceService(pieceRepository);
    }

    @Test
    void createsAValidPiece() {
        // Given
        PieceCreateRequestDTO request = new PieceCreateRequestDTO("Letter", "Handwritten letter");
        when(pieceRepository.save(any(Piece.class)))
                .thenAnswer(
                        invocation -> {
                            Piece saved = invocation.getArgument(0);
                            saved.setId(1L);
                            return saved;
                        });

        // When
        PieceResponseDTO response = pieceService.create(request);

        // Then
        assertEquals(1L, response.id());
        assertEquals("Letter", response.name());
        assertEquals("Handwritten letter", response.description());
        assertEquals(LocalDate.now(), response.loadDate());
        verify(pieceRepository).save(any(Piece.class));
    }

    @Test
    void rejectsAPieceWithoutNameAndDoesNotSaveIt() {
        // Given
        PieceCreateRequestDTO request = new PieceCreateRequestDTO("  ", "No name");

        // When / Then
        assertThrows(PieceNameRequiredException.class, () -> pieceService.create(request));
        verify(pieceRepository, never()).save(any());
    }

    @Test
    void rejectsATooLongNameAndDoesNotSaveIt() {
        // Given
        PieceCreateRequestDTO request = new PieceCreateRequestDTO("a".repeat(256), "desc");

        // When / Then
        assertThrows(TextTooLongException.class, () -> pieceService.create(request));
        verify(pieceRepository, never()).save(any());
    }

    // ---------- findById ----------

    @Test
    void findByIdReturnsThePieceWithItsDigitalizationsAndSortedTags() {
        // Given
        Piece piece = Piece.create("Family photo", "Black and white");
        piece.setId(1L);
        Digitalization back = piece.addDigitalization("https://example.com/b.jpg", "Back side");
        back.setId(2L);
        Digitalization front = piece.addDigitalization("https://example.com/a.jpg", "Front side");
        front.setId(1L);
        front.tagWith(savedTag(5L, "photo"));
        front.tagWith(savedTag(6L, "family"));
        when(pieceRepository.findById(1L)).thenReturn(Optional.of(piece));

        // When
        PieceDetailResponseDTO response = pieceService.findById(1L);

        // Then
        assertEquals(1L, response.id());
        assertEquals("Family photo", response.name());
        assertEquals("Black and white", response.description());
        assertEquals(LocalDate.now(), response.loadDate());
        assertEquals(
                List.of(
                        new DigitalizationResponseDTO(
                                1L,
                                1L,
                                "https://example.com/a.jpg",
                                "Front side",
                                List.of("family", "photo")),
                        new DigitalizationResponseDTO(
                                2L, 1L, "https://example.com/b.jpg", "Back side", List.of())),
                response.digitalizations());
    }

    @Test
    void findByIdOfAPieceWithoutDigitalizationsReturnsAnEmptyList() {
        // Given
        Piece piece = Piece.create("Map", null);
        piece.setId(2L);
        when(pieceRepository.findById(2L)).thenReturn(Optional.of(piece));

        // When
        PieceDetailResponseDTO response = pieceService.findById(2L);

        // Then
        assertEquals(2L, response.id());
        assertNull(response.description());
        assertTrue(response.digitalizations().isEmpty());
    }

    @Test
    void findByIdOfAMissingPieceIsANotFound() {
        // Given
        when(pieceRepository.findById(99L)).thenReturn(Optional.empty());

        // When
        ResourceNotFoundException error =
                assertThrows(ResourceNotFoundException.class, () -> pieceService.findById(99L));

        // Then
        assertEquals("Piece not found: 99", error.getMessage());
    }

    // ---------- Fixtures ----------

    private Tag savedTag(Long id, String name) {
        Tag tag = Tag.create(name, false);
        tag.setId(id);
        return tag;
    }
}
