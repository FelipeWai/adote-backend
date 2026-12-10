package com.adote_me.api.cadastro.documentation;

import com.adote_me.api.cadastro.dto.CadastroRequest;
import io.swagger.v3.oas.models.examples.Example;
import org.springdoc.core.customizers.OperationCustomizer;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;

import java.util.Arrays;
import java.util.List;
import java.util.Map;

@Configuration(proxyBeanMethods = false)
@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true")
class CadastroOpenApiConfig {

    @Bean
    OperationCustomizer exemploCadastro(
            @Value("${adote.documentos.politica-privacidade.versao-vigente}") String versaoVigente
    ) {
        return (operation, handlerMethod) -> {
            var method = handlerMethod.getMethod();
            if (CadastroApi.class.isAssignableFrom(handlerMethod.getBeanType())
                    && method.getName().equals("cadastrarOng")
                    && Arrays.equals(method.getParameterTypes(), new Class<?>[]{CadastroRequest.class})) {
                operation.getRequestBody().getContent().get(MediaType.APPLICATION_JSON_VALUE)
                        .addExamples("cadastroValido", exemploValido(versaoVigente));
            }
            return operation;
        };
    }

    private Example exemploValido(String versaoVigente) {
        return new Example().summary("Cadastro válido").value(Map.of(
                "ong", Map.of("nome", "Abrigo Fictício", "cnpj", "70B0XZ010UTA84",
                        "telefone", "11900000000"),
                "endereco", Map.of("cep", "01001000", "logradouro", "Rua de Teste",
                        "numero", "10", "bairro", "Centro", "cidade", "São Paulo", "uf", "SP"),
                "responsavel", Map.of("nome", "Pessoa Fictícia", "cpf", "52998224725",
                        "email", "contato@example.invalid", "senha", "exemplo-ficticio"),
                "aceites", List.of(Map.of("tipoDocumento", "POLITICA_PRIVACIDADE",
                        "versaoDocumento", versaoVigente))
        ));
    }
}
