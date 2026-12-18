package br.com.bossawebsolutions.bwserp.application.service;

import br.com.bossawebsolutions.bwserp.application.dto.ContaPublicaDto.Cadastro;
import br.com.bossawebsolutions.bwserp.application.security.Operador;
import br.com.bossawebsolutions.bwserp.application.support.SenhaBcrypt;
import br.com.bossawebsolutions.bwserp.domain.entity.Assinatura;
import br.com.bossawebsolutions.bwserp.domain.entity.Empresa;
import br.com.bossawebsolutions.bwserp.domain.entity.EnderecoCadastral;
import br.com.bossawebsolutions.bwserp.domain.entity.Usuario;
import br.com.bossawebsolutions.bwserp.domain.exception.RegraException;
import br.com.bossawebsolutions.bwserp.domain.repository.AssinaturaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.EmpresaRepository;
import br.com.bossawebsolutions.bwserp.domain.repository.UsuarioRepository;
import br.com.bossawebsolutions.bwserp.domain.support.DocumentosCadastrais;
import br.com.bossawebsolutions.bwserp.domain.support.TelefoneBrasileiro;
import org.hibernate.exception.ConstraintViolationException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CadastroEmpresaService {

    private final EmpresaRepository empresas;
    private final UsuarioRepository usuarios;
    private final PasswordEncoder encoder;
    private final AssinaturaRepository assinaturas;
    private final DocumentosJuridicosService juridico;

    public CadastroEmpresaService(EmpresaRepository empresas, UsuarioRepository usuarios, PasswordEncoder encoder,
            AssinaturaRepository assinaturas, DocumentosJuridicosService juridico) {
        this.empresas = empresas;
        this.usuarios = usuarios;
        this.encoder = encoder;
        this.assinaturas = assinaturas;
        this.juridico = juridico;
    }

    @Transactional
    public void cadastrar(Cadastro dados) {
        SenhaBcrypt.validarNova(dados.senha());
        String cpf = DocumentosCadastrais.cpf(dados.cpf());
        String telefone = TelefoneBrasileiro.normalizar(dados.telefone());
        String cnpj = validarDadosEmpresariais(dados);
        String razaoSocial = cnpj == null ? null : dados.razaoSocial().strip();
        var endereco = dados.endereco();
        var enderecoCadastral = new EnderecoCadastral(endereco.cep(), endereco.logradouro(), endereco.numero(),
                endereco.complemento(), endereco.bairro(), endereco.cidade(), endereco.uf());
        String email = UsuarioService.normalizar(dados.email());
        if (usuarios.emailReservado(email) || usuarios.existsByEmail(email)) {
            throw emailDuplicado();
        }
        if (usuarios.existsByCpf(cpf) || (cnpj != null && empresas.existsByCnpj(cnpj))) {
            throw documentoDuplicado();
        }

        String senhaHash = encoder.encode(dados.senha());
        try {
            var empresa = empresas.save(Empresa.aguardandoAtivacao(dados.nomeResponsavel(), razaoSocial, cnpj,
                    enderecoCadastral));
            var assinatura = assinaturas.save(Assinatura.pendente(empresa));
            var usuario = usuarios.saveAndFlush(Usuario.responsavelCadastro(empresa.getId(), dados.nomeResponsavel(), email,
                    senhaHash, cpf, telefone));
            juridico.registrarCadastro(new Operador(usuario.getId(), empresa.getId(), usuario.getPerfil()),
                    assinatura.getId(), dados.manifestacoes());
        } catch (DataIntegrityViolationException e) {
            if (e.getCause() instanceof ConstraintViolationException violacao) {
                String restricao = violacao.getConstraintName();
                if ("uk_usuario_email".equals(restricao) || "ck_usuario_email_reservado".equals(restricao)) {
                    throw emailDuplicado();
                }
                if ("uk_usuario_cpf".equals(restricao) || "uk_empresa_cnpj".equals(restricao)) {
                    throw documentoDuplicado();
                }
            }
            throw e;
        }
    }

    private static String validarDadosEmpresariais(Cadastro dados) {
        if (Boolean.TRUE.equals(dados.cadastrarComoEmpresa())) {
            if (dados.razaoSocial() == null || dados.razaoSocial().isBlank()
                    || dados.cnpj() == null || dados.cnpj().isBlank()) {
                throw RegraException.validacao("DADOS_EMPRESARIAIS_OBRIGATORIOS", "Informe a razão social e o CNPJ.");
            }
            return DocumentosCadastrais.cnpj(dados.cnpj());
        }
        if (dados.razaoSocial() != null || dados.cnpj() != null) {
            throw RegraException.validacao("DADOS_EMPRESARIAIS_INDEVIDOS", "Informe razão social e CNPJ apenas para PJ.");
        }
        return null;
    }

    private static RegraException emailDuplicado() {
        return RegraException.conflito("EMAIL_DUPLICADO", "Email já cadastrado.");
    }

    static RegraException documentoDuplicado() {
        return RegraException.conflito("DOCUMENTO_DUPLICADO", "Documento cadastral já utilizado.");
    }
}
