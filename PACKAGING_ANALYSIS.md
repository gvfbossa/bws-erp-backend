# BWS ERP — análise de organização dos packages

Análise do código em `src/main/java` e `src/test/java`, do `pom.xml` e das
especificações locais. **Recomendação: adotar as camadas propostas, mantendo
os contextos funcionais como subpackages de cada camada.** Nenhuma refatoração
foi executada; a proposta depende da aprovação do usuário.

## 1. Árvore atual

São 52 arquivos Java principais em 28 packages, incluindo a raiz. Os nomes após
os dois-pontos indicam os tipos declarados nos arquivos, sem listar records internos.

```text
br.com.bossawebsolutions.bwserp
├── BwserpApplication
├── core
│   ├── api: AuthController, UsuariosController, UsuariosDto, UsuarioMapper,
│   │        Erros, OpenApiConfig, Pagina, Resultado
│   ├── application: AuthService, UsuarioService, Idempotencia
│   ├── domain: Usuario, Registro, RegraException, Tipos, Valores
│   ├── persistence: UsuarioRepository
│   └── security: SegurancaConfig, Operador, LoginLimiter
├── catalogo
│   ├── api: ProdutoController, ProdutoDto, ProdutoMapper
│   ├── application: ProdutoService
│   ├── domain: Produto
│   └── persistence: ProdutoRepository
├── clientes
│   ├── api: ClienteController, ClienteDto, ClienteMapper
│   ├── application: ClienteService
│   ├── domain: Cliente
│   └── persistence: ClienteRepository
├── estoque
│   ├── api: EstoqueController, EstoqueDto
│   ├── application: EstoqueService
│   ├── domain: Lote, MovEstoque
│   └── persistence: LoteRepository, MovEstoqueRepository
├── comercial
│   ├── api: VendaController, VendaDto
│   ├── application: VendaService
│   ├── domain: Venda, ItemVenda
│   └── persistence: VendaRepository
├── financeiro
│   ├── api: PagamentoDto
│   ├── application: RecebimentosService
│   ├── domain: Pagamento
│   └── persistence: PagamentoRepository
└── dashboard
    ├── api: DashboardController
    └── application: DashboardService
```

Há ainda dez arquivos de teste nos packages `api`, `persistence`, `core`,
`catalogo`, `estoque`, `comercial`, `financeiro` e `dashboard`, sob a mesma raiz
Java. `DashboardService.View` e `VendaService.Indicadores` são records internos
que também compõem respostas da API.

## 2. Justificativa e limites da organização atual

O agrupamento por contexto primeiro segue expressamente `ARCHITECTURE.md`:
monólito modular com core, catálogo, clientes, estoque, comercial, financeiro
e dashboard. Aproxima arquivos que mudam pelo mesmo motivo de negócio;
`application` concentra casos de uso/transações e `persistence` identifica
Spring Data/JPA. Não foram criados módulos Maven ou interfaces artificiais.

O grafo de imports entre contextos não apresenta ciclos:

```text
dashboard → comercial, estoque, core
comercial → clientes, estoque, financeiro, core
estoque → catalogo, core
catalogo, clientes, financeiro → core
```

Entretanto, essa separação é convencional, não uma fronteira imposta pelo
compilador. A implementação também tem pontos a melhorar:

- `api` reúne controllers, DTOs, mappers e, no core, configuração e tratamento
  de erros. A categoria ficou ampla demais.
- Serviços importam DTOs de `api`; o dashboard mantém seu DTO dentro do serviço.
- `core` reúne usuários, segurança e tipos de vários contextos; `Tipos` é um
  agrupador global de enums, inclusive comerciais e financeiros.
- Nem toda comunicação passa por serviços: `Lote` referencia `Produto`
  diretamente; `VendaRepository` consulta `Pagamento` via JPQL para indicadores.
  `LoteRepository` também constrói o DTO `EstoqueDto.Saldo` na consulta.

Esses acoplamentos não desaparecem com uma troca de nomes de packages. O
domínio atual também conhece JPA e códigos HTTP em `RegraException`; não se
trata de um domínio independente de frameworks/transporte.

## 3. Comparação com o padrão apresentado

| Aspecto | Estrutura atual: contexto → camada | Padrão apresentado: camada → contexto |
|---|---|---|
| Leitura de uma funcionalidade | Entidade, serviço e API próximos | Exige navegar entre camadas |
| Identificação de responsabilidades | `api` mistura papéis distintos | DTO, mapper, serviço e controller explícitos |
| Familiaridade para manutenção | Exige conhecer a convenção atual | Alinha-se ao padrão habitual do responsável pelo produto |
| Evolução dos contextos | Contextos visíveis na raiz; facilita uma futura extração | Contextos distribuídos; exige disciplina de dependências |
| Crescimento | `core` e `api` podem virar agrupamentos genéricos | Camadas globais também crescem demais se forem planas |
| Isolamento efetivo | Packages sozinhos não garantem isolamento | A mesma limitação permanece |

As duas opções comportam um monólito modular. A vantagem prática do padrão
preferido é a previsibilidade para a equipe; a desvantagem é perder parte da
proximidade física dos arquivos de cada contexto. Subpackages funcionais
reduzem esse custo sem acrescentar infraestrutura.

## 4. Proposta completa de reorganização

Manter a raiz Maven em `bws-erp/`, o package base e `BwserpApplication`.
Na árvore abaixo, `{a,b}` representa subpackages separados. Criar somente
packages que tenham tipos; a exceção de aplicação indicada é uma reserva de
convenção, não uma pasta vazia a criar.

```text
br.com.bossawebsolutions.bwserp
├── BwserpApplication
├── application
│   ├── dto
│   │   └── {core,catalogo,clientes,estoque,comercial,financeiro,dashboard}
│   ├── exception                       # quando houver exceções só de aplicação
│   ├── mapper
│   │   └── {core,catalogo,clientes}
│   ├── service
│   │   └── {core,catalogo,clientes,estoque,comercial,financeiro,dashboard}
│   ├── security: Operador, LoginLimiter
│   └── support: Idempotencia
├── config: SegurancaConfig, OpenApiConfig
├── domain
│   ├── entity
│   │   └── {core,catalogo,clientes,estoque,comercial,financeiro}
│   ├── repository
│   │   ├── {core,catalogo,clientes,estoque,comercial,financeiro}
│   │   └── estoque.projection: SaldoProjection
│   ├── enums: Tipos
│   ├── exception: RegraException
│   └── support: Valores
└── web
    ├── controller
    │   └── {core,catalogo,clientes,estoque,comercial,dashboard}
    └── exception: Erros
```

Mapeamento que cobre os tipos existentes:

| Origem | Destino proposto |
|---|---|
| `<contexto>.api.*Controller` | `web.controller.<contexto>` |
| `<contexto>.api.*Dto`, `core.api.Pagina/Resultado` | `application.dto.<contexto>` |
| `<contexto>.api.*Mapper` | `application.mapper.<contexto>` |
| `<contexto>.application.*Service` | `application.service.<contexto>` |
| Entidades de `<contexto>.domain`, incluindo `core.domain.Registro` | `domain.entity.<contexto>` |
| `<contexto>.persistence.*Repository` | `domain.repository.<contexto>` |
| Configurações, exceção, enums, apoio e segurança | Destinos individualizados na árvore acima |
| `DashboardService.View` | `application.dto.dashboard.DashboardDto.View` |
| `VendaService.Indicadores` | `application.dto.comercial.VendaDto.Indicadores` |

Os subpackages adicionais têm responsabilidades concretas: `security` contém
comportamento de autenticação/autorização, enquanto `config` contém sua
configuração; `support` acomoda os dois auxiliares existentes, sem tratá-los
como entidades ou serviços; `enums` identifica os tipos enumerados.

**Exceções:** recomendo `RegraException` em `domain.exception`, pois também é
lançada por entidades e validações de domínio. Colocá-la em
`application.exception` faria o domínio depender da aplicação. `Erros` é um
`@RestControllerAdvice` e pertence a `web.exception`, pois traduz falhas para
HTTP. `application.exception` fica disponível para futuras falhas exclusivas
de casos de uso. São ajustes justificados ao padrão preferencial.

**Projeção:** proponho um record `SaldoProjection` para o resultado de leitura
do repository, convertido pelo serviço para `EstoqueDto.Saldo`. Isso evita
que `domain.repository` dependa de `application.dto`. É um ajuste localizado,
além da movimentação física, e precisa integrar o escopo aprovado.

Não criar controller financeiro apenas por simetria: `VendaController` continua
expondo as rotas de recebimento/estorno e delegando a coordenação comercial.
Manter inicialmente `Tipos` e seus enums internos; distribuir enums por seus
contextos pode ser uma melhoria posterior, sem condicionar esta reorganização.

## 5. Impactos e validação de uma eventual refatoração

- **Código Java:** atualizar declarações de package, imports, referências a
  records internos e testes. Há 52 arquivos principais e dez de teste a revisar;
  o custo é moderado, com maior risco em referências textuais do que nos movimentos.
- **JPQL:** corrigir os nomes qualificados de `Tipos$StatusVenda` e
  `Tipos$StatusPagamento` em `VendaRepository`, além dos construtores de
  `EstoqueDto$Saldo` em `LoteRepository` ao introduzir a projeção. Imports
  corrigidos não bastam para atualizar essas strings.
- **Spring/JPA/MapStruct:** manter tudo abaixo de `BwserpApplication`, revisar
  imports explícitos de configuração e testes MVC, e regenerar mappers com
  build limpo. Mover repositories para `domain.repository` não remove sua
  dependência de Spring Data; não é necessário criar outra interface por repository.
- **Contratos e dados:** preservar endpoints, JSON, nomes explícitos de schemas
  OpenAPI, entidades/tabelas/colunas, enums persistidos, regras de segurança,
  limites transacionais e ordem dos locks. Não há motivo para mudar schema,
  coordenadas Maven, dependências ou criar migrations nesta refatoração.
- **Gate após aprovação:** executar `./mvnw -o -B clean verify`, revisar o
  OpenAPI gerado, as consultas do teste de mapeamento e os testes de autorização,
  idempotência, estoque e transações. Comparar os contratos antes/depois.
  Testes com PostgreSQL real continuam pendentes para a fase autorizada correspondente.
- **Documentação:** após aprovação, alinhar `ARCHITECTURE.md`, README e relatório
  de implementação; a organização por contexto na raiz é a orientação vigente
  até essa decisão. Alterar packages não autoriza iniciar a Fase 2.

## 6. Contextos funcionais e simplicidade

É possível preservar os sete contextos dentro do padrão proposto: por exemplo,
`application.service.estoque`, `domain.entity.estoque` e
`web.controller.estoque`. Eles permanecem contextos lógicos, embora deixem de
ser uma única subárvore física. Packages não equivalem, por si, a contextos
de domínio completamente isolados.

Manter coordenação entre contextos nos serviços; evitar acesso de um serviço
ao repository de outro contexto. Registrar como acoplamentos deliberados a
associação lote/produto e as consultas de indicadores entre agregados, sem
transformar sua revisão em requisito para mover packages. Reservar `core`
para usuários e elementos realmente compartilhados, sem concentrar novas
regras comerciais nele. Espelhar nos testes a responsabilidade/contexto
testado, mantendo testes de fluxo compartilhado identificáveis.

Não são necessários novos módulos Maven, microserviços, eventos, interfaces
por serviço ou novas bibliotecas. Se os limites passarem a sofrer violações
frequentes, avaliar então um teste automatizado de dependências.

**Situação desta entrega:** análise documental; nenhum código, package ou
configuração de execução alterado. Build e testes não foram reexecutados,
pois não houve mudança executável. Aguardar aprovação antes de qualquer
movimentação, extração de records ou ajuste de projeção.
