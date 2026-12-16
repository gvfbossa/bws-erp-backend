package br.com.bossawebsolutions.bwserp.domain.entity;

import static br.com.bossawebsolutions.bwserp.domain.entity.Empresa.ID_INICIAL;
import static org.assertj.core.api.Assertions.*;

import br.com.bossawebsolutions.bwserp.domain.enums.Canal;
import br.com.bossawebsolutions.bwserp.domain.enums.Forma;
import br.com.bossawebsolutions.bwserp.domain.enums.Movimento;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusPagamento;
import br.com.bossawebsolutions.bwserp.domain.enums.StatusVenda;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.support.EntidadesFixture;
import java.lang.reflect.Modifier;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.Arrays;
import java.util.UUID;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import tools.jackson.databind.json.JsonMapper;

class EncapsulamentoTest {

    private final UUID autor = UUID.randomUUID();

    private final Instant instante = Instant.parse("2026-12-07T12:00:00Z");

    static Stream<Class<?>> entidades() {
        return Stream.of(Registro.class, RegistroEmpresa.class, Empresa.class, Usuario.class, Cliente.class, Produto.class,
                Lote.class, MovEstoque.class,
                Venda.class, ItemVenda.class, Pagamento.class, Sessao.class, RefreshToken.class, RecuperacaoSenha.class, Assinatura.class,
                AuditoriaAdministrativa.class);
    }

    @ParameterizedTest
    @MethodSource("entidades")
    void camposPrivadosConstrutorJpaProtegidoESemSetters(Class<?> entidade) throws Exception {
        assertThat(Modifier.isFinal(entidade.getModifiers())).isFalse();
        assertThat(Modifier.isProtected(entidade.getDeclaredConstructor().getModifiers())).isTrue();
        assertThat(Arrays.stream(entidade.getDeclaredFields()).filter(f -> !Modifier.isStatic(f.getModifiers())))
                .allSatisfy(f -> {
            assertThat(Modifier.isPrivate(f.getModifiers())).as(f.getName()).isTrue();
            assertThat(Modifier.isFinal(f.getModifiers())).as(f.getName()).isFalse();
        });
        assertThat(Arrays.stream(entidade.getMethods()).map(m -> m.getName())).noneMatch(nome -> nome.startsWith("set")
                || nome.equals("auditar"));
    }

    private Venda venda() {
        return new Venda(ID_INICIAL, autor, UUID.randomUUID(), Canal.VENDA_DIRETA, instante, "fixture", "sintetico");
    }

    private ItemVenda item(Venda venda, Produto produto, Lote lote) {
        return new ItemVenda(UUID.randomUUID(), venda, produto.getId(), lote.getId(), 2, produto.getPrecoVenda(),
                lote.getCustoUnitario(), autor);
    }

    @Test
    void snapshotsETotalNaoMudamQuandoCadastroOuSaldoMudam() {
        var produto = EntidadesFixture.produto(false);
        var lote = new Lote(produto, "SINTETICO", null, null, new BigDecimal("2.00"), autor);
        lote.movimentar(10, autor);
        var venda = venda();
        var item = item(venda, produto, lote);
        venda.adicionarItem(item);
        produto.atualizar(null, null, new BigDecimal("9.00"), null, null, null, null, autor);
        lote.movimentar(-2, autor);
        assertThat(item.getValorUnitario()).isEqualByComparingTo("6.00");
        assertThat(item.getCustoUnitarioSnapshot()).isEqualByComparingTo("2.00");
        assertThat(venda.getValorTotal()).isEqualByComparingTo("12.00");
        assertThat(lote.getSaldoAtual()).isEqualTo(8);
        assertThat(item.getVenda()).isSameAs(venda);
    }

    @Test
    void colecaoNaoPermiteAlterarHistoricoNemAdicionarItemAlheioDuplicadoOuPersistido() {
        var produto = EntidadesFixture.produto(false);
        var lote = new Lote(produto, "SINTETICO", null, null, BigDecimal.ZERO, autor);
        var venda = venda();
        var item = item(venda, produto, lote);
        venda.adicionarItem(item);
        assertThatThrownBy(() -> venda.getItens().clear()).isInstanceOf(UnsupportedOperationException.class);
        assertThatThrownBy(() -> venda.adicionarItem(item)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> venda().adicionarItem(item)).isInstanceOf(IllegalStateException.class);
        venda.persistido();
        assertThatThrownBy(() -> venda.adicionarItem(item(venda, produto, lote)))
                .isInstanceOf(IllegalStateException.class);
        assertThat(venda.getItens()).containsExactly(item);
        assertThat(venda.getValorTotal()).isEqualByComparingTo("12.00");
    }

    @Test
    void saldoInvalidoNaoAlteraSaldoNemAuditoria() {
        var lote = new Lote(EntidadesFixture.produto(false), "SINTETICO", null, null, BigDecimal.ZERO, autor);
        lote.movimentar(Integer.MAX_VALUE, autor);
        UUID outro = UUID.randomUUID();
        assertThatThrownBy(() -> lote.movimentar(1, outro)).isInstanceOf(RegraException.class);
        assertThat(lote.getSaldoAtual()).isEqualTo(Integer.MAX_VALUE);
        assertThat(lote.getUpdatedBy()).isEqualTo(autor);
        lote.movimentar(-Integer.MAX_VALUE, autor);
        assertThatThrownBy(() -> lote.movimentar(-1, outro)).isInstanceOf(RegraException.class);
        assertThat(lote.getSaldoAtual()).isZero();
        assertThat(lote.getUpdatedBy()).isEqualTo(autor);
    }

    @Test
    void cancelamentoEEstornoPreservamPrimeiroEventoEValoresHistoricos() {
        var venda = venda();
        venda.cancelar("Cancelamento sintético", instante, autor);
        venda.cancelar("Repetição", instante.plusSeconds(1), UUID.randomUUID());
        assertThat(venda.getStatus()).isEqualTo(StatusVenda.CANCELADA);
        assertThat(venda.getMotivoCancelamento()).isEqualTo("Cancelamento sintético");
        assertThat(venda.getCanceladaEm()).isEqualTo(instante);
        assertThat(venda.getCanceladaPor()).isEqualTo(autor);
        var pagamento = new Pagamento(ID_INICIAL, venda.getId(), autor, new BigDecimal("12.00"), Forma.PIX, instante, "fixture",
                "sintetico");
        pagamento.estornar("Estorno sintético", instante, autor);
        pagamento.estornar("Repetição", instante.plusSeconds(1), UUID.randomUUID());
        assertThat(pagamento.getStatus()).isEqualTo(StatusPagamento.ESTORNADO);
        assertThat(pagamento.getMotivoEstorno()).isEqualTo("Estorno sintético");
        assertThat(pagamento.getEstornadoEm()).isEqualTo(instante);
        assertThat(pagamento.getEstornadoPor()).isEqualTo(autor);
        assertThat(pagamento.getValor()).isEqualByComparingTo("12.00");
        assertThat(pagamento.getUpdatedBy()).isEqualTo(autor);
    }

    @Test
    void identidadePersistableETimestampsDoMovimentoMantidos() {
        var lote = new Lote(EntidadesFixture.produto(false), "SINTETICO", null, null, BigDecimal.ZERO, autor);
        var movimento = new MovEstoque(lote, null, autor, Movimento.ENTRADA, 1, null, instante);
        UUID id = movimento.getId();
        assertThat(movimento.isNew()).isTrue();
        assertThat(movimento.getCreatedAt()).isEqualTo(instante);
        assertThat(movimento.getUpdatedAt()).isEqualTo(instante);
        movimento.persistido();
        assertThat(movimento.isNew()).isFalse();
        assertThat(movimento.getId()).isEqualTo(id);
        assertThat(movimento.getCreatedBy()).isEqualTo(autor);
    }

    @Test
    void gettersNaoReintroduzemHashNaSerializacao() {
        var usuario = EntidadesFixture.usuario(Perfil.ADMIN);
        var json = JsonMapper.builder().findAndAddModules().build().valueToTree(usuario);
        assertThat(json.has("senhaHash")).isFalse();
        assertThat(json.has("new")).isFalse();
        assertThat(json.path("nome").asString()).isEqualTo(usuario.getNome());
    }
}
