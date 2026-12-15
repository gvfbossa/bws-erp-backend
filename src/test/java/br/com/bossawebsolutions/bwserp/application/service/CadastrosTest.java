package br.com.bossawebsolutions.bwserp.application.service;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;
import static org.mockito.Mockito.*;
import br.com.bossawebsolutions.bwserp.application.dto.ClienteDto;
import br.com.bossawebsolutions.bwserp.application.dto.ProdutoDto;
import br.com.bossawebsolutions.bwserp.application.mapper.ClienteMapper;
import br.com.bossawebsolutions.bwserp.application.mapper.ProdutoMapper;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.domain.entity.Cliente;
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
        var service = new ProdutoService(repo, Mappers.getMapper(ProdutoMapper.class));
        when(repo.saveAndFlush(any())).thenAnswer(i -> i.getArgument(0));
        var view = service.criar(admin, new ProdutoDto.Criar(" sku-demo ", "Produto sintético", null, null,
                new BigDecimal("7.5"), false));
        assertThat(view.sku()).isEqualTo("SKU-DEMO");
        assertThat(view.precoVenda()).isEqualTo(new BigDecimal("7.50"));
        assertThat(view.perecivel()).isFalse();
    }

    @Test
    void naoTornaLotesExistentesPereciveisSemValidade() {
        var repo = mock(ProdutoRepository.class);
        var p = EntidadesFixture.produto(false);
        when(repo.bloquear(p.getId(), ID_INICIAL)).thenReturn(Optional.of(p));
        var service = new ProdutoService(repo, Mappers.getMapper(ProdutoMapper.class));
        assertThatThrownBy(() -> service.editar(admin, p.getId(), new ProdutoDto.Editar(null, null, null, null, null,
                true, null))).isInstanceOf(RegraException.class);
        assertThat(p.isPerecivel()).isFalse();
    }
}
