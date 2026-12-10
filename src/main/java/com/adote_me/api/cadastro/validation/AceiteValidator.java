package com.adote_me.api.cadastro.validation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import com.adote_me.api.cadastro.dto.AceiteCadastroRequest;
import com.adote_me.api.cadastro.exception.AceiteInvalidoException;
import com.adote_me.api.usuario.enums.TipoDocumento;

import java.util.EnumSet;
import java.util.List;
import java.util.Set;

@Component
public class AceiteValidator {

    private final String versaoPoliticaPrivacidade;

    public AceiteValidator(
            @Value("${adote.documentos.politica-privacidade.versao-vigente}")
            String versaoPoliticaPrivacidade
    ) {
        if (versaoPoliticaPrivacidade == null
                || versaoPoliticaPrivacidade.isBlank()
                || versaoPoliticaPrivacidade.length() > 30) {
            throw new IllegalArgumentException(
                    "A versão vigente da política de privacidade é inválida."
            );
        }

        this.versaoPoliticaPrivacidade = versaoPoliticaPrivacidade;
    }


    public void validate(List<AceiteCadastroRequest> aceites) {

        Set<TipoDocumento> documentosAceitos =
                EnumSet.noneOf(TipoDocumento.class);

        for (AceiteCadastroRequest aceite : aceites) {

            TipoDocumento tipo = aceite.tipoDocumento();

            if (tipo != TipoDocumento.POLITICA_PRIVACIDADE) {
                throw new AceiteInvalidoException(
                        "O tipo de documento informado não está disponível para aceite."
                );
            }

            if (!documentosAceitos.add(tipo)) {
                throw new AceiteInvalidoException(
                        "Não é permitido aceitar o mesmo tipo de documento mais de uma vez."
                );
            }

            if (!versaoPoliticaPrivacidade.equals(aceite.versaoDocumento())) {
                throw new AceiteInvalidoException(
                        "A versão informada da política de privacidade não corresponde à versão vigente."
                );
            }
        }

        if (!documentosAceitos.contains(TipoDocumento.POLITICA_PRIVACIDADE)) {
            throw new AceiteInvalidoException(
                    "O aceite da política de privacidade é obrigatório."
            );
        }
    }
}