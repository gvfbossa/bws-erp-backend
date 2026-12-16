# Fase 05 — Bloco 07 — Melhorias de UX

| Item | Entrega |
| --- | --- |
| UX-001 | Cadastro público, redefinição, criação de usuários e bootstrap de contas novas exigem oito caracteres, maiúscula, minúscula, decimal e pontuação ou símbolo Unicode. Espaços não contam como especiais. As mensagens ocultam a unidade do limite do BCrypt. A autenticação de senhas já cadastradas mantém a regra anterior. |
| UX-002 | O cadastro exibe “Cadastro efetuado com sucesso!” e abre o login após três segundos. A pessoa pode usar o link imediatamente. Sair da página cancela o redirecionamento. O feedback é provisório até o redesenho do cadastro. |
| UX-004 | “Assinar agora” e “Retomar contratação” ocupam a ação principal do cartão do plano. “Atualizar situação” permanece secundária. A tela informa quando a contratação está indisponível, inclusive se o Portal continuar disponível. |
| UX-005 | Os seletores de conta pública, assinatura e plataforma mostram lua ou sol em Lucide com rótulo textual. O serviço mantém a preferência e os temas existentes. |

## Verificações

| Gate direcionado | Resultado |
| --- | --- |
| Maven offline em cópia temporária | 53 testes aprovados, zero falhas, erros ou ignorados. Foram executados `UsuarioServiceTest`, `CadastroEmpresaServiceTest`, `RecuperacaoSenhaServiceTest`, `BootstrapAdminServiceTest`, `BootstrapSuperAdminServiceTest`, `AuthServiceTest` e os métodos de conta pública, política comum de senha e OpenAPI de `SegurancaMvcTest`. O schema publica mínimo 8 e máximo 72 para senhas novas e conserva o schema de login. |
| Angular e Vitest | 44 testes aprovados em `form-errors.spec.ts`, `public-account.component.spec.ts`, `subscription.component.spec.ts`, `usuario-form.component.spec.ts` e `theme.service.spec.ts`. Incluem o limite do BCrypt, o temporizador de três segundos e seu cancelamento, a hierarquia dos botões e a troca do ícone e da preferência de tema. |
| Compilação e análise estática | Build Angular de produção em diretório temporário aprovado, com 498,53 kB iniciais e 124,26 kB estimados de transferência. Passaram ESLint dos componentes e utilitário alterados, typecheck E2E, sintaxe dos harnesses editados e `git diff --check`. |

Na primeira verificação do schema, o Springdoc publicou o mínimo implícito
de `@Size`. Os limites foram declarados separadamente para manter mensagens
específicas e o mínimo publicado foi revalidado.

## Arquivos alterados

- Backend em `src/main/java` — `SenhaBcrypt.java`, `ContaPublicaDto.java`, `UsuariosDto.java`, `CadastroEmpresaService.java`, `RecuperacaoSenhaService.java`, `UsuarioService.java`, `BootstrapAdminService.java` e `BootstrapSuperAdminService.java`.
- Testes backend — `BootstrapAdminServiceTest.java`, `BootstrapSuperAdminServiceTest.java`, `CadastroEmpresaServiceTest.java`, `RecuperacaoSenhaServiceTest.java`, `UsuarioServiceTest.java`, `SegurancaMvcTest.java`, `PostgresAssinaturasIT.java`, `PostgresBootstrapIT.java`, `PostgresContasPublicasIT.java`, `PostgresIntegrationTestSupport.java`, `PostgresMultiempresaIT.java` e `PostgresRollbackAndFinancialIT.java`.
- Frontend em `src/app` — `form-errors.ts` e sua spec, componentes `public-account`, `subscription` e `usuario-form` com seus templates e specs, e `platform-shell.component.ts` e `.html`.
- Fixtures e harnesses — `HOMOLOGAR_STRIPE_F056.py`, `scripts/real-auth-041b.mjs`, `scripts/real-auth-integration.mjs`, `tests/commercial.spec.ts`, `tests/support/public-registration.ts` e as specs de integração `real-commercial`, `real-dashboard`, `real-platform-055` e `real-public-044b`. Os geradores de senhas sintéticas incluem um prefixo que garante as quatro classes.
- Documentação — `API_CONTRACT.md`, `README.md`, `IMPLEMENTATION_REPORT.md` e este relatório.

## Pendências

A revisão em navegador e os cenários Playwright de cadastro, contratação e
tema ficam para o host. A abertura de socket em loopback retornou
`Operation not permitted` neste ambiente. As suítes amplas e as rodadas
Stripe/PostgreSQL já homologadas ficaram fora do gate direcionado do bloco.
