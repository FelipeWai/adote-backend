package com.adote_me.api.cadastro.validation;

import com.adote_me.api.cadastro.dto.AceiteCadastroRequest;
import com.adote_me.api.cadastro.exception.AceiteInvalidoException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;

import static com.adote_me.api.usuario.enums.TipoDocumento.POLITICA_PRIVACIDADE;
import static com.adote_me.api.usuario.enums.TipoDocumento.TERMOS_USO;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class AceiteValidatorTest {

    private final AceiteValidator validator = new AceiteValidator("1.0");

    @Test
    void shouldAllowValidCurrentVersionConfiguration() {
        String currentVersion = "1.0";

        assertThatCode(() -> new AceiteValidator(currentVersion)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = "   ")
    void shouldRejectMissingOrBlankCurrentVersionConfiguration(String currentVersion) {
        assertThatThrownBy(() -> new AceiteValidator(currentVersion)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldAllowCurrentVersionConfigurationWithThirtyCharacters() {
        String currentVersion = "1".repeat(30);

        assertThatCode(() -> new AceiteValidator(currentVersion)).doesNotThrowAnyException();
    }

    @Test
    void shouldRejectCurrentVersionConfigurationWithThirtyOneCharacters() {
        String currentVersion = "1".repeat(31);

        assertThatThrownBy(() -> new AceiteValidator(currentVersion)).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void shouldAcceptTheCurrentPrivacyPolicyVersion() {
        List<AceiteCadastroRequest> acceptances = List.of(privacyPolicy("1.0"));

        assertThatCode(() -> validator.validate(acceptances)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.9", "2.0", "1.00", " 1.0 "})
    void shouldRejectPrivacyPolicyVersionsThatDoNotExactlyMatchTheCurrentVersion(String version) {
        List<AceiteCadastroRequest> acceptances = List.of(privacyPolicy(version));

        assertThatThrownBy(() -> validator.validate(acceptances))
                .isInstanceOf(AceiteInvalidoException.class)
                .hasMessageContaining("não corresponde à versão vigente");
    }

    @ParameterizedTest
    @ValueSource(strings = {"1.0", "0.9"})
    void shouldRejectDuplicatePrivacyPolicyAcceptancesRegardlessOfTheSecondVersion(String secondVersion) {
        List<AceiteCadastroRequest> acceptances = List.of(privacyPolicy("1.0"), privacyPolicy(secondVersion));

        assertThatThrownBy(() -> validator.validate(acceptances))
                .isInstanceOf(AceiteInvalidoException.class)
                .hasMessageContaining("mesmo tipo de documento mais de uma vez");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("acceptancesIncludingTermsOfUse")
    void shouldRejectTermsOfUseRegardlessOfTheirPosition(
            String scenario, List<AceiteCadastroRequest> acceptances
    ) {
        assertThatThrownBy(() -> validator.validate(acceptances))
                .isInstanceOf(AceiteInvalidoException.class)
                .hasMessageContaining("não está disponível para aceite");
    }

    @Test
    void shouldRejectAnEmptyListBecausePrivacyPolicyAcceptanceIsRequired() {
        List<AceiteCadastroRequest> acceptances = List.of();

        assertThatThrownBy(() -> validator.validate(acceptances))
                .isInstanceOf(AceiteInvalidoException.class)
                .hasMessageContaining("aceite da política de privacidade é obrigatório");
    }

    @Test
    void shouldUseTheConfiguredPrivacyPolicyVersion() {
        AceiteValidator validatorForVersionTwo = new AceiteValidator("2.0");
        List<AceiteCadastroRequest> currentAcceptances = List.of(privacyPolicy("2.0"));
        List<AceiteCadastroRequest> previousAcceptances = List.of(privacyPolicy("1.0"));

        assertThatCode(() -> validatorForVersionTwo.validate(currentAcceptances)).doesNotThrowAnyException();
        assertThatThrownBy(() -> validatorForVersionTwo.validate(previousAcceptances))
                .isInstanceOf(AceiteInvalidoException.class)
                .hasMessageContaining("não corresponde à versão vigente");
    }

    @Test
    void shouldLeaveTheOriginalListUnchangedAfterSuccessfulValidation() {
        List<AceiteCadastroRequest> original = List.of(privacyPolicy("1.0"));
        List<AceiteCadastroRequest> acceptances = new ArrayList<>(original);

        validator.validate(acceptances);

        assertThat(acceptances).containsExactlyElementsOf(original);
    }

    @Test
    void shouldLeaveTheOriginalListUnchangedAfterFailedValidation() {
        List<AceiteCadastroRequest> original = List.of(privacyPolicy("1.0"), privacyPolicy("0.9"));
        List<AceiteCadastroRequest> acceptances = new ArrayList<>(original);

        assertThatThrownBy(() -> validator.validate(acceptances)).isInstanceOf(AceiteInvalidoException.class);
        assertThat(acceptances).containsExactlyElementsOf(original);
    }

    @Test
    void shouldAllowConsecutiveValidCallsOnTheSameValidator() {
        List<AceiteCadastroRequest> firstAcceptances = List.of(privacyPolicy("1.0"));
        List<AceiteCadastroRequest> secondAcceptances = List.of(privacyPolicy("1.0"));

        validator.validate(firstAcceptances);

        assertThatCode(() -> validator.validate(secondAcceptances)).doesNotThrowAnyException();
    }

    @Test
    void shouldAllowAValidCallAfterAFailedCallOnTheSameValidator() {
        List<AceiteCadastroRequest> invalidAcceptances = List.of(privacyPolicy("1.0"), privacyPolicy("1.0"));
        List<AceiteCadastroRequest> validAcceptances = List.of(privacyPolicy("1.0"));

        assertThatThrownBy(() -> validator.validate(invalidAcceptances)).isInstanceOf(AceiteInvalidoException.class);
        assertThatCode(() -> validator.validate(validAcceptances)).doesNotThrowAnyException();
    }

    private static Stream<Arguments> acceptancesIncludingTermsOfUse() {
        AceiteCadastroRequest termsOfUse = new AceiteCadastroRequest(TERMOS_USO, "1.0");
        AceiteCadastroRequest privacyPolicy = privacyPolicy("1.0");

        return Stream.of(
                Arguments.of("Terms of use alone", List.of(termsOfUse)),
                Arguments.of("Privacy policy followed by terms of use", List.of(privacyPolicy, termsOfUse)),
                Arguments.of("Terms of use followed by privacy policy", List.of(termsOfUse, privacyPolicy))
        );
    }

    private static AceiteCadastroRequest privacyPolicy(String version) {
        return new AceiteCadastroRequest(POLITICA_PRIVACIDADE, version);
    }
}
