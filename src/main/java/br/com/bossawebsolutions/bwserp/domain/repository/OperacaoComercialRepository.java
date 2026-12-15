package br.com.bossawebsolutions.bwserp.domain.repository;

import br.com.bossawebsolutions.bwserp.domain.entity.OperacaoComercial;
import br.com.bossawebsolutions.bwserp.domain.enums.TipoOperacao;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;

public interface OperacaoComercialRepository extends JpaRepository<OperacaoComercial, UUID>,
        JpaSpecificationExecutor<OperacaoComercial> {

    Optional<OperacaoComercial> findByIdAndEmpresaIdAndUsuarioId(UUID id, UUID empresaId, UUID usuarioId);

    Optional<OperacaoComercial> findByEmpresaIdAndUsuarioIdAndTipoAndVendaIdAndPagamentoIdAndChave(
            UUID empresaId, UUID usuarioId, TipoOperacao tipo, UUID vendaId, UUID pagamentoId, String chave);
}
