package com.adote_me.api.shared.exception;

import com.adote_me.api.cadastro.exception.AceiteInvalidoException;
import com.adote_me.api.cadastro.exception.CnpjJaCadastradoException;
import com.adote_me.api.cadastro.exception.EmailJaCadastradoException;
import com.adote_me.api.usuario.ativacao.exception.TokenAtivacaoInvalidoException;
import lombok.extern.slf4j.Slf4j;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.core.annotation.AnnotatedElementUtils;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ProblemDetail;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.AuthenticationException;
import org.springframework.web.HttpMediaTypeNotSupportedException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

import java.util.List;

@Slf4j
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

    private static final String SQLSTATE_UNIQUE_VIOLATION = "23505";

    private static final String CONSTRAINT_ONG_CNPJ = "uq_ongs_cnpj";
    private static final String CONSTRAINT_USUARIO_EMAIL = "uq_usuarios_email";

    @Override
    protected ResponseEntity<Object> handleMethodArgumentNotValid(
            MethodArgumentNotValidException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        List<ErroCampo> erros = ex.getBindingResult()
                .getFieldErrors()
                .stream()
                .map(error -> new ErroCampo(
                        error.getField(),
                        error.getDefaultMessage()
                ))
                .toList();

        ProblemDetail problem = criarProblemaValidacao(erros);

        return handleExceptionInternal(
                ex,
                problem,
                headers,
                status,
                request
        );
    }

    @ExceptionHandler(TokenAtivacaoInvalidoException.class)
    public ProblemDetail handleTokenInvalido(TokenAtivacaoInvalidoException ex) {
        return criarProblema(HttpStatus.BAD_REQUEST, CodigoErro.TOKEN_ATIVACAO_INVALIDO, ex.getMessage());
    }

    @ExceptionHandler(DadosInvalidosException.class)
    public ProblemDetail handleDadosInvalidos(
            DadosInvalidosException ex
    ) {
        List<ErroCampo> erros = ex.getConstraintViolations()
                .stream()
                .map(violation -> new ErroCampo(
                        violation.getPropertyPath().toString(),
                        violation.getMessage()
                ))
                .toList();

        return criarProblemaValidacao(erros);
    }

    @ExceptionHandler(CnpjJaCadastradoException.class)
    public ProblemDetail handleCnpjJaCadastrado(
            CnpjJaCadastradoException ex
    ) {
        return criarProblemaCnpjDuplicado();
    }

    @ExceptionHandler(EmailJaCadastradoException.class)
    public ProblemDetail handleEmailJaCadastrado(
            EmailJaCadastradoException ex
    ) {
        return criarProblemaEmailDuplicado();
    }

    @ExceptionHandler(AceiteInvalidoException.class)
    public ProblemDetail handleAceiteInvalido(
            AceiteInvalidoException ex
    ) {
        return criarProblema(
                HttpStatus.BAD_REQUEST,
                CodigoErro.ACEITE_INVALIDO,
                ex.getMessage()
        );
    }

    @Override
    protected ResponseEntity<Object> handleHttpMessageNotReadable(
            HttpMessageNotReadableException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemDetail problem = criarProblema(
                status,
                CodigoErro.REQUISICAO_INVALIDA,
                "O corpo da requisição é inválido ou está malformado."
        );

        return handleExceptionInternal(
                ex,
                problem,
                headers,
                status,
                request
        );
    }

    @Override
    protected ResponseEntity<Object> handleHttpMediaTypeNotSupported(
            HttpMediaTypeNotSupportedException ex,
            HttpHeaders headers,
            HttpStatusCode status,
            WebRequest request
    ) {
        ProblemDetail problem = criarProblema(
                status,
                CodigoErro.TIPO_CONTEUDO_NAO_SUPORTADO,
                "O tipo de conteúdo da requisição não é suportado."
        );

        return handleExceptionInternal(
                ex,
                problem,
                headers,
                status,
                request
        );
    }

    @ExceptionHandler(DataIntegrityViolationException.class)
    public ProblemDetail handleDataIntegrityViolation(
            DataIntegrityViolationException ex
    ) {
        ConstraintViolationException violation =
                encontrarViolacaoConstraint(ex);

        if (violation != null
                && SQLSTATE_UNIQUE_VIOLATION.equals(violation.getSQLState())) {

            String constraint = violation.getConstraintName();

            if (CONSTRAINT_ONG_CNPJ.equals(constraint)) {
                return criarProblemaCnpjDuplicado();
            }

            if (CONSTRAINT_USUARIO_EMAIL.equals(constraint)) {
                return criarProblemaEmailDuplicado();
            }
        }

        registrarErroInterno(ex);

        return criarProblemaInterno();
    }

    @ExceptionHandler(Exception.class)
    public ProblemDetail handleUnexpectedException(
            Exception ex
    ) throws Exception {

        if (devePropagarExcecao(ex)) {
            throw ex;
        }

        registrarErroInterno(ex);

        return criarProblemaInterno();
    }

    private ProblemDetail criarProblema(
            HttpStatusCode status,
            CodigoErro codigo,
            String mensagem
    ) {
        ProblemDetail problem =
                ProblemDetail.forStatusAndDetail(status, mensagem);

        problem.setProperty("code", codigo.name());

        return problem;
    }

    private ProblemDetail criarProblemaValidacao(
            List<ErroCampo> erros
    ) {
        ProblemDetail problem = criarProblema(
                HttpStatus.BAD_REQUEST,
                CodigoErro.DADOS_INVALIDOS,
                "Um ou mais campos da requisição são inválidos."
        );

        problem.setProperty("errors", erros);

        return problem;
    }

    private ProblemDetail criarProblemaCnpjDuplicado() {
        return criarProblema(
                HttpStatus.CONFLICT,
                CodigoErro.CNPJ_JA_CADASTRADO,
                "CNPJ já cadastrado no sistema."
        );
    }

    private ProblemDetail criarProblemaEmailDuplicado() {
        return criarProblema(
                HttpStatus.CONFLICT,
                CodigoErro.EMAIL_JA_CADASTRADO,
                "E-mail já cadastrado no sistema."
        );
    }

    private ProblemDetail criarProblemaInterno() {
        return criarProblema(
                HttpStatus.INTERNAL_SERVER_ERROR,
                CodigoErro.ERRO_INTERNO,
                "Ocorreu um erro interno. Tente novamente mais tarde."
        );
    }

    private ConstraintViolationException encontrarViolacaoConstraint(
            Throwable ex
    ) {
        Throwable causa = ex;

        while (causa != null) {
            if (causa instanceof ConstraintViolationException violation) {
                return violation;
            }

            causa = causa.getCause();
        }

        return null;
    }

    private void registrarErroInterno(Throwable ex) {
        StackTraceElement[] stackTrace = ex.getStackTrace();

        String origem = stackTrace.length > 0
                ? stackTrace[0].toString()
                : "Origem indisponível";

        log.error(
                "Falha interna. Tipo: {}. Origem: {}",
                ex.getClass().getName(),
                origem
        );
    }

    private boolean devePropagarExcecao(Throwable ex) {
        Throwable causa = ex;

        while (causa != null) {
            if (causa instanceof AccessDeniedException
                    || causa instanceof AuthenticationException
                    || causa instanceof ResponseStatusException
                    || AnnotatedElementUtils.hasAnnotation(
                    causa.getClass(),
                    ResponseStatus.class
            )) {
                return true;
            }

            causa = causa.getCause();
        }

        return false;
    }
}
