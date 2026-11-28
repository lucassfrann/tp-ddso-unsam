package ar.edu.unsam.ddso.tp.controller.telegram;

import ar.edu.unsam.ddso.tp.controller.telegram.TelegramClient.CallbackQuery;
import ar.edu.unsam.ddso.tp.controller.telegram.TelegramClient.Message;
import ar.edu.unsam.ddso.tp.controller.telegram.TelegramClient.Update;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;

/**
 * Long polling loop of the bot: asks Telegram for new updates, hands each one to the {@link
 * TelegramSearchHandler} and sends the reply back. It only runs in the local and prod profiles and
 * only if TELEGRAM_BOT_TOKEN is set. An iteration never lets an exception escape. Errors are logged
 * with the exception type and HTTP status only: the token travels in the URL, so the message and
 * stack trace of a RestClientException are never logged.
 */
@Component
@Profile({"local", "prod"})
public class TelegramPoller {

    static final int LONG_POLLING_TIMEOUT_SECONDS = 25;

    private static final Logger LOG = LoggerFactory.getLogger(TelegramPoller.class);
    private static final int UNAUTHORIZED = 401;
    private static final int CONFLICT = 409;

    private final TelegramClient telegramClient;
    private final TelegramSearchHandler handler;
    private final boolean enabled;

    private long offset;
    private boolean disabledLogged;
    private boolean unauthorizedLogged;
    private boolean conflictLogged;

    public TelegramPoller(
            TelegramClient telegramClient,
            TelegramSearchHandler handler,
            @Value("${telegram.bot.token:}") String token) {
        this.telegramClient = telegramClient;
        this.handler = handler;
        this.enabled = token != null && !token.isBlank();
    }

    // ---------- Operaciones ----------

    /** fixedDelay waits for the previous call to finish, so getUpdates calls never overlap. */
    @Scheduled(fixedDelay = 1000)
    public void poll() {
        if (!enabled) {
            if (!disabledLogged) {
                LOG.info("Telegram bot disabled: TELEGRAM_BOT_TOKEN is not set");
                disabledLogged = true;
            }
            return;
        }
        List<Update> updates;
        try {
            updates = telegramClient.getUpdates(offset, LONG_POLLING_TIMEOUT_SECONDS);
        } catch (RestClientResponseException e) {
            logHttpError(e);
            return;
        } catch (RestClientException e) {
            LOG.warn("Telegram getUpdates failed: {}", e.getClass().getSimpleName());
            return;
        } catch (RuntimeException e) {
            LOG.warn("Telegram getUpdates failed: {}", e.getClass().getSimpleName());
            return;
        }
        unauthorizedLogged = false;
        conflictLogged = false;
        for (Update update : updates) {
            // Move the offset first, so an update that fails is not fetched again forever.
            offset = Math.max(offset, update.updateId() + 1);
            try {
                process(update);
            } catch (RestClientResponseException e) {
                LOG.warn(
                        "Telegram update failed: {} (HTTP {})",
                        e.getClass().getSimpleName(),
                        e.getStatusCode().value());
            } catch (RuntimeException e) {
                LOG.warn("Telegram update failed: {}", e.getClass().getSimpleName());
            }
        }
    }

    // ---------- Privados ----------

    private void process(Update update) {
        CallbackQuery callback = update.callbackQuery();
        if (callback != null) {
            try {
                if (callback.message() != null && callback.message().chat() != null) {
                    long chatId = callback.message().chat().id();
                    telegramClient.sendMessage(
                            chatId, handler.handleCallback(chatId, callback.data()));
                }
            } finally {
                telegramClient.answerCallbackQuery(callback.id());
            }
            return;
        }
        Message message = update.message();
        if (message == null || message.text() == null || message.chat() == null) {
            return; // stickers, photos and other updates without text are ignored
        }
        long chatId = message.chat().id();
        telegramClient.sendMessage(chatId, handler.handleText(chatId, message.text()));
    }

    private void logHttpError(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        if (status == UNAUTHORIZED) {
            if (!unauthorizedLogged) {
                LOG.error("Telegram rejected the bot token (HTTP 401): check TELEGRAM_BOT_TOKEN");
                unauthorizedLogged = true;
            }
        } else if (status == CONFLICT) {
            if (!conflictLogged) {
                LOG.error(
                        "Telegram getUpdates conflict (HTTP 409): the bot has a webhook set or"
                                + " another instance is polling");
                conflictLogged = true;
            }
        } else {
            LOG.warn("Telegram getUpdates failed: {} (HTTP {})", e.getClass().getSimpleName(), status);
        }
    }
}
