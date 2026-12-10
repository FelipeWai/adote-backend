package com.adote_me.api.cadastro.normalization;

import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.dto.EnderecoCadastroRequest;
import com.adote_me.api.cadastro.dto.OngCadastroRequest;
import com.adote_me.api.cadastro.dto.ResponsavelCadastroRequest;
import org.springframework.stereotype.Component;

import java.util.Locale;

@Component
public class CadastroNormalizer {

    public CadastroRequest normalize(CadastroRequest request) {
        return new CadastroRequest(
                normalizeOng(request.ong()),
                normalizeEndereco(request.endereco()),
                normalizeResponsavel(request.responsavel()),
                request.aceites()
        );
    }

    private OngCadastroRequest normalizeOng(OngCadastroRequest ong) {
        return new OngCadastroRequest(ong.nome().strip(), ong.cnpj(), ong.telefone());
    }

    private EnderecoCadastroRequest normalizeEndereco(EnderecoCadastroRequest endereco) {
        return new EnderecoCadastroRequest(
                endereco.cep(),
                endereco.logradouro().strip(),
                endereco.numero().strip(),
                normalizeOptionalText(endereco.complemento()),
                normalizeOptionalText(endereco.bairro()),
                endereco.cidade().strip(),
                endereco.uf()
        );
    }

    private ResponsavelCadastroRequest normalizeResponsavel(ResponsavelCadastroRequest responsavel) {
        return new ResponsavelCadastroRequest(
                responsavel.nome().strip(),
                responsavel.cpf(),
                responsavel.email().toLowerCase(Locale.ROOT),
                responsavel.senha()
        );
    }

    private String normalizeOptionalText(String value) {
        if (value == null) {
            return null;
        }

        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }
}
