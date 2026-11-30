package ar.edu.unsam.ddso.tp.exception;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

import ar.edu.unsam.ddso.tp.model.exceptions.PieceNameRequiredException;
import ar.edu.unsam.ddso.tp.model.exceptions.TagInUseException;
import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import java.util.Map;
import java.util.Set;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.HttpRequestMethodNotSupportedException;
import org.springframework.web.bind.MissingServletRequestParameterException;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

/**
 * Calls each handler method directly, without Spring. The Spring exceptions are mocked: only the
 * getters the handler uses are stubbed, so the test does not depend on their constructors.
 */
class GlobalExceptionHandlerTest {

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();

    @Test
    void aDomainExceptionIsABadRequestWithItsMessage() {
        // When
        ResponseEntity<Map<String, String>> response =
                handler.handleDomain(new PieceNameRequiredException());

        // Then
        assertError(response, HttpStatus.BAD_REQUEST, "The piece name is required");
    }

    @Test
    void aTagInUseIsAConflict() {
        // When
        ResponseEntity<Map<String, String>> response =
                handler.handleConflict(new TagInUseException());

        // Then
        assertError(response, HttpStatus.CONFLICT, "The tag is in use and cannot be deleted");
    }

    @Test
    void aMissingResourceIsANotFoundWithItsMessage() {
        // When
        ResponseEntity<Map<String, String>> response =
                handler.handleNotFound(new ResourceNotFoundException("Tag not found: 9"));

        // Then
        assertError(response, HttpStatus.NOT_FOUND, "Tag not found: 9");
    }

    @Test
    void anInvalidRequestIsABadRequestWithItsMessage() {
        // When
        ResponseEntity<Map<String, String>> response =
                handler.handleInvalidRequest(new InvalidRequestException("tagId is required"));

        // Then
        assertError(response, HttpStatus.BAD_REQUEST, "tagId is required");
    }

    @Test
    void anUnreadableBodyIsABadRequestWithAFixedMessage() {
        // Given
        HttpMessageNotReadableException ex = mock(HttpMessageNotReadableException.class);

        // When
        ResponseEntity<Map<String, String>> response = handler.handleUnreadableBody(ex);

        // Then
        assertError(response, HttpStatus.BAD_REQUEST, "Malformed or missing request body");
    }

    @Test
    void aParameterOfTheWrongTypeIsABadRequestNamingTheParameter() {
        // Given
        MethodArgumentTypeMismatchException ex = mock(MethodArgumentTypeMismatchException.class);
        when(ex.getName()).thenReturn("page");

        // When
        ResponseEntity<Map<String, String>> response = handler.handleTypeMismatch(ex);

        // Then
        assertError(response, HttpStatus.BAD_REQUEST, "Invalid value for parameter 'page'");
    }

    @Test
    void aMissingParameterIsABadRequestNamingTheParameter() {
        // Given
        MissingServletRequestParameterException ex =
                mock(MissingServletRequestParameterException.class);
        when(ex.getParameterName()).thenReturn("name");

        // When
        ResponseEntity<Map<String, String>> response = handler.handleMissingParameter(ex);

        // Then
        assertError(response, HttpStatus.BAD_REQUEST, "Missing parameter 'name'");
    }

    @Test
    void anUnsupportedMethodIsA405WithTheAllowHeader() {
        // Given
        HttpRequestMethodNotSupportedException ex =
                mock(HttpRequestMethodNotSupportedException.class);
        when(ex.getMethod()).thenReturn("PATCH");
        when(ex.getSupportedHttpMethods()).thenReturn(Set.of(HttpMethod.PUT, HttpMethod.DELETE));

        // When
        ResponseEntity<Map<String, String>> response = handler.handleMethodNotSupported(ex);

        // Then
        assertError(response, HttpStatus.METHOD_NOT_ALLOWED, "Method PATCH is not supported here");
        assertEquals(Set.of(HttpMethod.PUT, HttpMethod.DELETE), response.getHeaders().getAllow());
    }

    @Test
    void anUnsupportedMethodWithoutKnownAlternativesHasNoAllowHeader() {
        // Given
        HttpRequestMethodNotSupportedException ex =
                mock(HttpRequestMethodNotSupportedException.class);
        when(ex.getMethod()).thenReturn("PATCH");
        when(ex.getSupportedHttpMethods()).thenReturn(null);

        // When
        ResponseEntity<Map<String, String>> response = handler.handleMethodNotSupported(ex);

        // Then
        assertError(response, HttpStatus.METHOD_NOT_ALLOWED, "Method PATCH is not supported here");
        assertFalse(response.getHeaders().containsHeader("Allow"));
    }

    @Test
    void anUnsupportedContentTypeIsA415() {
        // Given
        HttpMediaTypeNotSupportedException ex = mock(HttpMediaTypeNotSupportedException.class);

        // When
        ResponseEntity<Map<String, String>> response = handler.handleMediaTypeNotSupported(ex);

        // Then
        assertError(
                response,
                HttpStatus.UNSUPPORTED_MEDIA_TYPE,
                "Content-Type must be application/json");
    }

    @Test
    void anUnknownPathIsANotFoundWithThePath() {
        // Given
        NoResourceFoundException ex = mock(NoResourceFoundException.class);
        when(ex.getResourcePath()).thenReturn("no-such-path");

        // When
        ResponseEntity<Map<String, String>> response = handler.handleNoResource(ex);

        // Then
        assertError(response, HttpStatus.NOT_FOUND, "Not found: /no-such-path");
    }

    @Test
    void aSpringExceptionWithAStatusKeepsItWithAFixedMessage() {
        // Given
        ResponseStatusException ex =
                new ResponseStatusException(HttpStatus.CONFLICT, "internal detail");

        // When
        ResponseEntity<Map<String, String>> response = handler.handleUnexpected(ex);

        // Then
        assertError(response, HttpStatus.CONFLICT, "Request could not be processed");
    }

    @Test
    void aServerErrorStatusIsLoggedBeforeResponding() {
        // Given
        ResponseStatusException ex =
                new ResponseStatusException(HttpStatus.INTERNAL_SERVER_ERROR, "internal detail");
        ListAppender<ILoggingEvent> appender = attachLogAppender();

        try {
            // When
            ResponseEntity<Map<String, String>> response = handler.handleUnexpected(ex);

            // Then
            assertError(response, HttpStatus.INTERNAL_SERVER_ERROR, "Request could not be processed");
            assertEquals(1, appender.list.size());
            ILoggingEvent event = appender.list.get(0);
            assertEquals(Level.ERROR, event.getLevel());
            assertNotNull(event.getThrowableProxy());
            assertEquals(
                    ResponseStatusException.class.getName(),
                    event.getThrowableProxy().getClassName());
        } finally {
            detachLogAppender(appender);
        }
    }

    @Test
    void aClientErrorStatusIsNotLogged() {
        // Given
        ResponseStatusException ex =
                new ResponseStatusException(HttpStatus.CONFLICT, "internal detail");
        ListAppender<ILoggingEvent> appender = attachLogAppender();

        try {
            // When
            ResponseEntity<Map<String, String>> response = handler.handleUnexpected(ex);

            // Then
            assertError(response, HttpStatus.CONFLICT, "Request could not be processed");
            assertTrue(appender.list.isEmpty());
        } finally {
            detachLogAppender(appender);
        }
    }

    @Test
    void anyOtherExceptionIsAnInternalServerErrorWithoutItsMessage() {
        // Given
        RuntimeException ex = new IllegalStateException("internal detail");

        // When
        ResponseEntity<Map<String, String>> response = handler.handleUnexpected(ex);

        // Then
        assertError(response, HttpStatus.INTERNAL_SERVER_ERROR, "Internal server error");
    }

    // ---------- Asserts ----------

    private ListAppender<ILoggingEvent> attachLogAppender() {
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        ListAppender<ILoggingEvent> appender = new ListAppender<>();
        appender.start();
        logger.addAppender(appender);
        return appender;
    }

    private void detachLogAppender(ListAppender<ILoggingEvent> appender) {
        Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
        logger.detachAppender(appender);
    }

    private void assertError(
            ResponseEntity<Map<String, String>> response, HttpStatus status, String message) {
        assertEquals(status, response.getStatusCode());
        assertEquals(Map.of("error", message), response.getBody());
    }
}
