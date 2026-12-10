package com.adote_me.api.shared.exception;

import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpRequest;
import org.springframework.http.ProblemDetail;
import org.springframework.web.ErrorResponse;
import org.springframework.web.servlet.config.annotation.WebMvcConfigurer;

import java.net.URI;
import java.util.List;

@Configuration(proxyBeanMethods = false)
class ProblemDetailMvcConfig implements WebMvcConfigurer {

    private static final URI ABOUT_BLANK = URI.create("about:blank");

    @Override
    public void addErrorResponseInterceptors(List<ErrorResponse.Interceptor> interceptors) {
        interceptors.add(new ErrorResponse.Interceptor() {
            @Override
            public void handleError(ProblemDetail problem, ErrorResponse errorResponse) {
                if (isAdoteProblem(problem)) {
                    problem.setType(ABOUT_BLANK);
                }
            }

            @Override
            public void handleError(ProblemDetail problem, ErrorResponse errorResponse, HttpRequest request) {
                if (isAdoteProblem(problem)) {
                    problem.setType(ABOUT_BLANK);
                    problem.setInstance(URI.create(request.getURI().getRawPath()));
                }
            }
        });
    }

    private static boolean isAdoteProblem(ProblemDetail problem) {
        return problem.getProperties() != null && problem.getProperties().containsKey("code");
    }
}
