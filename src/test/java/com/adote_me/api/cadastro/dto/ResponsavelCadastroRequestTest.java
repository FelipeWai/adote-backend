package com.adote_me.api.cadastro.dto;

import com.adote_me.api.usuario.enums.TipoDocumento;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import org.hibernate.validator.constraints.br.CPF;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.annotation.Annotation;
import java.util.List;
import java.util.Set;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class ResponsavelCadastroRequestTest {

    private static final String SUPPLEMENTARY_CHARACTER = "\uD83D\uDC36";
    private static final String PROTECTED_REPRESENTATION = "ResponsavelCadastroRequest[dadosProtegidos]";

    private static ValidatorFactory validatorFactory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        validatorFactory = Validation.buildDefaultValidatorFactory();
        validator = validatorFactory.getValidator();
    }

    @AfterAll
    static void closeValidatorFactory() {
        if (validatorFactory != null) {
            validatorFactory.close();
        }
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validCpfs")
    void shouldAcceptCanonicalCpf(String scenario, String cpf) {
        ResponsavelCadastroRequest request = new ResponsavelCadastroRequest(
                "Iara Exemplo", cpf, "iara@example.com", "Fictitious#42"
        );

        int violationCount = validator.validateProperty(request, "cpf").size();

        assertThat(violationCount).isZero();
    }

    private static Stream<Arguments> validCpfs() {
        return Stream.of(
                arguments("valid CPF without separators", "37879695001"),
                arguments("valid CPF with a leading zero", "01234567890")
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCpfs")
    void shouldRejectInvalidCpf(String scenario, String cpf, Class<? extends Annotation> expectedConstraint) {
        ResponsavelCadastroRequest request = new ResponsavelCadastroRequest(
                "Iara Exemplo", cpf, "iara@example.com", "Fictitious#42"
        );

        var constraints = validator.validateProperty(request, "cpf").stream()
                .<Class<? extends Annotation>>map(violation -> violation.getConstraintDescriptor()
                        .getAnnotation().annotationType())
                .toList();

        assertThat(constraints).contains(expectedConstraint);
    }

    private static Stream<Arguments> invalidCpfs() {
        return Stream.of(
                arguments("wrong check digit", "37879695002", CPF.class),
                arguments("repeated digits", "11111111111", CPF.class),
                arguments("valid CPF with separators", "378.796.950-01", Pattern.class),
                arguments("ten digits", "3787969500", Pattern.class),
                arguments("twelve digits", "378796950010", Pattern.class),
                arguments("letter among digits", "A7879695001", Pattern.class),
                arguments("space among digits", "37879 95001", Pattern.class),
                arguments("non-ASCII digit", "\u06637879695001", Pattern.class),
                arguments("null CPF", null, NotBlank.class),
                arguments("empty CPF", "", NotBlank.class),
                arguments("whitespace-only CPF", "   ", NotBlank.class)
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidPasswords")
    void shouldRejectInvalidPassword(String scenario, String password,
                                     Set<Class<? extends Annotation>> expectedConstraints) {
        ResponsavelCadastroRequest request = responsiblePerson(password);

        Set<ConstraintViolation<ResponsavelCadastroRequest>> violations =
                validator.validateProperty(request, "senha");

        assertThat(violations.size()).isEqualTo(expectedConstraints.size());
        for (ConstraintViolation<ResponsavelCadastroRequest> violation : violations) {
            assertThat(violation.getPropertyPath().toString()).isEqualTo("senha");
        }
        List<Class<? extends Annotation>> actualConstraints = violations.stream()
                .<Class<? extends Annotation>>map(
                        violation -> violation.getConstraintDescriptor().getAnnotation().annotationType()
                )
                .toList();
        assertThat(actualConstraints).containsExactlyInAnyOrderElementsOf(expectedConstraints);
    }

    private static Stream<Arguments> invalidPasswords() {
        return Stream.of(
                arguments("null password", null, Set.of(NotBlank.class)),
                arguments("empty password", "", Set.of(NotBlank.class, Size.class)),
                arguments("eight spaces", " ".repeat(8), Set.of(NotBlank.class)),
                arguments("seven characters", "a".repeat(7), Set.of(Size.class)),
                arguments("129 characters", "a".repeat(129), Set.of(Size.class)),
                arguments("three supplementary characters and one letter",
                        SUPPLEMENTARY_CHARACTER.repeat(3) + "a", Set.of(Size.class)),
                arguments("64 supplementary characters and one letter",
                        SUPPLEMENTARY_CHARACTER.repeat(64) + "a", Set.of(Size.class))
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("validPasswords")
    void shouldAcceptValidPassword(String scenario, String password) {
        ResponsavelCadastroRequest request = responsiblePerson(password);

        int violationCount = validator.validateProperty(request, "senha").size();

        assertThat(violationCount).isZero();
    }

    private static Stream<Arguments> validPasswords() {
        return Stream.of(
                arguments("exactly eight characters", "Ab cd#12"),
                arguments("exactly 128 characters", "a".repeat(128)),
                arguments("lowercase letters only", "abcdefghij"),
                arguments("uppercase letters only", "ABCDEFGHIJ"),
                arguments("digits only", "0123456789"),
                arguments("letters and digits without special characters", "Abcd1234"),
                arguments("internal spaces", "abcd  efgh"),
                arguments("leading and trailing spaces", "  abcdef  "),
                arguments("accents, supplementary and special characters", "caf\u00e9#2026" + SUPPLEMENTARY_CHARACTER),
                arguments("four supplementary characters", SUPPLEMENTARY_CHARACTER.repeat(4)),
                arguments("64 supplementary characters", SUPPLEMENTARY_CHARACTER.repeat(64))
        );
    }

    @Test
    void shouldPreservePasswordExactlyWhenConstructed() {
        String password = "  Cafe\u0301#" + SUPPLEMENTARY_CHARACTER + "  ";

        ResponsavelCadastroRequest request = responsiblePerson(password);

        assertThat(password.equals(request.senha())).as("password is preserved exactly").isTrue();
    }

    @Test
    void shouldReturnProtectedRepresentationForResponsiblePerson() {
        ResponsavelCadastroRequest request = responsiblePerson("FiCtitious#42");

        String representation = request.toString();

        assertThat(PROTECTED_REPRESENTATION.equals(representation))
                .as("representation matches the protected text")
                .isTrue();
    }

    @Test
    void shouldHideResponsiblePersonDataInRegistrationRepresentation() {
        ResponsavelCadastroRequest responsiblePerson = responsiblePerson("FiCtitious#42");
        CadastroRequest request = new CadastroRequest(
                new OngCadastroRequest("Abrigo Ficticio", "ABCDEF12345678", "11900000000"),
                new EnderecoCadastroRequest("01234567", "Rua Exemplo", "12", null, null, "Sao Paulo", "SP"),
                responsiblePerson,
                List.of(new AceiteCadastroRequest(TipoDocumento.TERMOS_USO, "1.0"))
        );

        String representation = request.toString();

        assertThat(representation.contains(responsiblePerson.nome())).as("name is hidden").isFalse();
        assertThat(representation.contains(responsiblePerson.cpf())).as("CPF is hidden").isFalse();
        assertThat(representation.contains(responsiblePerson.email())).as("email is hidden").isFalse();
        assertThat(representation.contains(responsiblePerson.senha())).as("password is hidden").isFalse();
    }

    private ResponsavelCadastroRequest responsiblePerson(String password) {
        return new ResponsavelCadastroRequest("Iara Exemplo", "98765432100", "iara@example.com", password);
    }
}
