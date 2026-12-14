# BWS ERP — refatoração de packages

## Escopo

Refatoração autorizada da Fase 1, com packages planos por responsabilidade.
A solicitação aprovada substitui a proposta inicial de subpackages por contexto
do PACKAGING_ANALYSIS.md. A raiz Maven continua em bws-erp/ e o package base
é br.com.bossawebsolutions.bwserp. Nenhuma Fase 2 foi iniciada.
**Concluída: build limpo aprovado, 60 testes sem falhas, erros ou ignorados.**

## Estrutura anterior

52 arquivos principais em 28 packages, incluindo a raiz:

```text
br.com.bossawebsolutions.bwserp
├── BwserpApplication
├── core/{api,application,domain,persistence,security}
├── catalogo/{api,application,domain,persistence}
├── clientes/{api,application,domain,persistence}
├── estoque/{api,application,domain,persistence}
├── comercial/{api,application,domain,persistence}
├── financeiro/{api,application,domain,persistence}
└── dashboard/{api,application}
```

Cada item entre chaves representa um package. DTOs, controllers e mappers
compartilhavam api; configurações também apareciam ali. Tipos agrupava oito
enums. Serviços declaravam DTOs e RegraException carregava status HTTP.

## Estrutura final

65 arquivos principais em 16 packages, incluindo a raiz, e 14 arquivos de teste.

```text
br.com.bossawebsolutions.bwserp
├── BwserpApplication
├── application
│   ├── dto: ClienteDto, DashboardDto, EstoqueDto, PagamentoDto, Pagina,
│   │        ProdutoDto, Resultado, UsuariosDto, VendaDto
│   ├── exception: AutenticacaoException, LimiteLoginException
│   ├── mapper: ClienteMapper, ProdutoMapper, UsuarioMapper
│   ├── service: AuthService, ClienteService, DashboardService, EstoqueService,
│   │            ProdutoService, RecebimentosService, UsuarioService, VendaService
│   ├── security: LoginLimiter, Operador
│   └── support: Idempotencia
├── config: OpenApiConfig, SegurancaConfig
├── domain
│   ├── entity: Cliente, ItemVenda, Lote, MovEstoque, Pagamento, Produto,
│   │           Registro, Usuario, Venda
│   ├── enums: Canal, Forma, Movimento, Perfil, StatusFinanceiro,
│   │          StatusPagamento, StatusVenda, TipoCliente, TipoFalha
│   ├── exception: RegraException
│   ├── repository: ClienteRepository, LoteRepository, MovEstoqueRepository,
│   │               PagamentoRepository, ProdutoRepository, UsuarioRepository,
│   │               VendaRepository
│   │   └── projection: SaldoProjection
│   └── support: Valores
└── web
    ├── controller: AuthController, ClienteController, DashboardController,
    │              EstoqueController, ProdutoController, UsuariosController,
    │              VendaController
    └── exception: Erros, ErrosSeguranca
```

Não há subpackages funcionais nem packages vazios. Os contextos permanecem
lógicos, identificados pelos nomes, responsabilidades e coordenação dos serviços.
Testes seguem application.dto/security/service, domain.repository/support e
web.controller/exception.

## Alterações e dependências corrigidas

- Classes, imports e testes realocados para a estrutura final. Tipos removida;
  os oito enums anteriores são tipos individuais, preservando constantes e
  persistência como strings. TipoFalha acrescenta classificação de negócio.
- DashboardService.View movido para DashboardDto.View;
  VendaService.Indicadores movido para VendaDto.Indicadores. Os nomes explícitos
  dos schemas OpenAPI foram mantidos, assim como seus campos e tipos JSON.
- LoteRepository retorna SaldoProjection e não importa DTOs. EstoqueService
  converte a projeção, preservando conteúdo, saldos e metadados de paginação.
  Construtores JPQL e referências qualificadas dos enums foram atualizados.
- RegraException conserva code/detail e classificação de negócio, sem status
  HTTP. Erros traduz validação/conflito/ausência/acesso negado para 400/409/404/403.
  Autenticação e limite de login são falhas da aplicação, traduzidas para 401/429.
- ErrosSeguranca concentra as respostas 401/403 dos filtros, implementando os
  contratos nativos do Spring Security; config apenas conecta os adaptadores.
  Não foram criadas interfaces próprias ou dependências adicionais.
- AGENTS.md, ARCHITECTURE.md, README.md e IMPLEMENTATION_REPORT.md consolidados
  com o novo padrão. PACKAGING_ANALYSIS.md permanece como análise histórica.

## Decisões e preservação de comportamento

Camadas planas atendem ao padrão solicitado sem replicar contexto em cada
responsabilidade. Foram preservados os limites transacionais, propagação,
isolamento, locks, autorização, idempotência, preços/custos históricos e regras
de recebimento/cancelamento. Nenhuma alteração de regra foi acrescentada.

Associação Lote/Produto e consultas de indicadores envolvendo Venda/Pagamento
continuam como acoplamentos deliberados do monólito. JPA e Spring Data continuam
no domínio conforme a arquitetura pragmática existente; não foram introduzidos
ports/adapters, módulos Maven ou outra camada de repositories.

## Validação

- Referência anterior: clean verify aprovado com 52 testes.
- Movimentação/enums/DTOs/projeção: clean test aprovado com 52 testes.
- Exceções desacopladas: clean test aprovado com 52 testes.
- Regressões específicas: sete casos de tradução HTTP e um caso de projeção;
  clean test aprovado com 60 testes, sem falhas, erros ou ignorados.
- Gate final: `./mvnw -o -B clean verify` — **BUILD SUCCESS; 60 testes,
  0 falhas, 0 erros, 0 ignorados**. Concluído em 27/11/2026 às 13:48:33 -03:00,
  duração 10,054 s. JAR executável Boot gerado em
  `target/bwserp-backend-0.1.0-SNAPSHOT.jar`; resultados em
  `target/surefire-reports/`.
- Os 52 casos originais permanecem. OpenAPI comparado como JSON ao snapshot
  anterior: idêntico, com 19 rotas/25 operações; documento gerado em
  `target/openapi.json`. Corpos/mapeamentos das oito entidades e Registro,
  anotações transacionais, pom.xml e application.yml preservados.
- Conferência de fontes: apenas os packages oficiais, sem pastas Java vazias
  ou referências antigas; nenhum import/referência do domínio para application,
  web ou config, nem classes HTTP nessa camada. Todos os enums antigos mantêm
  constantes e valores persistidos.

Logs locais: /tmp/bwserp-packaging-baseline.log,
/tmp/bwserp-packaging-stage1b.log, /tmp/bwserp-packaging-stage2.log,
/tmp/bwserp-packaging-stage3.log e /tmp/bwserp-packaging-final.log.
A primeira tentativa parcial de movimentação exigiu completar a criação do
diretório da projeção; o gate só foi aprovado após a correção.

## Pendências e riscos

PostgreSQL real, constraints/FKs efetivas, rollback/concorrência em banco,
bootstrap, migrations e inicialização integral continuam pendentes da Fase 2.
Nenhum banco, DDL, infraestrutura ou frontend foi criado/executado.
Packages planos não impõem isolamento de contextos pelo compilador; manter
disciplina na coordenação entre serviços. A decisão anterior sobre suporte da
linha Boot 3.5 permanece registrada para homologação e não foi alterada aqui.
Não há falha bloqueante de compilação/testes isolados restante. Execução
encerrada após a refatoração; aguardar novas instruções.
