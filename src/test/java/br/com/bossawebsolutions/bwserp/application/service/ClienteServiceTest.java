package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.mapper.ClienteMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Cliente;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.ClienteRepository;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.orm.ObjectOptimisticLockingFailureException;

class ClienteServiceTest {

    private final ClienteRepository repo = mock(ClienteRepository.class);

    private final ClienteService service = new ClienteService(repo, Mappers.getMapper(ClienteMapper.class));

    private final Operador vendedor = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR);

    private final Cliente cliente = EntidadesFixture.cliente();

    @BeforeEach
    void configurarCliente() {
        EntidadesFixture.versaoPersistida(cliente, 7);
        when(repo.findByIdAndEmpresaId(cliente.getId(), ID_INICIAL)).thenReturn(Optional.of(cliente));
    }

    @Test
    void criarRetornaVersaoInicialGerenciadaPeloJpa() {
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var criado = service.criar(vendedor, new ClienteDto.Criar(" Sintético ", null, null, TipoCliente.PF));
        assertThat(criado.version()).isZero();
        assertThat(criado.nome()).isEqualTo("Sintético");
        verify(repo).saveAndFlush(argThat(c -> c.getVersion() == 0 && c.getCreatedBy().equals(vendedor.id())));
    }

    @Test
    void consultaEListaExpoemMesmaVersao() {
        when(repo.findAll(any(Specification.class), any(Pageable.class))).thenReturn(new PageImpl<>(List.of(cliente)));
        assertThat(service.consultar(vendedor, cliente.getId()).version()).isEqualTo(7);
        assertThat(service.listar(vendedor, null, null, 0, 20).content().getFirst().version()).isEqualTo(7);
    }

    @Test
    void edicaoValidaMapeiaVersaoSomenteDepoisDoFlush() {
        // O efeito abaixo representa o contrato do flush; não simula concorrência em banco.
        doAnswer(i -> {
            assertThat(cliente.getVersion()).isEqualTo(7);
            assertThat(cliente.getNome()).isEqualTo("Atualizado sintético");
            EntidadesFixture.versaoPersistida(cliente, 8);
            return null;
        }).when(repo).flush();
        var editado = service.editar(vendedor, cliente.getId(), new ClienteDto.Editar(" Atualizado sintético ",
                "DOC-SINTETICO", "TEL-SINTETICO", TipoCliente.MERCADO, null, 7L));
        assertThat(editado.version()).isEqualTo(8);
        assertThat(editado.nome()).isEqualTo("Atualizado sintético");
        assertThat(editado.tipo()).isEqualTo(TipoCliente.MERCADO);
        assertThat(cliente.getUpdatedBy()).isEqualTo(vendedor.id());
        // Um consumidor que ainda tenha a versão anterior não pode sobrescrever o resultado.
        assertThatThrownBy(() -> service.editar(vendedor, cliente.getId(), new ClienteDto.Editar("Versão antiga", null,
                null, null, false, 7L))).isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code)
                .isEqualTo("VERSAO_DESATUALIZADA"));
        assertThat(cliente.getNome()).isEqualTo("Atualizado sintético");
        assertThat(cliente.getVersion()).isEqualTo(8);
        verify(repo).flush();
    }

    @ParameterizedTest
    @ValueSource(booleans = { false, true })
    void desativacaoEReativacaoTambemExigemVersaoAtual(boolean ativo) {
        cliente.atualizar(cliente.getVersion(), null, null, null, null, !ativo, vendedor.id());
        var editado = service.editar(vendedor, cliente.getId(), new ClienteDto.Editar(null, null, null, null, ativo,
                7L));
        assertThat(editado.ativo()).isEqualTo(ativo);
        verify(repo).flush();
    }

    @ParameterizedTest
    @ValueSource(longs = { 0, 6, 8, Long.MAX_VALUE })
    void versaoDivergenteNaoAlteraCadastroNemAuditoria(long version) {
        UUID autorAnterior = UUID.randomUUID();
        cliente.atualizar(cliente.getVersion(), null, null, null, null, null, autorAnterior);
        assertThatThrownBy(() -> service.editar(vendedor, cliente.getId(), new ClienteDto.Editar("Outro nome",
                "Outro documento", "Outro telefone", TipoCliente.PF, false, version)))
                .isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code)
                .isEqualTo("VERSAO_DESATUALIZADA"));
        assertThat(cliente.getNome()).isEqualTo("Cliente sintético");
        assertThat(cliente.isAtivo()).isTrue();
        assertThat(cliente.getUpdatedBy()).isEqualTo(autorAnterior);
        assertThat(cliente.getVersion()).isEqualTo(7);
        verify(repo, never()).flush();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(longs = { -1, Long.MIN_VALUE })
    void versaoAusenteOuNegativaRejeitadaAntesDeLerRegistro(Long version) {
        clearInvocations(repo);
        assertThatThrownBy(() -> service.editar(vendedor, cliente.getId(), new ClienteDto.Editar(null, null, null, null,
                false, version))).isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code)
                .isEqualTo("VERSAO_INVALIDA"));
        verifyNoInteractions(repo);
    }

    @Test
    void falhaOtimistaNoFlushPropagaSemRepetirAtualizacao() {
        doThrow(new ObjectOptimisticLockingFailureException(Cliente.class, cliente.getId())).when(repo).flush();
        assertThatThrownBy(() -> service.editar(vendedor, cliente.getId(), new ClienteDto.Editar(null, null, null, null,
                false, 7L))).isInstanceOf(ObjectOptimisticLockingFailureException.class);
        verify(repo, times(1)).findByIdAndEmpresaId(cliente.getId(), ID_INICIAL);
        verify(repo, times(1)).flush();
    }

    @Test
    void versaoCorretaNaoRemoveValidacaoDeNome() {
        assertThatThrownBy(() -> service.editar(vendedor, cliente.getId(), new ClienteDto.Editar("  ", null, null, null,
                null, 7L))).isInstanceOfSatisfying(RegraException.class, e -> assertThat(e.code)
                .isEqualTo("NOME_INVALIDO"));
        verify(repo, never()).flush();
    }
}
