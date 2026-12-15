package com.adote_me.api.security.config;

import com.adote_me.api.shared.exception.CodigoErro;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ProblemDetail;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.net.URI;

@RequiredArgsConstructor
final class FiltroLimiteAtivacao extends OncePerRequestFilter {

    static final RequestMatcher ATIVAR = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/auth/ativacao");
    static final RequestMatcher REENVIAR = PathPatternRequestMatcher.withDefaults()
            .matcher(HttpMethod.POST, "/auth/ativacao/reenviar");

    private final LimitePorIp ativacao;
    private final LimitePorIp reenvio;
    private final JsonMapper mapper;

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        LimitePorIp limite = ATIVAR.matches(request) ? ativacao : REENVIAR.matches(request) ? reenvio : null;
        long espera = limite == null ? 0 : limite.esperaEmSegundos(request.getRemoteAddr());
        if (espera == 0) {
            chain.doFilter(request, response);
            return;
        }

        ProblemDetail problema = ProblemDetail.forStatusAndDetail(HttpStatus.TOO_MANY_REQUESTS,
                "Limite de requisições excedido. Tente novamente mais tarde.");
        problema.setType(URI.create("about:blank"));
        problema.setInstance(URI.create(request.getRequestURI()));
        problema.setProperty("code", CodigoErro.LIMITE_REQUISICOES_EXCEDIDO);
        response.setStatus(problema.getStatus());
        response.setHeader(HttpHeaders.RETRY_AFTER, Long.toString(espera));
        response.setContentType(MediaType.APPLICATION_PROBLEM_JSON_VALUE);
        mapper.writeValue(response.getOutputStream(), problema);
    }
}
