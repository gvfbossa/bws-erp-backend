package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.EstoqueDto.Entrada;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.mapper.ClienteMapper;
import br.com.bossawebsolutions.bwserp.application.mapper.ProdutoMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Cliente;
import br.com.bossawebsolutions.bwserp.domain.entity.Produto;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoCliente;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.ClienteRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.ProdutoRepository;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.mockito.ArgumentCaptor;
import tools.jackson.databind.json.JsonMapper;

class CadastrosTest {

    Operador admin = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.ADMIN);

    Operador vendedor = new Operador(UUID.randomUUID(), ID_INICIAL, Perfil.VENDEDOR);

    @Test
    void vendedorCadastraClienteSemDocumentoEInativaSemExcluir() {
        var repo = mock(ClienteRepository.class);
        var service = new ClienteService(repo, Mappers.getMapper(ClienteMapper.class));
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var view = service.criar(vendedor, new ClienteDto.Criar("Cliente sintético", null, null, TipoCliente.OUTRO));
        var c = ArgumentCaptor.forClass(Cliente.class);
        verify(repo).saveAndFlush(c.capture());
        when(repo.findByIdAndEmpresaId(view.id(), ID_INICIAL)).thenReturn(Optional.of(c.getValue()));
        assertThat(service.editar(vendedor, view.id(), new ClienteDto.Editar(null, null, null, null, false,
                view.version())).ativo()).isFalse();
        assertThat(c.getValue().getCreatedBy()).isEqualTo(vendedor.id());
        verify(repo, never()).delete(any(Cliente.class));
    }

    @Test
    void produtoNormalizaSkuEAceitaProdutoGenerico() {
        var repo = mock(ProdutoRepository.class);
        var service = new ProdutoService(repo, Mappers.getMapper(ProdutoMapper.class),
                mock(EstoqueService.class), mock(UsuarioService.class), JsonMapper.builder().build());
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var view = service.criar(admin, new ProdutoDto.Criar(" sku-demo ", "Produto sintético", null, null,
                new BigDecimal("7.5"), false));
        assertThat(view.sku()).isEqualTo("SKU-DEMO");
        assertThat(view.precoVenda()).isEqualTo(new BigDecimal("7.50"));
        assertThat(view.perecivel()).isFalse();
    }

    @Test
    void cadastroComEstoqueExigeChaveEValidaPermissaoAntesDeEscrever() {
        var repo = mock(ProdutoRepository.class);
        var estoque = mock(EstoqueService.class);
        var usuarios = mock(UsuarioService.class);
        var service = new ProdutoService(repo, Mappers.getMapper(ProdutoMapper.class), estoque, usuarios,
                JsonMapper.builder().build());
        var inicial = new ProdutoDto.EstoqueInicial(3, BigDecimal.ZERO, null, null, null);
        var dados = new ProdutoDto.Criar("INICIAL", "Produto sintético", null, null, BigDecimal.TEN, false, inicial);

        assertThatThrownBy(() -> service.criar(admin, null, dados)).isInstanceOf(RegraException.class)
                .hasMessageContaining("Idempotency-Key");
        assertThatThrownBy(() -> service.criar(vendedor, "chave", dados)).isInstanceOf(RegraException.class);
        verifyNoInteractions(repo, estoque, usuarios);
    }

    @Test
    void cadastroComEstoqueReutilizaChaveNormalizadaSemEscreverNovamente() {
        var repo = mock(ProdutoRepository.class);
        var estoque = mock(EstoqueService.class);
        var usuarios = mock(UsuarioService.class);
        var service = new ProdutoService(repo, Mappers.getMapper(ProdutoMapper.class), estoque, usuarios,
                JsonMapper.builder().build());
        when(repo.saveAndFlush(any(Produto.class))).thenAnswer(i -> i.getArgument(0));
        when(usuarios.bloquearOperador(admin)).thenReturn("Administrador sintético");
        var inicial = new ProdutoDto.EstoqueInicial(3, new BigDecimal("0.2"), null, null, null);
        var dados = new ProdutoDto.Criar(" inicial ", " Produto sintético ", null, null, BigDecimal.TEN, false, inicial);

        var criado = service.criar(admin, "chave", dados);
        var captor = ArgumentCaptor.forClass(Produto.class);
        var ordem = inOrder(usuarios, repo, estoque);
        ordem.verify(usuarios).bloquearOperador(admin);
        ordem.verify(repo).findByEmpresaIdAndCreatedByAndChaveCadastro(admin.empresaId(), admin.id(), "chave");
        ordem.verify(repo).saveAndFlush(captor.capture());
        var original = captor.getValue();
        ordem.verify(estoque).entradaManual(admin, new Entrada(original.getId(), "INICIAL-" + original.getId(),
                null, null, new BigDecimal("0.20"), 3), "Administrador sintético");
        assertThat(criado.repetido()).isFalse();
        when(repo.findByEmpresaIdAndCreatedByAndChaveCadastro(admin.empresaId(), admin.id(), "chave"))
                .thenReturn(Optional.of(original));

        var mesmoEstoque = new ProdutoDto.EstoqueInicial(3, new BigDecimal("0.20"), null, null, null);
        var mesmoCadastro = new ProdutoDto.Criar("INICIAL", "Produto sintético", null, null,
                new BigDecimal("10.00"), false, mesmoEstoque);
        var repetido = service.criar(admin, "chave", mesmoCadastro);
        assertThat(repetido.repetido()).isTrue();
        assertThat(repetido.valor().id()).isEqualTo(criado.valor().id());
        var divergente = new ProdutoDto.Criar("OUTRO", dados.nome(), null, null, dados.precoVenda(), false, inicial);
        assertThatThrownBy(() -> service.criar(admin, "chave", divergente)).isInstanceOf(RegraException.class)
                .hasMessageContaining("conteúdo diferente");
        verify(repo, times(1)).saveAndFlush(any(Produto.class));
        verifyNoMoreInteractions(estoque);
    }

    @Test
    void naoTornaLotesExistentesPereciveisSemValidade() {
        var repo = mock(ProdutoRepository.class);
        var p = EntidadesFixture.produto(false);
        when(repo.bloquear(p.getId(), ID_INICIAL)).thenReturn(Optional.of(p));
        var service = new ProdutoService(repo, Mappers.getMapper(ProdutoMapper.class),
                mock(EstoqueService.class), mock(UsuarioService.class), JsonMapper.builder().build());
        assertThatThrownBy(() -> service.editar(admin, p.getId(), new ProdutoDto.Editar(null, null, null, null, null,
                true, null))).isInstanceOf(RegraException.class);
        assertThat(p.isPerecivel()).isFalse();
    }
}
