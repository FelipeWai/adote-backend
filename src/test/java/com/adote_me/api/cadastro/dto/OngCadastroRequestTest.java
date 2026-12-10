package com.adote_me.api.cadastro.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.hibernate.validator.constraints.br.CNPJ;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;

import java.lang.annotation.Annotation;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.params.provider.Arguments.arguments;

class OngCadastroRequestTest {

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
    @MethodSource("validCnpjs")
    void shouldAcceptCanonicalCnpj(String scenario, String cnpj) {
        OngCadastroRequest request = new OngCadastroRequest("Abrigo Ficticio", cnpj, "11900000000");

        int violationCount = validator.validateProperty(request, "cnpj").size();

        assertThat(violationCount).isZero();
    }

    private static Stream<Arguments> validCnpjs() {
        return Stream.of(
                arguments("numeric CNPJ without separators", "91509901000169"),
                arguments("numeric CNPJ with a leading zero", "00000000000191"),
                arguments("alphanumeric CNPJ without separators", "70B0XZ010UTA84"),
                arguments("alphanumeric CNPJ with letters in the root", "12ABC34501DE35"),
                arguments("alphanumeric CNPJ with letters only in the establishment order", "12345678000A08")
        );
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("invalidCnpjs")
    void shouldRejectInvalidCnpj(String scenario, String cnpj, Class<? extends Annotation> expectedConstraint) {
        OngCadastroRequest request = new OngCadastroRequest("Abrigo Ficticio", cnpj, "11900000000");

        var constraints = validator.validateProperty(request, "cnpj").stream()
                .<Class<? extends Annotation>>map(violation -> violation.getConstraintDescriptor()
                        .getAnnotation().annotationType())
                .toList();

        assertThat(constraints).contains(expectedConstraint);
    }

    private static Stream<Arguments> invalidCnpjs() {
        return Stream.of(
                arguments("numeric CNPJ with a wrong check digit", "91509901000160", CNPJ.class),
                arguments("alphanumeric CNPJ with a wrong check digit", "70B0XZ010UTA83", CNPJ.class),
                arguments("repeated digits", "00000000000000", CNPJ.class),
                arguments("valid numeric CNPJ with separators", "91.509.901/0001-69", Pattern.class),
                arguments("valid alphanumeric CNPJ with separators", "12.ABC.345/01DE-35", Pattern.class),
                arguments("alphanumeric CNPJ in lowercase", "12abc34501de35", Pattern.class),
                arguments("letters in check digits", "12ABC34501DEAB", Pattern.class),
                arguments("thirteen characters", "12ABC34501DE3", Pattern.class),
                arguments("fifteen characters", "12ABC34501DE350", Pattern.class),
                arguments("special character in the root", "12@BC34501DE35", Pattern.class),
                arguments("space in the root", "12 BC34501DE35", Pattern.class),
                arguments("non-ASCII character in the root", "12\u00c1BC34501DE35", Pattern.class),
                arguments("null CNPJ", null, NotBlank.class),
                arguments("empty CNPJ", "", NotBlank.class),
                arguments("whitespace-only CNPJ", "   ", NotBlank.class)
        );
    }
}
