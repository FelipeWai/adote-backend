package com.adote_me.api.cadastro.normalization;

import com.adote_me.api.cadastro.dto.AceiteCadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.dto.EnderecoCadastroRequest;
import com.adote_me.api.cadastro.dto.OngCadastroRequest;
import com.adote_me.api.cadastro.dto.ResponsavelCadastroRequest;
import com.adote_me.api.usuario.enums.TipoDocumento;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;

@Isolated("Temporarily changes the JVM default locale")
class CadastroNormalizerTest {

    private static final String PASSWORD = "  FiCtitious#9-e\u0301  ";

    private final CadastroNormalizer normalizer = new CadastroNormalizer();

    @Test
    void shouldStripNamesAndPreserveInternalSpaces() {
        CadastroRequest request = registration();

        CadastroRequest normalized = normalizer.normalize(request);

        assertThat(normalized.ong().nome()).isEqualTo("Amigos  dos Animais");
        assertThat(normalized.responsavel().nome()).isEqualTo("Iara  Silva");
    }

    @Test
    void shouldStripRequiredAddressFieldsAndPreserveInternalSpaces() {
        CadastroRequest request = registration();

        EnderecoCadastroRequest normalized = normalizer.normalize(request).endereco();

        assertThat(normalized.logradouro()).isEqualTo("Rua  das Flores");
        assertThat(normalized.numero()).isEqualTo("12 A");
        assertThat(normalized.cidade()).isEqualTo("Sao  Paulo");
    }

    @Test
    void shouldLowercaseEmail() {
        CadastroRequest request = registration();

        String email = normalizer.normalize(request).responsavel().email();

        assertThat(email).isEqualTo("iara@example.com");
    }

    @Test
    void shouldLowercaseEmailIndependentlyOfDefaultLocale() {
        CadastroRequest request = registration();
        Locale original = Locale.getDefault();
        Locale originalDisplay = Locale.getDefault(Locale.Category.DISPLAY);
        Locale originalFormat = Locale.getDefault(Locale.Category.FORMAT);

        String email;
        try {
            Locale.setDefault(Locale.forLanguageTag("tr-TR"));
            email = normalizer.normalize(request).responsavel().email();
        } finally {
            Locale.setDefault(original);
            Locale.setDefault(Locale.Category.DISPLAY, originalDisplay);
            Locale.setDefault(Locale.Category.FORMAT, originalFormat);
        }

        assertThat(email).isEqualTo("iara@example.com");
    }

    @Test
    void shouldStripPopulatedOptionalAddressFields() {
        CadastroRequest request = registration();

        EnderecoCadastroRequest normalized = normalizer.normalize(request).endereco();

        assertThat(normalized.complemento()).isEqualTo("Casa 2");
        assertThat(normalized.bairro()).isEqualTo("Vila  Nova");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\u2003"})
    void shouldReturnNullForMissingOrBlankOptionalAddressFields(String value) {
        CadastroRequest request = registration(value, value);

        EnderecoCadastroRequest normalized = normalizer.normalize(request).endereco();

        assertThat(normalized.complemento()).isNull();
        assertThat(normalized.bairro()).isNull();
    }

    @Test
    void shouldPreservePasswordExactly() {
        CadastroRequest request = registration();

        String password = normalizer.normalize(request).responsavel().senha();

        assertThat(PASSWORD.equals(password)).as("password is preserved exactly").isTrue();
    }

    @Test
    void shouldPreserveIdentifiersPhoneAndState() {
        CadastroRequest request = registration();

        CadastroRequest normalized = normalizer.normalize(request);

        assertThat(normalized.ong().cnpj()).isEqualTo("ABCDEF12345678");
        assertThat(normalized.ong().telefone()).isEqualTo("11900000000");
        assertThat(normalized.responsavel().cpf()).isEqualTo("01234567890");
        assertThat(normalized.endereco().cep()).isEqualTo("01234567");
        assertThat(normalized.endereco().uf()).isEqualTo("SP");
    }

    @Test
    void shouldReuseOriginalAcceptanceListAndPreserveItsContents() {
        CadastroRequest request = registration();
        List<AceiteCadastroRequest> originalList = request.aceites();
        AceiteCadastroRequest terms = originalList.get(0);
        AceiteCadastroRequest privacy = originalList.get(1);

        CadastroRequest normalized = normalizer.normalize(request);

        assertThat(normalized.aceites()).isSameAs(originalList);
        assertThat(originalList).containsExactly(
                new AceiteCadastroRequest(TipoDocumento.TERMOS_USO, "1.0"),
                new AceiteCadastroRequest(TipoDocumento.POLITICA_PRIVACIDADE, "2.0")
        );
        assertThat(originalList.get(0)).isSameAs(terms);
        assertThat(originalList.get(1)).isSameAs(privacy);
    }

    @Test
    void shouldReturnNewRequestWithoutChangingOriginal() {
        CadastroRequest request = registration();
        CadastroRequest original = registration();

        CadastroRequest normalized = normalizer.normalize(request);

        assertThat(normalized == request).as("normalization returns a new request").isFalse();
        assertEquivalentRegistration(request, original);
    }

    @Test
    void shouldProduceEquivalentDataWhenNormalizedAgain() {
        CadastroRequest normalized = normalizer.normalize(registration());

        CadastroRequest normalizedAgain = normalizer.normalize(normalized);

        assertEquivalentRegistration(normalizedAgain, normalized);
    }

    private void assertEquivalentRegistration(CadastroRequest actual, CadastroRequest expected) {
        assertThat(actual.ong()).isEqualTo(expected.ong());
        assertThat(actual.endereco()).isEqualTo(expected.endereco());
        assertThat(actual.responsavel().nome()).isEqualTo(expected.responsavel().nome());
        assertThat(actual.responsavel().cpf()).isEqualTo(expected.responsavel().cpf());
        assertThat(actual.responsavel().email()).isEqualTo(expected.responsavel().email());
        assertThat(expected.responsavel().senha().equals(actual.responsavel().senha()))
                .as("password is preserved exactly")
                .isTrue();
        assertThat(actual.aceites()).isEqualTo(expected.aceites());
    }

    private CadastroRequest registration() {
        return registration("\u2003Casa 2  ", "  Vila  Nova\u2003");
    }

    private CadastroRequest registration(String complemento, String bairro) {
        return new CadastroRequest(
                new OngCadastroRequest("\u2003Amigos  dos Animais  ", "ABCDEF12345678", "11900000000"),
                new EnderecoCadastroRequest(
                        "01234567", "  Rua  das Flores\u2003", "  12 A  ",
                        complemento, bairro, "  Sao  Paulo  ", "SP"
                ),
                new ResponsavelCadastroRequest("  Iara  Silva  ", "01234567890", "IARA@Example.COM", PASSWORD),
                new ArrayList<>(List.of(
                        new AceiteCadastroRequest(TipoDocumento.TERMOS_USO, "1.0"),
                        new AceiteCadastroRequest(TipoDocumento.POLITICA_PRIVACIDADE, "2.0")
                ))
        );
    }
}
