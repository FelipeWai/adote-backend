package com.adote_me.api.shared.exception;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.adote_me.api.cadastro.exception.AceiteInvalidoException;
import com.adote_me.api.cadastro.exception.CnpjJaCadastradoException;
import com.adote_me.api.cadastro.exception.EmailJaCadastradoException;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Path;
import org.hibernate.exception.ConstraintViolationException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ProblemDetail;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.server.ResponseStatusException;

import java.sql.SQLException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.InstanceOfAssertFactories.list;
import static org.junit.jupiter.params.provider.Arguments.arguments;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class GlobalExceptionHandlerTest {

    private static final String INTERNAL_DETAIL = "Ocorreu um erro interno. Tente novamente mais tarde.";
    private static final String VALIDATION_DETAIL = "Um ou mais campos da requisição são inválidos.";
    private static final String CNPJ_DETAIL = "CNPJ já cadastrado no sistema.";
    private static final String EMAIL_DETAIL = "E-mail já cadastrado no sistema.";
    private static final String SENSITIVE_MESSAGE = "senha-ficticia-interna";
    private static final String SENSITIVE_CAUSE = "contato-interno@example.invalid";

    private final GlobalExceptionHandler handler = new GlobalExceptionHandler();
    private final Logger logger = (Logger) LoggerFactory.getLogger(GlobalExceptionHandler.class);
    private final ListAppender<ILoggingEvent> appender = new ListAppender<>();

    @BeforeEach
    void attachLogAppender() {
        appender.start();
        logger.addAppender(appender);
    }

    @AfterEach
    void detachLogAppender() {
        logger.detachAppender(appender);
        appender.stop();
    }

    @Test
    void shouldReturnPublicCnpjConflict() {
        ProblemDetail problem = handler.handleCnpjJaCadastrado(new CnpjJaCadastradoException(SENSITIVE_MESSAGE));

        assertProblem(problem, HttpStatus.CONFLICT, CodigoErro.CNPJ_JA_CADASTRADO, CNPJ_DETAIL);
        assertThat(errorLogs()).isEmpty();
    }

    @Test
    void shouldReturnPublicEmailConflict() {
        ProblemDetail problem = handler.handleEmailJaCadastrado(new EmailJaCadastradoException(SENSITIVE_MESSAGE));

        assertProblem(problem, HttpStatus.CONFLICT, CodigoErro.EMAIL_JA_CADASTRADO, EMAIL_DETAIL);
        assertThat(errorLogs()).isEmpty();
    }

    @Test
    void shouldReturnPublicAcceptanceError() {
        String message = "É necessário aceitar a política de privacidade.";

        ProblemDetail problem = handler.handleAceiteInvalido(new AceiteInvalidoException(message));

        assertProblem(problem, HttpStatus.BAD_REQUEST, CodigoErro.ACEITE_INVALIDO, message);
    }

    @Test
    void shouldMapAllViolationsWithoutAccessingRejectedValues() {
        ConstraintViolation<?> email = violation("responsavel.email", "E-mail inválido.");
        ConstraintViolation<?> name = violation("ong.nome", "Nome obrigatório.");

        ProblemDetail problem = handler.handleDadosInvalidos(new DadosInvalidosException(Set.of(email, name)));

        assertThat(problem.getStatus()).isEqualTo(400);
        assertThat(problem.getDetail()).isEqualTo(VALIDATION_DETAIL);
        assertThat(problem.getProperties()).containsOnlyKeys("code", "errors")
                .containsEntry("code", CodigoErro.DADOS_INVALIDOS.name());
        assertThat(problem.getProperties().get("errors")).asInstanceOf(list(ErroCampo.class))
                .containsExactlyInAnyOrder(new ErroCampo("responsavel.email", "E-mail inválido."),
                        new ErroCampo("ong.nome", "Nome obrigatório."));
        verify(email, never()).getInvalidValue();
        verify(name, never()).getInvalidValue();
    }

    @ParameterizedTest
    @MethodSource("expectedConflicts")
    void shouldMapNestedUniqueViolationsToTheSameBusinessProblem(String constraint, CodigoErro code) {
        var cause = databaseViolation("23505", constraint);
        var failure = new DataIntegrityViolationException(SENSITIVE_MESSAGE,
                new IllegalStateException("wrapper", new RuntimeException("nested wrapper", cause)));

        ProblemDetail problem = handler.handleDataIntegrityViolation(failure);

        ProblemDetail businessProblem = code == CodigoErro.CNPJ_JA_CADASTRADO
                ? handler.handleCnpjJaCadastrado(new CnpjJaCadastradoException("duplicate"))
                : handler.handleEmailJaCadastrado(new EmailJaCadastradoException("duplicate"));
        assertThat(problem).isEqualTo(businessProblem);
        assertThat(errorLogs()).isEmpty();
    }

    private static Stream<Arguments> expectedConflicts() {
        return Stream.of(
                arguments("uq_ongs_cnpj", CodigoErro.CNPJ_JA_CADASTRADO),
                arguments("uq_usuarios_email", CodigoErro.EMAIL_JA_CADASTRADO)
        );
    }

    @ParameterizedTest
    @MethodSource("internalIntegrityViolations")
    void shouldLogAndHideUnmappedIntegrityViolations(String sqlState, String constraint) {
        var failure = new DataIntegrityViolationException(SENSITIVE_MESSAGE, databaseViolation(sqlState, constraint));

        ProblemDetail problem = handler.handleDataIntegrityViolation(failure);

        assertProblem(problem, HttpStatus.INTERNAL_SERVER_ERROR, CodigoErro.ERRO_INTERNO, INTERNAL_DETAIL);
        assertSafeErrorLog(failure, failure.getStackTrace()[0].toString());
    }

    private static Stream<Arguments> internalIntegrityViolations() {
        return Stream.of(
                arguments("23505", "uq_usuarios_ong"),
                arguments("23505", "uq_desconhecida"),
                arguments("23505", null),
                arguments("23502", null),
                arguments("23503", "fk_usuarios_ong"),
                arguments("23514", "ck_ongs_cnpj"),
                arguments("22001", "uq_ongs_cnpj"),
                arguments(null, "uq_usuarios_email")
        );
    }

    @Test
    void shouldReturnInternalErrorWithoutHibernateConstraintViolation() {
        var failure = new DataIntegrityViolationException(SENSITIVE_MESSAGE, new IllegalStateException(SENSITIVE_CAUSE));

        ProblemDetail problem = handler.handleDataIntegrityViolation(failure);

        assertProblem(problem, HttpStatus.INTERNAL_SERVER_ERROR, CodigoErro.ERRO_INTERNO, INTERNAL_DETAIL);
        assertSafeErrorLog(failure, failure.getStackTrace()[0].toString());
    }

    @ParameterizedTest
    @MethodSource("unexpectedFailures")
    void shouldLogAndHideUnexpectedFailures(Exception failure) throws Exception {
        ProblemDetail problem = handler.handleUnexpectedException(failure);

        assertProblem(problem, HttpStatus.INTERNAL_SERVER_ERROR, CodigoErro.ERRO_INTERNO, INTERNAL_DETAIL);
        assertSafeErrorLog(failure, failure.getStackTrace()[0].toString());
    }

    private static Stream<Exception> unexpectedFailures() {
        return Stream.of(
                new NullPointerException(SENSITIVE_MESSAGE),
                new IllegalStateException(SENSITIVE_MESSAGE, new RuntimeException(SENSITIVE_CAUSE)),
                new jakarta.validation.ConstraintViolationException(SENSITIVE_MESSAGE, Set.of())
        );
    }

    @Test
    void shouldLogUnavailableOriginWhenStackTraceIsEmpty() throws Exception {
        var failure = new IllegalStateException(SENSITIVE_MESSAGE);
        failure.setStackTrace(new StackTraceElement[0]);

        ProblemDetail problem = handler.handleUnexpectedException(failure);

        assertProblem(problem, HttpStatus.INTERNAL_SERVER_ERROR, CodigoErro.ERRO_INTERNO, INTERNAL_DETAIL);
        assertSafeErrorLog(failure, "Origem indisponível");
    }

    @ParameterizedTest
    @MethodSource("frameworkFailures")
    void shouldPropagateTheOriginalFrameworkException(Exception failure) {
        assertThatThrownBy(() -> handler.handleUnexpectedException(failure)).isSameAs(failure);

        assertThat(errorLogs()).isEmpty();
    }

    private static Stream<Exception> frameworkFailures() {
        return Stream.of(
                new AccessDeniedException("denied"),
                new BadCredentialsException("invalid credentials"),
                new IllegalStateException(new AccessDeniedException("denied")),
                new IllegalStateException(new BadCredentialsException("invalid credentials")),
                new AnnotatedNotFoundException(),
                new ResponseStatusException(HttpStatus.GONE),
                new IllegalStateException(new ResponseStatusException(HttpStatus.GONE))
        );
    }

    @ResponseStatus(HttpStatus.NOT_FOUND)
    private static class AnnotatedNotFoundException extends RuntimeException {
    }

    private static ConstraintViolationException databaseViolation(String sqlState, String constraint) {
        return new ConstraintViolationException("Hibernate: " + SENSITIVE_CAUSE,
                new SQLException("SQL: " + SENSITIVE_CAUSE, sqlState), constraint);
    }

    private static ConstraintViolation<?> violation(String field, String message) {
        ConstraintViolation<?> violation = mock(ConstraintViolation.class);
        Path path = mock(Path.class);
        when(path.toString()).thenReturn(field);
        when(violation.getPropertyPath()).thenReturn(path);
        when(violation.getMessage()).thenReturn(message);
        return violation;
    }

    private static void assertProblem(ProblemDetail problem, HttpStatus status, CodigoErro code, String detail) {
        assertThat(problem.getStatus()).isEqualTo(status.value());
        assertThat(problem.getDetail()).isEqualTo(detail);
        assertThat(problem.getProperties()).isEqualTo(Map.of("code", code.name()));
    }

    private List<ILoggingEvent> errorLogs() {
        return appender.list.stream().filter(event -> event.getLevel() == Level.ERROR).toList();
    }

    private void assertSafeErrorLog(Exception failure, String origin) {
        assertThat(errorLogs()).singleElement().satisfies(event -> {
            assertThat(event.getFormattedMessage()).contains(failure.getClass().getName(), origin)
                    .doesNotContain(SENSITIVE_MESSAGE, SENSITIVE_CAUSE);
            assertThat(event.getThrowableProxy()).isNull();
        });
    }
}
