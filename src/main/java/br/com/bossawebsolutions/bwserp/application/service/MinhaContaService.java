package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Endereco;
import br.com.bossawebsolutions.bwserp.application.dto.MinhaContaDto;
import br.com.bossawebsolutions.bwserp.application.dto.SessaoEmitida;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.SenhaBcrypt;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.enums.OperacaoCadastral;
import br.com.bossawebsolutions.bwserp.domain.enums.Perfil;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AuditoriaCadastralRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.RecuperacaoSenhaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.domain.support.TelefoneBrasileiro;
import java.time.Clock;
import java.util.Optional;
import java.util.UUID;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class MinhaContaService {

    private final UsuarioRepository usuarios;
    private final EmpresaRepository empresas;
    private final AuthService auth;
    private final RecuperacaoSenhaRepository recuperacoes;
    private final AuditoriaCadastralRepository auditoria;
    private final PasswordEncoder encoder;
    private final Clock clock;

    public MinhaContaService(UsuarioRepository usuarios, EmpresaRepository empresas, AuthService auth,
            RecuperacaoSenhaRepository recuperacoes, AuditoriaCadastralRepository auditoria,
            PasswordEncoder encoder, Clock clock) {
        this.usuarios = usuarios;
        this.empresas = empresas;
        this.auth = auth;
        this.recuperacoes = recuperacoes;
        this.auditoria = auditoria;
        this.encoder = encoder;
        this.clock = clock;
    }

    public MinhaContaDto.DadosPessoais consultar(Operador op) {
        return dadosPessoais(usuarioAtual(op, usuarios.findByIdAndEmpresaId(op.id(), op.empresaId())));
    }

    @Transactional
    public MinhaContaDto.DadosPessoais atualizar(Operador op, MinhaContaDto.EditarDadosPessoais dados) {
        var usuario = bloquearUsuario(op);
        String telefone = dados.telefone() == null ? null : TelefoneBrasileiro.normalizar(dados.telefone());
        usuario.atualizarDadosPessoais(dados.nome(), telefone);
        registrar(op, OperacaoCadastral.DADOS_PESSOAIS);
        return dadosPessoais(usuario);
    }

    @Transactional
    public SessaoEmitida trocarSenha(Operador op, UUID sessaoId, String refresh, MinhaContaDto.TrocarSenha dados) {
        var usuario = bloquearUsuario(op);
        var anterior = auth.sessaoParaTrocaDeSenha(usuario, sessaoId, refresh);
        if (SenhaBcrypt.excedeLimite(dados.senhaAtual()) || !encoder.matches(dados.senhaAtual(), usuario.getSenhaHash())) {
            throw RegraException.validacao("SENHA_ATUAL_INVALIDA", "A senha atual é inválida.");
        }
        SenhaBcrypt.validarNova(dados.novaSenha());
        usuario.redefinirSenha(encoder.encode(dados.novaSenha()));
        recuperacoes.findByEmpresaIdAndUsuarioId(op.empresaId(), op.id()).ifPresent(recuperacoes::delete);
        var sessao = auth.substituirSessaoAposTrocaDeSenha(usuario, anterior);
        registrar(op, OperacaoCadastral.TROCA_SENHA);
        return sessao;
    }

    public MinhaContaDto.DadosEmpresa consultarEmpresa(Operador op) {
        exigirTitular(usuarioAtual(op, usuarios.findByIdAndEmpresaId(op.id(), op.empresaId())));
        return dadosEmpresa(empresas.findById(op.empresaId()).orElseThrow(RegraException::ausente));
    }

    @Transactional
    public MinhaContaDto.DadosEmpresa atualizarEndereco(Operador op, Endereco endereco) {
        var empresa = bloquearEmpresaDoTitular(op);
        empresa.atualizarEndereco(new EnderecoCadastral(endereco.cep(), endereco.logradouro(), endereco.numero(),
                endereco.complemento(), endereco.bairro(), endereco.cidade(), endereco.uf()), op.id());
        registrar(op, OperacaoCadastral.ENDERECO);
        return dadosEmpresa(empresa);
    }

    @Transactional
    public MinhaContaDto.DadosEmpresa converterParaPj(Operador op, MinhaContaDto.ConverterParaPj dados) {
        var empresa = bloquearEmpresaDoTitular(op);
        empresa.converterParaPj(dados.razaoSocial(), dados.cnpj(), op.id());
        try {
            empresas.flush();
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException violacao
                    && "uk_empresa_cnpj".equals(violacao.getConstraintName())) {
                throw CadastroEmpresaService.documentoDuplicado();
            }
            throw e;
        }
        registrar(op, OperacaoCadastral.CONVERSAO_PJ);
        return dadosEmpresa(empresa);
    }

    private Usuario bloquearUsuario(Operador op) {
        return usuarioAtual(op, usuarios.bloquear(op.id(), op.empresaId()));
    }

    private static Usuario usuarioAtual(Operador op, Optional<Usuario> resultado) {
        return resultado.filter(u -> u.isAtivo() && u.getPerfil() == op.perfil() && u.getPerfil() != Perfil.SUPER_ADMIN)
                .orElseThrow(RegraException::proibido);
    }

    private Empresa bloquearEmpresaDoTitular(Operador op) {
        exigirTitular(bloquearUsuario(op));
        return empresas.bloquear(op.empresaId()).filter(Empresa::isAtivo).orElseThrow(RegraException::proibido);
    }

    private static void exigirTitular(Usuario usuario) {
        if (!usuario.isTitularContratacao()) {
            throw RegraException.proibido();
        }
    }

    private void registrar(Operador op, OperacaoCadastral operacao) {
        auditoria.registrar(op.empresaId(), op.id(), operacao, clock.instant());
    }

    private static MinhaContaDto.DadosPessoais dadosPessoais(Usuario usuario) {
        return new MinhaContaDto.DadosPessoais(usuario.getId(), usuario.getNome(), usuario.getTelefone(),
                usuario.getCpf(), usuario.getEmail(), usuario.isTitularContratacao());
    }

    private static MinhaContaDto.DadosEmpresa dadosEmpresa(Empresa empresa) {
        var endereco = empresa.getEnderecoCadastral();
        return new MinhaContaDto.DadosEmpresa(empresa.getId(), empresa.getCnpj() != null, empresa.getRazaoSocial(),
                empresa.getCnpj(), endereco == null ? null : new Endereco(endereco.getCep(), endereco.getLogradouro(),
                        endereco.getNumero(), endereco.getComplemento(), endereco.getBairro(), endereco.getCidade(),
                        endereco.getUf()));
    }
}
