package ar.edu.unsam.ddso.tp.controller.telegram;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.time.Duration;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

/**
 * Talks to the Telegram Bot API over HTTP with {@link RestClient} (no extra library). The Bot API
 * records live only here. The token goes in the URL path, so callers must never log the URI or the
 * message of a {@code RestClientException}.
 */
@Component
@Profile({"local", "prod"})
public class TelegramClient {

    static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);

    /** Longer than the long polling timeout, so an idle getUpdates is not cut. */
    static final Duration READ_TIMEOUT = Duration.ofSeconds(35);

    private static final String MORE_BUTTON_TEXT = "Ver más";

    private final RestClient restClient;

    public TelegramClient(@Value("${telegram.bot.token:}") String token) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(READ_TIMEOUT);
        this.restClient =
                RestClient.builder()
                        .requestFactory(requestFactory)
                        .baseUrl("https://api.telegram.org/bot" + token)
                        .build();
    }

    // ---------- Operaciones ----------

    public List<Update> getUpdates(long offset, int timeoutSeconds) {
        BotResponse<List<Update>> response =
                restClient
                        .post()
                        .uri("/getUpdates")
                        .contentType(MediaType.APPLICATION_JSON)
                        .body(
                                new GetUpdatesRequest(
                                        offset, timeoutSeconds, List.of("message", "callback_query")))
                        .retrieve()
                        .body(new ParameterizedTypeReference<BotResponse<List<Update>>>() {});
        if (response == null || response.result() == null) {
            return List.of();
        }
        return response.result();
    }

    /** Sends plain text (no parse_mode) and, if the reply has one, the "Ver más" button. */
    public void sendMessage(long chatId, TelegramReply reply) {
        InlineKeyboardMarkup keyboard =
                reply.moreCallbackData() == null
                        ? null
                        : new InlineKeyboardMarkup(
                                List.of(
                                        List.of(
                                                new InlineKeyboardButton(
                                                        MORE_BUTTON_TEXT,
                                                        reply.moreCallbackData()))));
        restClient
                .post()
                .uri("/sendMessage")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new SendMessageRequest(chatId, reply.text(), keyboard))
                .retrieve()
                .toBodilessEntity();
    }

    public void answerCallbackQuery(String callbackQueryId) {
        restClient
                .post()
                .uri("/answerCallbackQuery")
                .contentType(MediaType.APPLICATION_JSON)
                .body(new AnswerCallbackQueryRequest(callbackQueryId))
                .retrieve()
                .toBodilessEntity();
    }

    // ---------- Bot API records ----------

    @JsonIgnoreProperties(ignoreUnknown = true)
    record BotResponse<T>(boolean ok, T result) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Update(
            @JsonProperty("update_id") long updateId,
            Message message,
            @JsonProperty("callback_query") CallbackQuery callbackQuery) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Message(Chat chat, String text) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Chat(long id) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CallbackQuery(String id, Message message, String data) {}

    record GetUpdatesRequest(
            long offset,
            int timeout,
            @JsonProperty("allowed_updates") List<String> allowedUpdates) {}

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record SendMessageRequest(
            @JsonProperty("chat_id") long chatId,
            String text,
            @JsonProperty("reply_markup") InlineKeyboardMarkup replyMarkup) {}

    record InlineKeyboardMarkup(
            @JsonProperty("inline_keyboard") List<List<InlineKeyboardButton>> inlineKeyboard) {}

    record InlineKeyboardButton(
            String text, @JsonProperty("callback_data") String callbackData) {}

    record AnswerCallbackQueryRequest(@JsonProperty("callback_query_id") String callbackQueryId) {}
}
