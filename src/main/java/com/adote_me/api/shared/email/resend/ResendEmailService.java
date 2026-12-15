package com.adote_me.api.shared.email.resend;

import com.adote_me.api.shared.email.EmailMessage;
import com.adote_me.api.shared.email.EmailService;
import com.adote_me.api.shared.email.exception.EmailEnvioException;
import com.adote_me.api.shared.email.exception.EmailEnvioException.Motivo;
import org.springframework.http.converter.HttpMessageConversionException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

public class ResendEmailService implements EmailService {

    private final RestClient restClient;
    private final ResendProperties properties;

    public ResendEmailService(
            RestClient restClient,
            ResendProperties properties
    ) {
        this.restClient = restClient;
        this.properties = properties;
    }

    @Override
    public void enviar(EmailMessage mensagem) {
        ResendEmailRequest request = new ResendEmailRequest(
                properties.from(),
                List.of(mensagem.to()),
                mensagem.subject(),
                mensagem.html()
        );

        try {
            restClient.post()
                    .uri("/emails")
                    .body(request)
                    .exchange((httpRequest, response) -> {
                        var status = response.getStatusCode();
                        if (!status.is2xxSuccessful()) {
                            throw new EmailEnvioException(Motivo.RESPOSTA_HTTP, status.value());
                        }
                        return null;
                    });
        } catch (RestClientException | HttpMessageConversionException e) {
            throw new EmailEnvioException(Motivo.COMUNICACAO);
        }
    }
}
