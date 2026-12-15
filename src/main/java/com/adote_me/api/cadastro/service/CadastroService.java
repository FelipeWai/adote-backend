package com.adote_me.api.cadastro.service;

import com.adote_me.api.cadastro.dto.*;
import com.adote_me.api.cadastro.exception.CnpjJaCadastradoException;
import com.adote_me.api.cadastro.exception.EmailJaCadastradoException;
import com.adote_me.api.cadastro.normalization.CadastroNormalizer;
import com.adote_me.api.cadastro.validation.AceiteValidator;
import com.adote_me.api.ong.entity.EnderecoOng;
import com.adote_me.api.ong.entity.Ong;
import com.adote_me.api.ong.repository.EnderecoOngRepository;
import com.adote_me.api.ong.repository.OngRepository;
import com.adote_me.api.shared.exception.DadosInvalidosException;
import com.adote_me.api.usuario.ativacao.event.TokenAtivacaoEmitidoEvent;
import com.adote_me.api.usuario.entity.AceiteUsuario;
import com.adote_me.api.usuario.entity.Usuario;
import com.adote_me.api.usuario.repository.AceiteUsuarioRepository;
import com.adote_me.api.usuario.repository.UsuarioRepository;
import com.adote_me.api.usuario.token.TokenUsuarioService;
import jakarta.validation.ConstraintViolation;
import jakarta.validation.Validator;
import org.springframework.context.ApplicationEventPublisher;
import lombok.RequiredArgsConstructor;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Set;

@Service
@RequiredArgsConstructor
public class CadastroService {

    private final CadastroNormalizer cadastroNormalizer;
    private final Validator validator;
    private final AceiteValidator aceiteValidator;
    private final PasswordEncoder passwordEncoder;

    private final OngRepository ongRepository;
    private final EnderecoOngRepository enderecoOngRepository;
    private final UsuarioRepository usuarioRepository;
    private final AceiteUsuarioRepository aceiteUsuarioRepository;

    private final TokenUsuarioService tokenUsuarioService;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public CadastroResponse cadastrar(CadastroRequest request) {

        CadastroRequest normalizado =
                cadastroNormalizer.normalize(request);

        validarDadosNormalizados(normalizado);

        aceiteValidator.validate(normalizado.aceites());

        validarUnicidade(normalizado);

        OngCadastroRequest dadosOng = normalizado.ong();
        EnderecoCadastroRequest dadosEndereco = normalizado.endereco();
        ResponsavelCadastroRequest dadosResponsavel = normalizado.responsavel();

        String senhaHash = passwordEncoder.encode(normalizado.responsavel().senha());

        Ong ong = ongRepository.save(
                new Ong(
                        dadosOng.nome(),
                        dadosOng.cnpj(),
                        dadosOng.telefone(),
                        dadosResponsavel.email()
                )
        );

        enderecoOngRepository.save(
                new EnderecoOng(
                        ong,
                        dadosEndereco.cep(),
                        dadosEndereco.logradouro(),
                        dadosEndereco.numero(),
                        dadosEndereco.complemento(),
                        dadosEndereco.bairro(),
                        dadosEndereco.cidade(),
                        dadosEndereco.uf()
                )
        );

        Usuario usuario = usuarioRepository.save(
                new Usuario(
                        ong,
                        dadosResponsavel.nome(),
                        dadosResponsavel.cpf(),
                        dadosResponsavel.email(),
                        senhaHash
                )
        );

        for (AceiteCadastroRequest aceite : normalizado.aceites()) {
            aceiteUsuarioRepository.save(
                    new AceiteUsuario(
                            usuario,
                            aceite.tipoDocumento(),
                            aceite.versaoDocumento()
                    )
            );
        }

        String tokenOriginal = tokenUsuarioService.emitirTokenAtivacao(usuario);
        eventPublisher.publishEvent(new TokenAtivacaoEmitidoEvent(
                usuario.getEmail(), usuario.getNome(), tokenOriginal
        ));

        return new CadastroResponse(
                ong.getId(),
                usuario.getId(),
                usuario.getStatus()
        );
    }

    private void validarDadosNormalizados(CadastroRequest request) {

        Set<ConstraintViolation<CadastroRequest>> violations =
                validator.validate(request);

        if (!violations.isEmpty()) {
            throw new DadosInvalidosException(violations);
        }
    }

    private void validarUnicidade(CadastroRequest request) {
        if (ongRepository.existsByCnpj(request.ong().cnpj())){
            throw new CnpjJaCadastradoException("Cnpj já cadastrado no sistema.");
        }

        if (usuarioRepository.existsByEmail(request.responsavel().email())){
            throw new EmailJaCadastradoException("Email já cadastrado no sistema.");
        }
    }
}
