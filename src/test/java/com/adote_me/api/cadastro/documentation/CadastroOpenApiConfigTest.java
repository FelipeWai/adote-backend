package com.adote_me.api.cadastro.documentation;

import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroResponse;
import io.swagger.v3.oas.models.Operation;
import io.swagger.v3.oas.models.media.Content;
import io.swagger.v3.oas.models.media.MediaType;
import io.swagger.v3.oas.models.parameters.RequestBody;
import org.junit.jupiter.api.Test;
import org.springframework.http.ResponseEntity;
import org.springframework.web.method.HandlerMethod;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.http.MediaType.APPLICATION_JSON_VALUE;

class CadastroOpenApiConfigTest {

    @Test
    void leavesOtherOperationsUntouchedWhenRegistrationIsAbsent() throws NoSuchMethodException {
        var customizer = new CadastroOpenApiConfig().exemploCadastro("2.7");
        var json = new MediaType();
        var operation = new Operation().requestBody(new RequestBody()
                .content(new Content().addMediaType(APPLICATION_JSON_VALUE, json)));
        var method = OtherController.class.getMethod("cadastrarOng", CadastroRequest.class);
        var handler = new HandlerMethod(new OtherController(), method);

        assertThat(customizer.customize(operation, handler)).isSameAs(operation);
        assertThat(json.getExamples()).isNullOrEmpty();
    }

    static class OtherController {

        public ResponseEntity<CadastroResponse> cadastrarOng(CadastroRequest request) {
            return ResponseEntity.noContent().build();
        }
    }
}