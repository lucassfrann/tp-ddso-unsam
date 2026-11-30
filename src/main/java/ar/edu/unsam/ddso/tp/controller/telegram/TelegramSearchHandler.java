package ar.edu.unsam.ddso.tp.controller.telegram;

import ar.edu.unsam.ddso.tp.dto.DigitalizationResponseDTO;
import ar.edu.unsam.ddso.tp.dto.PieceDetailResponseDTO;
import ar.edu.unsam.ddso.tp.dto.PieceResponseDTO;
import ar.edu.unsam.ddso.tp.dto.SearchRequestDTO;
import ar.edu.unsam.ddso.tp.exception.ResourceNotFoundException;
import ar.edu.unsam.ddso.tp.model.exceptions.DomainException;
import ar.edu.unsam.ddso.tp.service.PieceService;
import ar.edu.unsam.ddso.tp.service.SearchService;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/**
 * Presentation for the Telegram bot. It turns a chat command (or a "ver más" button) into a {@link
 * SearchRequestDTO}, calls the same {@link SearchService} as the API and formats the pieces found
 * as plain text. It keeps no state per chat: the "ver más" button carries the whole search in its
 * callback data. The /ver command shows one piece with its digitalizations, through the same
 * {@link PieceService} as GET /pieces/{id}.
 */
@Component
public class TelegramSearchHandler {

    static final int PAGE_SIZE = 10;
    static final int MAX_CALLBACK_DATA_BYTES = 64;
    static final int MAX_DESCRIPTION_LENGTH = 200;
    static final int MAX_MESSAGE_LENGTH = 4096;

    static final String HELP =
            "Buscá piezas del Archivo Digital:\n"
                    + "/buscar texto: busca piezas por nombre.\n"
                    + "/tag nombre: busca piezas con ese tag (varios separados por coma: /tag foto,"
                    + " familia).\n"
                    + "/ver número: muestra una pieza con sus digitalizaciones y tags (por ejemplo"
                    + " /ver 12, o tocá /ver_12 en los resultados).\n"
                    + "Se muestran de a "
                    + PAGE_SIZE
                    + " resultados; con «Ver más» pedís la página siguiente.";
    static final String NOT_UNDERSTOOD = "No entendí.\n\n" + HELP;
    static final String NO_RESULTS = "No hay resultados.";
    static final String NO_MORE_RESULTS = "No hay más resultados.";
    static final String INVALID_BUTTON =
            "Ese botón ya no sirve. Hacé la búsqueda de nuevo con /buscar o /tag.";
    static final String SEARCH_FAILED =
            "No pude hacer esa búsqueda. Revisá lo que escribiste e intentá de nuevo.";
    static final String TOO_LONG_TO_PAGINATE =
            "La búsqueda es muy larga para paginar, refiná el texto.";
    static final String VIEW_USAGE =
            "Usá /ver seguido del número de la pieza, por ejemplo /ver 12.";
    static final String NO_DIGITALIZATIONS = "Sin digitalizaciones.";

    private static final String MORE_PREFIX = "more";
    private static final String BY_NAME = "b";
    private static final String BY_TAGS = "t";
    private static final String NO_DESCRIPTION = "(sin descripción)";
    private static final String NO_TAGS = "(sin tags)";
    private static final String VIEW = "/ver";
    // Telegram makes "/ver_12" clickable, but not "/ver 12", so the results link to this form.
    private static final String VIEW_LINK_PREFIX = "/ver_";

    private final SearchService searchService;
    private final PieceService pieceService;

    public TelegramSearchHandler(SearchService searchService, PieceService pieceService) {
        this.searchService = searchService;
        this.pieceService = pieceService;
    }

    // ---------- Consultas ----------

    public TelegramReply handleText(long chatId, String text) {
        if (text == null || !text.strip().startsWith("/")) {
            return reply(NOT_UNDERSTOOD);
        }
        String[] parts = text.strip().split("\\s+", 2);
        String command = commandName(parts[0]);
        String argument = parts.length > 1 ? parts[1].strip() : "";
        if (command.startsWith(VIEW_LINK_PREFIX)) {
            return view(command.substring(VIEW_LINK_PREFIX.length()));
        }
        return switch (command) {
            case "/start", "/help" -> reply(HELP);
            case "/buscar" -> argument.isEmpty() ? reply(NOT_UNDERSTOOD) : search(BY_NAME, argument, 0);
            case "/tag" -> {
                List<String> tags = parseTags(argument);
                yield tags.isEmpty()
                        ? reply(NOT_UNDERSTOOD)
                        : search(BY_TAGS, String.join(",", tags), 0);
            }
            case VIEW -> view(argument);
            default -> reply(NOT_UNDERSTOOD);
        };
    }

    public TelegramReply handleCallback(long chatId, String data) {
        if (data == null) {
            return reply(INVALID_BUTTON);
        }
        String[] parts = data.split("\\|", 4);
        if (parts.length != 4 || !MORE_PREFIX.equals(parts[0])) {
            return reply(INVALID_BUTTON);
        }
        Integer page = parsePage(parts[2]);
        String criterion = parts[3].strip();
        if (page == null || page < 1 || criterion.isEmpty()) {
            return reply(INVALID_BUTTON);
        }
        return switch (parts[1]) {
            case BY_NAME -> search(BY_NAME, criterion, page);
            case BY_TAGS -> {
                List<String> tags = parseTags(criterion);
                yield tags.isEmpty()
                        ? reply(INVALID_BUTTON)
                        : search(BY_TAGS, String.join(",", tags), page);
            }
            default -> reply(INVALID_BUTTON);
        };
    }

    // ---------- Privados ----------

    private TelegramReply view(String argument) {
        Long id = parsePieceId(argument);
        if (id == null) {
            return reply(VIEW_USAGE);
        }
        try {
            return reply(limit(formatDetail(pieceService.findById(id))));
        } catch (ResourceNotFoundException e) {
            return reply("No existe la pieza #" + id + ".");
        }
    }

    private String formatDetail(PieceDetailResponseDTO piece) {
        StringBuilder text =
                new StringBuilder("#")
                        .append(piece.id())
                        .append(" · ")
                        .append(piece.name())
                        .append('\n')
                        .append(description(piece.description()))
                        .append("\nCargada: ")
                        .append(piece.loadDate())
                        .append("\n\n");
        List<DigitalizationResponseDTO> digitalizations = piece.digitalizations();
        if (digitalizations.isEmpty()) {
            return text.append(NO_DIGITALIZATIONS).toString();
        }
        text.append("Digitalizaciones (").append(digitalizations.size()).append("):");
        for (int i = 0; i < digitalizations.size(); i++) {
            DigitalizationResponseDTO digitalization = digitalizations.get(i);
            List<String> tags = digitalization.tags();
            text.append(i == 0 ? "\n" : "\n\n")
                    .append(i + 1)
                    .append(". ")
                    .append(digitalization.description())
                    .append('\n')
                    .append(digitalization.url())
                    .append("\nTags: ")
                    .append(tags.isEmpty() ? NO_TAGS : String.join(", ", tags));
        }
        return text.toString();
    }

    private TelegramReply search(String kind, String criterion, int page) {
        SearchRequestDTO request =
                BY_NAME.equals(kind)
                        ? new SearchRequestDTO(criterion, null, null, null, null, page, PAGE_SIZE)
                        : new SearchRequestDTO(
                                null, null, null, null, parseTags(criterion), page, PAGE_SIZE);
        List<PieceResponseDTO> pieces;
        try {
            pieces = searchService.search(request);
        } catch (DomainException e) {
            return reply(SEARCH_FAILED);
        }
        if (pieces.isEmpty()) {
            return reply(page == 0 ? NO_RESULTS : NO_MORE_RESULTS);
        }
        String text = format(pieces, page);
        if (pieces.size() < PAGE_SIZE) {
            return reply(text);
        }
        String moreCallbackData = String.join("|", MORE_PREFIX, kind, String.valueOf(page + 1), criterion);
        if (moreCallbackData.getBytes(StandardCharsets.UTF_8).length > MAX_CALLBACK_DATA_BYTES) {
            return reply(limit(text + "\n\n" + TOO_LONG_TO_PAGINATE));
        }
        return new TelegramReply(limit(text), moreCallbackData);
    }

    private String format(List<PieceResponseDTO> pieces, int page) {
        StringBuilder text = new StringBuilder("Resultados (página ").append(page + 1).append("):");
        for (PieceResponseDTO piece : pieces) {
            text.append("\n\n#")
                    .append(piece.id())
                    .append(" · ")
                    .append(piece.name())
                    .append('\n')
                    .append(description(piece.description()))
                    .append("\nCargada: ")
                    .append(piece.loadDate())
                    .append("\nDetalle: ")
                    .append(VIEW_LINK_PREFIX)
                    .append(piece.id());
        }
        return text.toString();
    }

    private String description(String description) {
        if (description == null || description.isBlank()) {
            return NO_DESCRIPTION;
        }
        return description.length() > MAX_DESCRIPTION_LENGTH
                ? description.substring(0, MAX_DESCRIPTION_LENGTH) + "…"
                : description;
    }

    /** Safety net for very long piece names: Telegram rejects messages over 4096 characters. */
    private String limit(String text) {
        return text.length() > MAX_MESSAGE_LENGTH
                ? text.substring(0, MAX_MESSAGE_LENGTH - 1) + "…"
                : text;
    }

    private String commandName(String token) {
        int at = token.indexOf('@');
        String command = at >= 0 ? token.substring(0, at) : token;
        return command.toLowerCase(Locale.ROOT);
    }

    private List<String> parseTags(String argument) {
        return Arrays.stream(argument.split(",")).map(String::strip).filter(s -> !s.isEmpty()).toList();
    }

    /** A positive piece id, or null if the text is not one. */
    private Long parsePieceId(String value) {
        try {
            long id = Long.parseLong(value);
            return id > 0 ? id : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer parsePage(String value) {
        try {
            return Integer.valueOf(value);
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private TelegramReply reply(String text) {
        return new TelegramReply(text, null);
    }
}
