package com.adote_me.api.cadastro.service;

import com.adote_me.api.cadastro.dto.AceiteCadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroRequest;
import com.adote_me.api.cadastro.dto.CadastroResponse;
import com.adote_me.api.cadastro.dto.EnderecoCadastroRequest;
import com.adote_me.api.cadastro.dto.OngCadastroRequest;
import com.adote_me.api.cadastro.dto.ResponsavelCadastroRequest;
import com.adote_me.api.cadastro.exception.AceiteInvalidoException;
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
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Set;

import static com.adote_me.api.usuario.enums.CargoUsuario.RESPONSAVEL;
import static com.adote_me.api.usuario.enums.StatusUsuario.PENDENTE;
import static com.adote_me.api.usuario.enums.TipoDocumento.POLITICA_PRIVACIDADE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.same;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.spy;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CadastroServiceTest {

    private static final String CNPJ = "11222333000181";
    private static final String CPF = "52998224725";
    private static final String TELEFONE = "11912345678";
    private static final String EMAIL = "responsavel@example.org";
    private static final String SENHA = "senha-ficticia";
    private static final String SENHA_HASH = "hash-ficticio";

    @Mock
    private CadastroNormalizer cadastroNormalizer;

    @Mock
    private Validator validator;

    @Mock
    private AceiteValidator aceiteValidator;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private OngRepository ongRepository;

    @Mock
    private EnderecoOngRepository enderecoOngRepository;

    @Mock
    private UsuarioRepository usuarioRepository;

    @Mock
    private AceiteUsuarioRepository aceiteUsuarioRepository;

    @Mock
    private TokenUsuarioService tokenUsuarioService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private CadastroService cadastroService;

    private final List<AceiteCadastroRequest> aceites =
            List.of(new AceiteCadastroRequest(POLITICA_PRIVACIDADE, "2.1"));

    private final CadastroRequest original = new CadastroRequest(
            new OngCadastroRequest("  Adote Animais  ", CNPJ, TELEFONE),
            new EnderecoCadastroRequest("01001000", "  Rua das Flores  ", "  120  ",
                    "   ", "  Centro  ", "  Sao Paulo  ", "SP"),
            new ResponsavelCadastroRequest("  Maria Silva  ", CPF, "RESPONSAVEL@EXAMPLE.ORG", SENHA),
            aceites
    );

    private final CadastroRequest normalizado = new CadastroRequest(
            new OngCadastroRequest("Adote Animais", CNPJ, TELEFONE),
            new EnderecoCadastroRequest("01001000", "Rua das Flores", "120", null, "Centro", "Sao Paulo", "SP"),
            new ResponsavelCadastroRequest("Maria Silva", CPF, EMAIL, SENHA),
            aceites
    );

    @Test
    void shouldRegisterUsingNormalizedDataAndPersistEntitiesInOrder() {
        stubValidNormalizedRequest();
        stubAvailableIdentifiers();
        when(passwordEncoder.encode(SENHA)).thenReturn(SENHA_HASH);

        // A persistência gera os IDs. Apenas os getters de ID dos retornos são simulados.
        Ong ongSalva = spy(new Ong(normalizado.ong().nome(), CNPJ, TELEFONE, EMAIL));
        Usuario usuarioSalvo = spy(new Usuario(ongSalva, normalizado.responsavel().nome(), CPF, EMAIL, SENHA_HASH));
        when(ongSalva.getId()).thenReturn(101L);
        when(usuarioSalvo.getId()).thenReturn(202L);
        when(ongRepository.save(any(Ong.class))).thenReturn(ongSalva);
        when(enderecoOngRepository.save(any(EnderecoOng.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(usuarioRepository.save(any(Usuario.class))).thenReturn(usuarioSalvo);
        when(aceiteUsuarioRepository.save(any(AceiteUsuario.class))).thenAnswer(invocation -> invocation.getArgument(0));

        when(tokenUsuarioService.emitirTokenAtivacao(same(usuarioSalvo))).thenReturn("original");

        CadastroResponse response = cadastroService.cadastrar(original);

        ArgumentCaptor<Ong> ongCaptor = ArgumentCaptor.forClass(Ong.class);
        ArgumentCaptor<EnderecoOng> enderecoCaptor = ArgumentCaptor.forClass(EnderecoOng.class);
        ArgumentCaptor<Usuario> usuarioCaptor = ArgumentCaptor.forClass(Usuario.class);
        ArgumentCaptor<AceiteUsuario> aceiteCaptor = ArgumentCaptor.forClass(AceiteUsuario.class);
        InOrder ordem = inOrder(cadastroNormalizer, validator, aceiteValidator, ongRepository, usuarioRepository,
                passwordEncoder, enderecoOngRepository, aceiteUsuarioRepository,
                tokenUsuarioService, eventPublisher);
        ordem.verify(cadastroNormalizer).normalize(same(original));
        ordem.verify(validator).validate(same(normalizado));
        ordem.verify(aceiteValidator).validate(same(normalizado.aceites()));
        ordem.verify(ongRepository).existsByCnpj(normalizado.ong().cnpj());
        ordem.verify(usuarioRepository).existsByEmail(normalizado.responsavel().email());
        ordem.verify(passwordEncoder).encode(SENHA);
        ordem.verify(ongRepository).save(ongCaptor.capture());
        ordem.verify(enderecoOngRepository).save(enderecoCaptor.capture());
        ordem.verify(usuarioRepository).save(usuarioCaptor.capture());
        ordem.verify(aceiteUsuarioRepository).save(aceiteCaptor.capture());
        ordem.verify(tokenUsuarioService).emitirTokenAtivacao(same(usuarioSalvo));
        ordem.verify(eventPublisher).publishEvent(new TokenAtivacaoEmitidoEvent(
                EMAIL, normalizado.responsavel().nome(), "original"));
        verifyNoMoreInteractions(cadastroNormalizer, validator, aceiteValidator, ongRepository, usuarioRepository,
                passwordEncoder, enderecoOngRepository, aceiteUsuarioRepository,
                tokenUsuarioService, eventPublisher);

        Ong ong = ongCaptor.getValue();
        assertThat(ong.getNome()).isEqualTo(normalizado.ong().nome());
        assertThat(ong.getCnpj()).isEqualTo(normalizado.ong().cnpj());
        assertThat(ong.getTelefone()).isEqualTo(normalizado.ong().telefone());
        assertThat(ong.getEmailContato()).isEqualTo(normalizado.responsavel().email());

        EnderecoOng endereco = enderecoCaptor.getValue();
        EnderecoCadastroRequest dadosEndereco = normalizado.endereco();
        assertThat(endereco.getOng()).isSameAs(ongSalva);
        assertThat(endereco.getCep()).isEqualTo(dadosEndereco.cep());
        assertThat(endereco.getLogradouro()).isEqualTo(dadosEndereco.logradouro());
        assertThat(endereco.getNumero()).isEqualTo(dadosEndereco.numero());
        assertThat(endereco.getComplemento()).isEqualTo(dadosEndereco.complemento());
        assertThat(endereco.getBairro()).isEqualTo(dadosEndereco.bairro());
        assertThat(endereco.getCidade()).isEqualTo(dadosEndereco.cidade());
        assertThat(endereco.getUf()).isEqualTo(dadosEndereco.uf());

        Usuario usuario = usuarioCaptor.getValue();
        assertThat(usuario.getOng()).isSameAs(ongSalva);
        assertThat(usuario.getNome()).isEqualTo(normalizado.responsavel().nome());
        assertThat(usuario.getCpf()).isEqualTo(normalizado.responsavel().cpf());
        assertThat(usuario.getEmail()).isEqualTo(normalizado.responsavel().email());
        assertThat(usuario.getSenhaHash()).isEqualTo(SENHA_HASH).isNotEqualTo(SENHA);
        assertThat(usuario.getCargo()).isEqualTo(RESPONSAVEL);
        assertThat(usuario.getStatus()).isEqualTo(PENDENTE);

        AceiteUsuario aceite = aceiteCaptor.getValue();
        assertThat(aceite.getUsuario()).isSameAs(usuarioSalvo);
        assertThat(aceite.getTipoDocumento()).isEqualTo(POLITICA_PRIVACIDADE);
        assertThat(aceite.getVersaoDocumento()).isEqualTo(normalizado.aceites().getFirst().versaoDocumento());

        assertThat(response).isEqualTo(new CadastroResponse(101L, 202L, PENDENTE));
    }

    @Test
    void shouldPreserveViolationsAndStopWhenNormalizedDataIsInvalid() {
        @SuppressWarnings("unchecked")
        ConstraintViolation<CadastroRequest> violation = mock(ConstraintViolation.class);
        when(cadastroNormalizer.normalize(same(original))).thenReturn(normalizado);
        when(validator.validate(same(normalizado))).thenReturn(Set.of(violation));

        assertThatThrownBy(() -> cadastroService.cadastrar(original))
                .isInstanceOfSatisfying(
                        DadosInvalidosException.class,
                        exception -> assertThat(exception.getConstraintViolations())
                                .containsExactly(violation)
                );

        verifyNoInteractions(aceiteValidator, ongRepository, usuarioRepository, passwordEncoder,
                enderecoOngRepository, aceiteUsuarioRepository);
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldPropagateInvalidAcceptanceAndStopBeforeCheckingUniqueness() {
        stubValidNormalizedRequest();
        AceiteInvalidoException failure = new AceiteInvalidoException("Aceite invalido");
        doThrow(failure).when(aceiteValidator).validate(same(normalizado.aceites()));

        assertThatThrownBy(() -> cadastroService.cadastrar(original)).isSameAs(failure);

        verifyNoInteractions(ongRepository, usuarioRepository, passwordEncoder,
                enderecoOngRepository, aceiteUsuarioRepository);
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldRejectDuplicateCnpjBeforeCheckingEmail() {
        stubValidNormalizedRequest();
        when(ongRepository.existsByCnpj(normalizado.ong().cnpj())).thenReturn(true);

        assertThatThrownBy(() -> cadastroService.cadastrar(original))
                .isInstanceOf(CnpjJaCadastradoException.class);

        verify(ongRepository).existsByCnpj(normalizado.ong().cnpj());
        verifyNoMoreInteractions(ongRepository);
        verifyNoInteractions(usuarioRepository, passwordEncoder, enderecoOngRepository, aceiteUsuarioRepository);
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldRejectDuplicateNormalizedEmailBeforeHashingPassword() {
        stubValidNormalizedRequest();
        when(ongRepository.existsByCnpj(normalizado.ong().cnpj())).thenReturn(false);
        when(usuarioRepository.existsByEmail(normalizado.responsavel().email())).thenReturn(true);

        assertThatThrownBy(() -> cadastroService.cadastrar(original))
                .isInstanceOf(EmailJaCadastradoException.class);

        verify(ongRepository).existsByCnpj(normalizado.ong().cnpj());
        verify(usuarioRepository).existsByEmail(normalizado.responsavel().email());
        verifyNoMoreInteractions(ongRepository, usuarioRepository);
        verifyNoInteractions(passwordEncoder, enderecoOngRepository, aceiteUsuarioRepository);
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldPropagateHashingFailureBeforePersistingAnyEntity() {
        stubValidNormalizedRequest();
        stubAvailableIdentifiers();
        RuntimeException failure = new RuntimeException("Falha ao gerar hash");
        when(passwordEncoder.encode(SENHA)).thenThrow(failure);

        assertThatThrownBy(() -> cadastroService.cadastrar(original)).isSameAs(failure);

        verify(ongRepository).existsByCnpj(normalizado.ong().cnpj());
        verify(usuarioRepository).existsByEmail(normalizado.responsavel().email());
        verifyNoMoreInteractions(ongRepository, usuarioRepository);
        verifyNoInteractions(enderecoOngRepository, aceiteUsuarioRepository);
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldPropagateFailureWhenPersistingOng() {
        stubReadyForPersistence();
        var failure = new DataIntegrityViolationException("Falha ao persistir ONG");
        when(ongRepository.save(any(Ong.class))).thenThrow(failure);

        assertThatThrownBy(() -> cadastroService.cadastrar(original)).isSameAs(failure);

        verify(usuarioRepository, never()).save(any());
        verifyNoInteractions(enderecoOngRepository, aceiteUsuarioRepository);
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldPropagateFailureWhenPersistingAddress() {
        stubReadyForPersistence();
        stubSuccessfulOngSave();
        var failure = new DataIntegrityViolationException("Falha ao persistir endereco");
        when(enderecoOngRepository.save(any(EnderecoOng.class))).thenThrow(failure);

        assertThatThrownBy(() -> cadastroService.cadastrar(original)).isSameAs(failure);

        InOrder ordem = inOrder(ongRepository, enderecoOngRepository);
        ordem.verify(ongRepository).save(any(Ong.class));
        ordem.verify(enderecoOngRepository).save(any(EnderecoOng.class));
        verify(usuarioRepository, never()).save(any());
        verifyNoInteractions(aceiteUsuarioRepository);
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldPropagateFailureWhenPersistingUser() {
        stubReadyForPersistence();
        stubSuccessfulOngSave();
        var failure = new DataIntegrityViolationException("Falha ao persistir usuario");
        when(usuarioRepository.save(any(Usuario.class))).thenThrow(failure);

        assertThatThrownBy(() -> cadastroService.cadastrar(original)).isSameAs(failure);

        InOrder ordem = inOrder(ongRepository, enderecoOngRepository, usuarioRepository);
        ordem.verify(ongRepository).save(any(Ong.class));
        ordem.verify(enderecoOngRepository).save(any(EnderecoOng.class));
        ordem.verify(usuarioRepository).save(any(Usuario.class));
        verifyNoInteractions(aceiteUsuarioRepository);
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldPropagateFailureWhenPersistingAcceptance() {
        stubReadyForPersistence();
        stubSuccessfulOngSave();
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var failure = new DataIntegrityViolationException("Falha ao persistir aceite");
        when(aceiteUsuarioRepository.save(any(AceiteUsuario.class))).thenThrow(failure);

        assertThatThrownBy(() -> cadastroService.cadastrar(original)).isSameAs(failure);

        InOrder ordem = inOrder(ongRepository, enderecoOngRepository, usuarioRepository, aceiteUsuarioRepository);
        ordem.verify(ongRepository).save(any(Ong.class));
        ordem.verify(enderecoOngRepository).save(any(EnderecoOng.class));
        ordem.verify(usuarioRepository).save(any(Usuario.class));
        ordem.verify(aceiteUsuarioRepository).save(any(AceiteUsuario.class));
        verifyNoInteractions(tokenUsuarioService, eventPublisher);
    }

    @Test
    void shouldPropagateTokenPersistenceFailureWithoutPublishing() {
        stubReadyForPersistence();
        stubSuccessfulOngSave();
        when(usuarioRepository.save(any(Usuario.class))).thenAnswer(invocation -> invocation.getArgument(0));
        var failure = new DataIntegrityViolationException("Falha ao persistir token");
        when(tokenUsuarioService.emitirTokenAtivacao(any(Usuario.class))).thenThrow(failure);

        assertThatThrownBy(() -> cadastroService.cadastrar(original)).isSameAs(failure);

        verify(tokenUsuarioService).emitirTokenAtivacao(any(Usuario.class));
        verifyNoInteractions(eventPublisher);
    }

    private void stubReadyForPersistence() {
        stubValidNormalizedRequest();
        stubAvailableIdentifiers();
        when(passwordEncoder.encode(SENHA)).thenReturn(SENHA_HASH);
    }

    private void stubSuccessfulOngSave() {
        when(ongRepository.save(any(Ong.class))).thenAnswer(invocation -> invocation.getArgument(0));
    }

    private void stubValidNormalizedRequest() {
        when(cadastroNormalizer.normalize(same(original))).thenReturn(normalizado);
        when(validator.validate(same(normalizado))).thenReturn(Set.of());
    }

    private void stubAvailableIdentifiers() {
        when(ongRepository.existsByCnpj(normalizado.ong().cnpj())).thenReturn(false);
        when(usuarioRepository.existsByEmail(normalizado.responsavel().email())).thenReturn(false);
    }
}
