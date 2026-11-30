package ar.edu.unsam.ddso.tp.controller.telegram;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

import ar.edu.unsam.ddso.tp.dto.DigitalizationResponseDTO;
import ar.edu.unsam.ddso.tp.dto.PieceDetailResponseDTO;
import ar.edu.unsam.ddso.tp.dto.PieceResponseDTO;
import ar.edu.unsam.ddso.tp.dto.SearchRequestDTO;
import ar.edu.unsam.ddso.tp.exception.ResourceNotFoundException;
import ar.edu.unsam.ddso.tp.model.exceptions.InvalidSearchPageException;
import ar.edu.unsam.ddso.tp.service.PieceService;
import ar.edu.unsam.ddso.tp.service.SearchService;
import java.time.LocalDate;
import java.util.List;
import java.util.stream.LongStream;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class TelegramSearchHandlerTest {

    private static final long CHAT_ID = 42L;

    @Mock private SearchService searchService;
    @Mock private PieceService pieceService;

    private TelegramSearchHandler handler;

    @BeforeEach
    void setUp() {
        handler = new TelegramSearchHandler(searchService, pieceService);
    }

    @Test
    void buscarSearchesByNameOnTheFirstPageOfTen() {
        // Given
        PieceResponseDTO letter =
                new PieceResponseDTO(1L, "Letter", "Handwritten letter", LocalDate.of(2026, 11, 1));
        when(searchService.search(any())).thenReturn(List.of(letter));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar carta");

        // Then
        SearchRequestDTO request = capturedRequest();
        assertEquals("carta", request.name());
        assertNull(request.description());
        assertNull(request.tags());
        assertEquals(0, request.page());
        assertEquals(10, request.size());
        assertTrue(reply.text().contains("#1"));
        assertTrue(reply.text().contains("Letter"));
        assertTrue(reply.text().contains("Handwritten letter"));
        assertTrue(reply.text().contains("2026-11-01"));
    }

    @Test
    void buscarWithBotNameSuffixAndUppercaseWorksTheSame() {
        // Given
        when(searchService.search(any())).thenReturn(List.of(piece(1L)));

        // When
        handler.handleText(CHAT_ID, "/BUSCAR@NombreBot carta");

        // Then
        SearchRequestDTO request = capturedRequest();
        assertEquals("carta", request.name());
        assertEquals(0, request.page());
        assertEquals(10, request.size());
    }

    @Test
    void tagSearchesByThatTagName() {
        // Given
        when(searchService.search(any())).thenReturn(List.of(piece(1L)));

        // When
        handler.handleText(CHAT_ID, "/tag foto");

        // Then
        SearchRequestDTO request = capturedRequest();
        assertEquals(List.of("foto"), request.tags());
        assertNull(request.name());
        assertEquals(0, request.page());
        assertEquals(10, request.size());
    }

    @Test
    void tagWithSeveralNamesSendsThemAllTrimmed() {
        // Given
        when(searchService.search(any())).thenReturn(List.of(piece(1L)));

        // When
        handler.handleText(CHAT_ID, "/tag foto, familia");

        // Then
        assertEquals(List.of("foto", "familia"), capturedRequest().tags());
    }

    @Test
    void moreButtonRepeatsTheSameSearchOnTheNextPage() {
        // Given
        when(searchService.search(any())).thenReturn(List.of(piece(11L)));

        // When
        handler.handleCallback(CHAT_ID, "more|b|1|carta");

        // Then
        SearchRequestDTO request = capturedRequest();
        assertEquals("carta", request.name());
        assertEquals(1, request.page());
        assertEquals(10, request.size());
    }

    @Test
    void moreButtonOfATagSearchKeepsTheTags() {
        // Given
        when(searchService.search(any())).thenReturn(List.of(piece(11L)));

        // When
        handler.handleCallback(CHAT_ID, "more|t|2|foto,familia");

        // Then
        SearchRequestDTO request = capturedRequest();
        assertEquals(List.of("foto", "familia"), request.tags());
        assertEquals(2, request.page());
    }

    @Test
    void emptyResultSaysThereAreNoResultsWithoutButton() {
        // Given
        when(searchService.search(any())).thenReturn(List.of());

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar nada");

        // Then
        assertTrue(reply.text().toLowerCase().contains("no hay resultados"));
        assertNull(reply.moreCallbackData());
    }

    @Test
    void aFullPageOfTenOffersTheNextPage() {
        // Given
        when(searchService.search(any())).thenReturn(pieces(10));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar carta");

        // Then
        assertEquals("more|b|1|carta", reply.moreCallbackData());
    }

    @Test
    void aFullPageOfATagSearchOffersTheNextPageWithTheTags() {
        // Given
        when(searchService.search(any())).thenReturn(pieces(10));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/tag foto, familia");

        // Then
        assertEquals("more|t|1|foto,familia", reply.moreCallbackData());
    }

    @Test
    void lessThanAFullPageHasNoButton() {
        // Given
        when(searchService.search(any())).thenReturn(pieces(9));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar carta");

        // Then
        assertNull(reply.moreCallbackData());
    }

    @Test
    void moreButtonAfterTheLastFullPageSaysThereAreNoMoreResults() {
        // Given
        when(searchService.search(any())).thenReturn(pieces(10), List.of());
        TelegramReply firstPage = handler.handleCallback(CHAT_ID, "more|b|1|carta");

        // When
        TelegramReply secondPage = handler.handleCallback(CHAT_ID, firstPage.moreCallbackData());

        // Then
        assertEquals("more|b|2|carta", firstPage.moreCallbackData());
        assertTrue(secondPage.text().toLowerCase().contains("no hay más resultados"));
        assertNull(secondPage.moreCallbackData());
    }

    @Test
    void searchTooLongForTheCallbackDataShowsResultsWithoutButton() {
        // Given
        String longText = "documentación histórica del archivo municipal de san martín";
        when(searchService.search(any())).thenReturn(pieces(10));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar " + longText);

        // Then
        assertTrue(("more|b|1|" + longText).getBytes(java.nio.charset.StandardCharsets.UTF_8).length > 64);
        assertNull(reply.moreCallbackData());
        assertTrue(reply.text().contains("#1"));
        assertTrue(reply.text().contains("La búsqueda es muy larga para paginar, refiná el texto"));
    }

    @Test
    void nullDescriptionIsShownAsWithoutDescription() {
        // Given
        when(searchService.search(any()))
                .thenReturn(List.of(new PieceResponseDTO(1L, "Photo", null, LocalDate.now())));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar photo");

        // Then
        assertTrue(reply.text().contains("(sin descripción)"));
    }

    @Test
    void longDescriptionsAreTruncated() {
        // Given
        String description = "x".repeat(500);
        when(searchService.search(any()))
                .thenReturn(List.of(new PieceResponseDTO(1L, "Photo", description, LocalDate.now())));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar photo");

        // Then
        assertFalse(reply.text().contains(description));
        assertTrue(reply.text().contains("x".repeat(200) + "…"));
    }

    @Test
    void startAndHelpExplainHowToUseTheBot() {
        // When
        TelegramReply start = handler.handleText(CHAT_ID, "/start");
        TelegramReply help = handler.handleText(CHAT_ID, "/help@NombreBot");

        // Then
        assertTrue(start.text().contains("/buscar"));
        assertTrue(help.text().contains("/tag"));
        verify(searchService, never()).search(any());
    }

    @Test
    void unknownCommandDoesNotSearch() {
        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/borrar todo");

        // Then
        verify(searchService, never()).search(any());
        assertTrue(reply.text().contains("No entendí"));
        assertNull(reply.moreCallbackData());
    }

    @Test
    void plainTextWithoutCommandDoesNotSearch() {
        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "hola");

        // Then
        verify(searchService, never()).search(any());
        assertTrue(reply.text().contains("No entendí"));
    }

    @Test
    void buscarWithoutTextDoesNotSearch() {
        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar   ");

        // Then
        verify(searchService, never()).search(any());
        assertTrue(reply.text().contains("No entendí"));
    }

    @Test
    void tagWithoutNameDoesNotSearch() {
        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/tag , ,");

        // Then
        verify(searchService, never()).search(any());
        assertTrue(reply.text().contains("No entendí"));
    }

    @Test
    void invalidCallbackDataDoesNotSearch() {
        // When
        List<TelegramReply> replies =
                List.of(
                        handler.handleCallback(CHAT_ID, "garbage"),
                        handler.handleCallback(CHAT_ID, "more|x|1|carta"),
                        handler.handleCallback(CHAT_ID, "more|b|abc|carta"),
                        handler.handleCallback(CHAT_ID, "more|b|0|carta"),
                        handler.handleCallback(CHAT_ID, "more|b|1|"),
                        handler.handleCallback(CHAT_ID, null));

        // Then
        verify(searchService, never()).search(any());
        replies.forEach(
                reply -> {
                    assertEquals(TelegramSearchHandler.INVALID_BUTTON, reply.text());
                    assertNull(reply.moreCallbackData());
                });
    }

    @Test
    void domainExceptionBecomesAFriendlyMessage() {
        // Given
        when(searchService.search(any())).thenThrow(new InvalidSearchPageException(50));

        // When
        TelegramReply reply = assertDoesNotThrow(() -> handler.handleText(CHAT_ID, "/buscar carta"));

        // Then
        assertEquals(TelegramSearchHandler.SEARCH_FAILED, reply.text());
        assertNull(reply.moreCallbackData());
    }

    @Test
    void searchResultsLinkEachPieceToItsDetail() {
        // Given
        when(searchService.search(any())).thenReturn(List.of(piece(1L), piece(12L)));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/buscar piece");

        // Then
        assertTrue(reply.text().contains("Cargada: 2026-11-01\nDetalle: /ver_1\n"));
        assertTrue(reply.text().endsWith("Detalle: /ver_12"));
    }

    @Test
    void helpMentionsVer() {
        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/help");

        // Then
        assertTrue(reply.text().contains("/ver"));
    }

    // ---------- /ver ----------

    @Test
    void verShowsThePieceWithItsDigitalizationsAndTags() {
        // Given
        when(pieceService.findById(12L)).thenReturn(detail());

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/ver 12");

        // Then
        assertEquals(
                "#12 · Family photo\n"
                        + "Black and white\n"
                        + "Cargada: 2026-11-28\n"
                        + "\n"
                        + "Digitalizaciones (2):\n"
                        + "1. Front side\n"
                        + "https://example.com/a.jpg\n"
                        + "Tags: family, photo\n"
                        + "\n"
                        + "2. Back side\n"
                        + "https://example.com/b.jpg\n"
                        + "Tags: (sin tags)",
                reply.text());
        assertNull(reply.moreCallbackData());
        verify(searchService, never()).search(any());
    }

    @Test
    void verWithUnderscoreWorksTheSame() {
        // Given
        when(pieceService.findById(12L)).thenReturn(detail());

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/ver_12");

        // Then
        assertTrue(reply.text().startsWith("#12 · Family photo"));
    }

    @Test
    void verWithUnderscoreAndBotNameSuffixWorksTheSame() {
        // Given
        when(pieceService.findById(12L)).thenReturn(detail());

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/ver_12@NombreDelBot");

        // Then
        assertTrue(reply.text().startsWith("#12 · Family photo"));
    }

    @Test
    void verInUppercaseWorksTheSame() {
        // Given
        when(pieceService.findById(12L)).thenReturn(detail());

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/VER 12");

        // Then
        assertTrue(reply.text().startsWith("#12 · Family photo"));
    }

    @Test
    void verOfAPieceWithoutDigitalizationsSaysSo() {
        // Given
        when(pieceService.findById(3L))
                .thenReturn(
                        new PieceDetailResponseDTO(
                                3L, "Map", null, LocalDate.of(2026, 11, 28), List.of()));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/ver 3");

        // Then
        assertEquals(
                "#3 · Map\n(sin descripción)\nCargada: 2026-11-28\n\nSin digitalizaciones.",
                reply.text());
    }

    @Test
    void verOfAMissingPieceSaysItDoesNotExist() {
        // Given
        when(pieceService.findById(99L))
                .thenThrow(new ResourceNotFoundException("Piece not found: 99"));

        // When
        TelegramReply reply = handler.handleText(CHAT_ID, "/ver 99");

        // Then
        assertEquals("No existe la pieza #99.", reply.text());
    }

    @Test
    void verWithoutANumberExplainsHowToUseIt() {
        // When
        List<TelegramReply> replies =
                List.of(
                        handler.handleText(CHAT_ID, "/ver"),
                        handler.handleText(CHAT_ID, "/ver abc"),
                        handler.handleText(CHAT_ID, "/ver 0"),
                        handler.handleText(CHAT_ID, "/ver -3"),
                        handler.handleText(CHAT_ID, "/ver_abc"));

        // Then
        verifyNoInteractions(pieceService);
        replies.forEach(reply -> assertEquals(TelegramSearchHandler.VIEW_USAGE, reply.text()));
    }

    private PieceDetailResponseDTO detail() {
        return new PieceDetailResponseDTO(
                12L,
                "Family photo",
                "Black and white",
                LocalDate.of(2026, 11, 28),
                List.of(
                        new DigitalizationResponseDTO(
                                1L,
                                12L,
                                "https://example.com/a.jpg",
                                "Front side",
                                List.of("family", "photo")),
                        new DigitalizationResponseDTO(
                                2L, 12L, "https://example.com/b.jpg", "Back side", List.of())));
    }

    private SearchRequestDTO capturedRequest() {
        ArgumentCaptor<SearchRequestDTO> captor = ArgumentCaptor.forClass(SearchRequestDTO.class);
        verify(searchService).search(captor.capture());
        return captor.getValue();
    }

    private PieceResponseDTO piece(long id) {
        return new PieceResponseDTO(id, "Piece " + id, "Description " + id, LocalDate.of(2026, 11, 1));
    }

    private List<PieceResponseDTO> pieces(int count) {
        return LongStream.rangeClosed(1, count).mapToObj(this::piece).toList();
    }
}
