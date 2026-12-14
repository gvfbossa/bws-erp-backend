# Diretrizes obrigatórias
Leia todos os documentos de especificação antes de editar. BWS ERP (bwserp) é um produto da Bossa Web Solutions, inicialmente monoempresa. A ALHUME é apenas o primeiro caso de validação comercial, não a identidade do produto. Não codifique regras específicas de alho. Priorize simplicidade, segurança e contratos corretos, não compatibilidade com código inexistente. Trabalhe autonomamente em etapas, compile e teste a cada etapa. Não invente resultados de testes. Não faça deploy remoto, push, alterações em infraestrutura existente ou uso de credenciais reais. Não sobrescreva trabalho existente. Registre decisões e divergências no IMPLEMENTATION_REPORT.md. Não adicione dependências ou funcionalidades fora do escopo sem justificar. Nunca exponha segredos, hashes de senha ou dados pessoais em logs. Use dados sintéticos. Em conflito entre documentos, priorize invariantes de negócio e segurança; documente a resolução. Não declare pronto se houver falhas bloqueantes.

## Organização arquitetural oficial

Injeção de dependências exclusivamente por construtor, inclusive nos testes.
Métodos @Bean podem receber dependências por parâmetros. Não usar injeção por
campos ou setters, inclusive @Autowired, @Inject, @Resource e @Value em campos.
Mocks de contexto Spring devem ser declarados por tipo/configuração e recebidos
no construtor do teste, sem campos @MockitoBean como pontos de injeção.

Usar o package base br.com.bossawebsolutions.bwserp e organização plana por
responsabilidade: application.dto, application.exception, application.mapper,
application.service, application.security, application.support, config,
domain.entity, domain.enums, domain.exception, domain.repository,
domain.repository.projection, domain.support, web.controller e web.exception.
Não criar subpackages por contexto sem necessidade concreta e justificativa
documentada. Não criar packages vazios. Contextos são lógicos e identificados
pelos nomes/responsabilidades das classes; manter o monólito modular simples.

Enums em arquivos individuais; não recriar Tipos. DTOs fora dos serviços.
Exceções de domínio em domain.exception, sem conceitos/classes/status HTTP;
traduzir falhas para HTTP exclusivamente nos adaptadores web. Exceções de
autenticação e limite de login são da aplicação. Repositories e projeções não
dependem de DTOs nem de outras classes da aplicação; converter SaldoProjection
no serviço. Não introduzir interfaces, dependências ou padrões desnecessários.
Preservar contratos REST, schemas OpenAPI, mapeamentos JPA, valores dos enums,
segurança, transações e ordem de locks. Revisar também referências textuais
JPQL e executar build limpo com todos os testes isolados após refatorações.
Testes devem seguir a organização por responsabilidade. Detalhes em
ARCHITECTURE.md e PACKAGING_REFACTORING_REPORT.md. Este padrão substitui a
organização física anterior por contexto e a proposta histórica da análise.


# Estado da Fase 2

O Bloco 2.4 foi autorizado e homologou F2-23/24/27/28/29, conforme
`RELATORIO_FASE_02_BLOCO_04.md` (consolidação final de 09/12/2026).
Fase 2 encerrada no escopo técnico exercitado: 368 testes isolados e 69
PostgreSQL, zero falhas/erros/ignorados. Preservar V1 e contratos; os índices
foram mantidos após medição. A captura de logs vale para canais/configurações
exercitados, sem certificação universal ou aprovação de produção.
Não iniciar a Fase 3 sem autorização explícita. As restrições de blocos
anteriores abaixo são históricas e não revogam a autorização já executada.

## Formatação, legibilidade e encapsulamento obrigatórios

Usar indentação de quatro espaços, imports organizados e sem imports/código
comprovadamente não utilizados. Separar declarações e instruções; usar chaves
nos blocos condicionais/laços. Quebrar parâmetros e encadeamentos longos em
linhas legíveis, preservando literais, especialmente nomes qualificados em JPQL.
Preferir nomes claros e métodos privados com responsabilidade concreta; não
criar abstrações apenas para reduzir linhas. Revisar produção e testes.

Todas as entidades e Registro devem manter atributos privados, construtor sem
argumentos protegido para JPA e getters necessários. Não criar setters
indiscriminados nem setters para testes. Construir objetos completos e alterar
estado por operações de domínio; preservar snapshots, saldo, estados e
auditoria. Coleções do agregado expõem visão não modificável. IDs e versões
não podem ser atribuídos por consumidores; versões são geridas pelo ORM.
Fixtures devem usar operações reais; reflexão de teste é restrita à simulação
de identidade/versão hidratadas pelo ORM, sem contornar regras de negócio.
Preservar acesso JPA por campo, annotations, Persistable, callbacks, proxies,
ordem de validações/locks e fronteiras transacionais. Conferir metadados,
MapStruct, JPQL e OpenAPI após refatorar.

Falhas inesperadas tratadas globalmente geram um único log SLF4J ERROR com
eventId gerado no servidor e metadados técnicos confiáveis, correlacionado ao
ProblemDetail 500. Não registrar Throwable, mensagens, causas, stack traces,
URLs, payloads, identidades ou credenciais. Erros esperados não são erros
internos. Não introduzir MDC sem necessidade; se usado futuramente, limpar
o contexto no finally da requisição.

## Dependências e compatibilidade — Bloco 4

Baseline adotada: Java 21, Spring Boot 4.2.0 e Springdoc 3.2.1. Usar o BOM/parent
Boot para dependências gerenciadas; justificar versões externas (MapStruct
1.6.3 e Springdoc) e qualquer override. Não usar dependências SNAPSHOT/RC/
milestone nem adotar linha sem suporte OSS ativo sem decisão explícita. Conferir
suporte e matrizes oficiais na data de cada atualização.

Usar Jackson 3/JsonMapper e anotações com.fasterxml.jackson.annotation; não
introduzir ponte Jackson 2. Preservar frações rejeitadas, campos desconhecidos,
BigDecimal, datas ISO, ProblemDetail/eventId e validação de inteiros nulos.
Propriedades de erro ficam em spring.web.error; probes de health continuam
explicitamente desabilitadas. Atualizações de stack exigem build limpo, testes
reais dos comportamentos e comparação de dependências/OpenAPI/JPA/JPQL/
segurança/transações/locks, sem substituir a homologação PostgreSQL da Fase 2.

## Escopo histórico — Fase 2, Bloco 2.2

Implementar exclusivamente Compose PostgreSQL 17 dedicado ao `bwserp`,
configuração da aplicação, execução real da V1 ainda não publicada e bootstrap
administrativo. Conferir colisões antes de criar qualquer container/volume;
nunca acessar ou remover recursos de outros projetos nem apagar volumes. Usar
somente credenciais e dados sintéticos, proteger `.env` e não imprimir segredos.
Naquele escopo, não iniciar o Bloco 2.3; as autorizações posteriores para 2.3A
e 2.3B estão registradas nas seções deste arquivo e seus relatórios próprios.

Manter Flyway como fonte do schema, `ddl-auto=validate`, `clean-disabled=true`,
`open-in-view=false`, UTC e segredos externalizados. Não usar H2, schema
create/update, credenciais padrão ou migrations destrutivas. O bootstrap deve
validar as regras de usuário/senha existentes, usar BCrypt, transação e proteção
contra concorrência, ser idempotente e nunca sobrescrever usuário. Sem ADMIN
ativo e com configuração ausente/inválida, falhar sem expor valores. Atualizar
IMPLEMENTATION_REPORT.md, README, especificações afetadas e o relatório do
bloco incrementalmente; distinguir testes isolados de homologação real.

## Escopo concluído à época — Fase 2, Bloco 2.3A

Adicionar e executar testes PostgreSQL descartáveis para F2-02 a F2-09 usando
Testcontainers PostgreSQL 17, Flyway e `ddl-auto=validate`. A suíte deve falhar
explicitamente se Docker/daemon estiver indisponível e não pode usar o banco nem
o volume persistente de desenvolvimento. Não usar H2, não alterar a V1 aplicada
ou acessar recursos de outros projetos. À época, o Bloco 2.3B ainda dependia de
autorização. Rodar testes isolados e de integração em gates separados; os ITs
terminam em `*IT` e não devem ser ignorados no gate PostgreSQL.

## Escopo autorizado concluído — Fase 2, Bloco 2.3B

Os cenários F2-10 a F2-19 foram exercitados com PostgreSQL real descartável,
workers e transações independentes. `PostgresConcurrencyIT` confirma espera de
locks por `pg_stat_activity`/`pg_blocking_pids`, usa timeouts, propaga exceções
e encerra executores. Usar a coordenada Testcontainers 2.x
`org.testcontainers:testcontainers-postgresql`, gerenciada pelo BOM atual.
A correção de produção deste bloco limita-se à revalidação do operador ADMIN
sob os locks globais em `UsuarioService.editar`. Os limites por cenário estão
no relatório. Não iniciar o Bloco 2.3C sem autorização explícita.
