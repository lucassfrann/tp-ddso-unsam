package ar.edu.unsam.ddso.tp.controller.telegram;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

import ar.edu.unsam.ddso.tp.controller.telegram.TelegramClient.CallbackQuery;
import ar.edu.unsam.ddso.tp.controller.telegram.TelegramClient.Chat;
import ar.edu.unsam.ddso.tp.controller.telegram.TelegramClient.Message;
import ar.edu.unsam.ddso.tp.controller.telegram.TelegramClient.Update;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.ResourceAccessException;

@ExtendWith(MockitoExtension.class)
class TelegramPollerTest {

    private static final String FAKE_TOKEN = "fake-token-for-tests";

    @Mock private TelegramClient telegramClient;
    @Mock private TelegramSearchHandler handler;

    @Test
    void blankTokenNeverCallsTelegram() {
        // Given
        TelegramPoller poller = new TelegramPoller(telegramClient, handler, " ");

        // When
        poller.poll();

        // Then
        verifyNoInteractions(telegramClient);
        verifyNoInteractions(handler);
    }

    @Test
    void textMessageIsAnsweredAndTheOffsetMovesForward() {
        // Given
        TelegramPoller poller = new TelegramPoller(telegramClient, handler, FAKE_TOKEN);
        TelegramReply reply = new TelegramReply("results", null);
        when(telegramClient.getUpdates(eq(0L), anyInt()))
                .thenReturn(List.of(new Update(7L, new Message(new Chat(42L), "/buscar carta"), null)));
        when(handler.handleText(42L, "/buscar carta")).thenReturn(reply);

        // When
        poller.poll();
        poller.poll();

        // Then
        verify(telegramClient).sendMessage(42L, reply);
        verify(telegramClient).getUpdates(eq(8L), anyInt());
    }

    @Test
    void failingUpdateIsSkippedAndNotFetchedAgain() {
        // Given
        TelegramPoller poller = new TelegramPoller(telegramClient, handler, FAKE_TOKEN);
        when(telegramClient.getUpdates(eq(0L), anyInt()))
                .thenReturn(List.of(new Update(3L, new Message(new Chat(42L), "/buscar carta"), null)));
        when(handler.handleText(anyLong(), any())).thenThrow(new IllegalStateException("boom"));

        // When
        assertDoesNotThrow(poller::poll);
        poller.poll();

        // Then
        verify(telegramClient).getUpdates(eq(4L), anyInt());
    }

    @Test
    void callbackQueryIsAlwaysAnswered() {
        // Given
        TelegramPoller poller = new TelegramPoller(telegramClient, handler, FAKE_TOKEN);
        CallbackQuery callback = new CallbackQuery("cb-1", new Message(new Chat(42L), "old"), "more|b|1|carta");
        when(telegramClient.getUpdates(anyLong(), anyInt()))
                .thenReturn(List.of(new Update(1L, null, callback)));
        when(handler.handleCallback(42L, "more|b|1|carta")).thenThrow(new IllegalStateException("boom"));

        // When
        assertDoesNotThrow(poller::poll);

        // Then
        verify(telegramClient).answerCallbackQuery("cb-1");
    }

    @Test
    void updatesWithoutTextAreIgnored() {
        // Given
        TelegramPoller poller = new TelegramPoller(telegramClient, handler, FAKE_TOKEN);
        when(telegramClient.getUpdates(anyLong(), anyInt()))
                .thenReturn(List.of(new Update(1L, new Message(new Chat(42L), null), null)));

        // When
        poller.poll();

        // Then
        verifyNoInteractions(handler);
        verify(telegramClient, never()).sendMessage(anyLong(), any());
    }

    @Test
    void telegramErrorsNeverEscapeAnIteration() {
        // Given
        TelegramPoller poller = new TelegramPoller(telegramClient, handler, FAKE_TOKEN);
        when(telegramClient.getUpdates(anyLong(), anyInt()))
                .thenThrow(HttpClientErrorException.create(HttpStatus.UNAUTHORIZED, "Unauthorized", null, null, null))
                .thenThrow(HttpClientErrorException.create(HttpStatus.CONFLICT, "Conflict", null, null, null))
                .thenThrow(new ResourceAccessException("timeout"));

        // When / Then
        assertDoesNotThrow(poller::poll);
        assertDoesNotThrow(poller::poll);
        assertDoesNotThrow(poller::poll);
        verifyNoInteractions(handler);
    }
}
