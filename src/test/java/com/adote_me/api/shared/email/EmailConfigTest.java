package com.adote_me.api.shared.email;

import com.adote_me.api.shared.email.resend.ResendEmailService;
import com.adote_me.api.shared.email.resend.ResendProperties;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.client.MockClientHttpResponse;
import org.springframework.validation.beanvalidation.LocalValidatorFactoryBean;
import org.springframework.web.client.RestClient;
import tools.jackson.databind.json.JsonMapper;

import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

@ExtendWith(OutputCaptureExtension.class)
class EmailConfigTest {

    private static final String HTML = "<p>token-ficticio</p>";
    private static final String ASSUNTO = "Ative sua conta na AdotE";
    private final List<byte[]> chamadas = new ArrayList<>();
    private final JsonMapper json = new JsonMapper();
    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(PropertiesConfig.class, EmailConfig.class)
            .withBean(LocalValidatorFactoryBean.class)
            .withBean("resendRestClient", RestClient.class, () -> RestClient.builder()
                    .baseUrl("https://example.invalid")
                    .requestInterceptor((request, body, execution) -> {
                        chamadas.add(body);
                        return new MockClientHttpResponse(new byte[0], HttpStatus.OK);
                    }).build())
            .withPropertyValues("EMAIL_ENABLED=true", "EMAIL_FROM=adote@example.org",
                    "RESEND_API_KEY=test-marker", "spring.profiles.active=dev",
                    "EMAIL_ALLOWED_RECIPIENTS= DEV1@Example.org , dev2@example.org ,dev2@example.org");

    @EnableConfigurationProperties({ResendProperties.class, EmailProperties.class})
    static class PropertiesConfig {}

    @ParameterizedTest
    @ValueSource(strings = {"dev", "prod,dev", "dev,test"})
    void restrictsTheOnlyInjectableServiceWheneverDevIsActive(String profiles) {
        runner.withPropertyValues("spring.profiles.active=" + profiles, "adote.email.enabled=true").run(context -> {
            assertThat(context).hasSingleBean(EmailService.class).doesNotHaveBean(ResendEmailService.class);
            var service = context.getBean(EmailService.class);
            assertThat(service).isInstanceOf(EmailDevService.class);
            service.enviar(new EmailMessage("DEV3@example.org", ASSUNTO, HTML));
            assertThat(chamadas).isEmpty();
            service.enviar(new EmailMessage(" dev1@example.org ", ASSUNTO, HTML));
            service.enviar(new EmailMessage("Dev2@example.org", "[DEV] " + ASSUNTO, HTML));
            assertThat(chamadas).hasSize(2);
            assertPayload(0, " dev1@example.org ", "[DEV] " + ASSUNTO);
            assertPayload(1, "Dev2@example.org", "[DEV] " + ASSUNTO);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   ", "outro@example.org"})
    void blocksWithoutLeakingMessageOrRedirecting(String lista, CapturedOutput output) {
        runner.withPropertyValues("EMAIL_ALLOWED_RECIPIENTS=" + lista).run(context -> {
            var config = context.getBean(EmailProperties.class);
            assertThat(config.toString()).doesNotContain("@");
            context.getBean(EmailService.class).enviar(new EmailMessage("bloqueado@example.org", ASSUNTO, HTML));
            assertThat(chamadas).isEmpty();
            assertThat(output.getAll()).contains("Envio bloqueado")
                    .doesNotContain("bloqueado@example.org", "outro@example.org", "token-ficticio",
                            "<p>", "test-marker", ASSUNTO);
        });
    }

    @ParameterizedTest
    @ValueSource(strings = {"invalido", "a@example.org,", "a@example.org, ,b@example.org",
            "dev@example.org,sem@dominio", "invalido@@example.org"})
    void rejectsInvalidConfigurationWithoutPrintingIt(String lista) {
        runner.withPropertyValues("EMAIL_ALLOWED_RECIPIENTS=" + lista).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).hasRootCauseMessage(
                    "Configuração inválida em EMAIL_ALLOWED_RECIPIENTS");
            assertThat(chamadas).isEmpty();
        });
    }

    @Test
    void disabledDoesNotCreateServiceOrRequireValidAllowlist() {
        runner.withPropertyValues("EMAIL_ENABLED=false", "EMAIL_ALLOWED_RECIPIENTS=invalido")
                .run(context -> assertThat(context).hasNotFailed().doesNotHaveBean(EmailService.class));
    }

    @Test
    void productionIgnoresDevConfigurationAndPreservesSubject() {
        runner.withPropertyValues("spring.profiles.active=prod", "EMAIL_ALLOWED_RECIPIENTS=invalido")
                .run(context -> {
                    assertThat(context).hasSingleBean(EmailService.class);
                    var service = context.getBean(EmailService.class);
                    assertThat(service).isInstanceOf(ResendEmailService.class);
                    service.enviar(new EmailMessage("outra@example.org", ASSUNTO, HTML));
                    assertThat(chamadas).hasSize(1);
                    assertPayload(0, "outra@example.org", ASSUNTO);
                });
    }

    private void assertPayload(int index, String to, String subject) {
        var payload = json.readTree(chamadas.get(index));
        assertThat(payload.at("/to/0").asString()).isEqualTo(to);
        assertThat(payload.get("to").size()).isOne();
        assertThat(payload.get("subject").asString()).isEqualTo(subject);
        assertThat(payload.get("html").asString()).isEqualTo(HTML);
        assertThat(payload.get("from").asString()).isEqualTo("adote@example.org");
    }
}
