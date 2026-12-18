# Gerencie+Fácil · Fase 06 · Bloco 06A · Segurança pré-comercial

**18/12/2026. Parecer:** há impeditivos na base de build e no candidato local de backend. A decisão comercial permanece com o responsável.

Recorte: SEC-PRE-01–05 e E05A-DEV-01 da [seção 22.7 do Bloco 04.5A](RELATORIO_FASE_04_BLOCO_05A.md#2272-backlog-obrigatório-de-segurança-pré-lançamento). Resultados informados pelo operador: Maven verify, 457 testes frontend, lint, typecheck e build aprovados. `npm audit --omit=dev` reportou zero. O bundle de 503,40 kB tem aviso não impeditivo. Ambiente informado: Java 21.0.7, Node 22.13.1, npm 10.9.2 e Docker 29.10.0. A revisão usou leitura local e fontes oficiais.

| Apontamento | Classificação e ação necessária |
| --- | --- |
| **SEC-PRE-01 · Java** | **Impeditivo à comercialização** na base avaliada. O pacote Ubuntu 24.04 local `21.0.7+6~us1-0ubuntu1~24.04` é anterior ao build corrigido `21.0.13.1+2-1~24.04.1` do USN-9156-1. Registrar e usar Java 21 com patch vigente do fornecedor efetivo, inclusive no runtime escolhido. [Aviso Canonical](https://lists.ubuntu.com/archives/ubuntu-security-announce/2026-November/011667.html) |
| **SEC-PRE-02 · Node/npm** | **Impeditivo à comercialização** com o build atual. Node 22.24.0 é uma atualização de segurança compatível com Angular 21. npm 10.9.2 contém `tar` 6.2.1/7.4.3, afetado pelo CVE-2026-59873 na extração de pacotes, inclusive Linux. Node 22.24.0 traz npm 10.9.9 e até o lock oficial de npm 10.9.11 usa `tar` 7.5.22, ainda na faixa do CVE-2026-140240. `cross-spawn` 7.0.6/CVE-2026-137199 é **não aplicável** ao build Linux. Selecionar Node 22 corrigido e comprovar o conteúdo e os controles da distribuição npm efetivamente usada. [Node](https://nodejs.org/en/blog/release/v22.24.0), [índice de distribuição](https://nodejs.org/dist/index.json), [Angular](https://angular.dev/reference/versions), [lock npm](https://raw.githubusercontent.com/npm/cli/v10.9.11/package-lock.json), [tar crítico](https://github.com/advisories/GHSA-23hp-3jrh-7fpw), [tar alto](https://github.com/advisories/GHSA-7c32-79xj-j3jp), [cross-spawn](https://github.com/advisories/GHSA-ghv9-86vm-4v8m) |
| **SEC-PRE-03 · Maven** | **Não impeditivo com justificativa e controles**, limitado aos goals e às entradas descritos abaixo. Fixar os goals e restringir entradas externas. Se uma operação afetada for necessária, corrigir o plugin ou submeter o risco específico à decisão comercial. |
| **SEC-PRE-04 · Entrega** | **Impeditivo à comercialização** para o JAR atual. O Tomcat 11.0.27 empacotado está nas faixas de CVE-2026-136767 (interpretação HTTP) e CVE-2026-135103 (DoS quando h2c é usado). A exposição efetiva depende dos conectores e do proxy e fica **pendente de verificação**. Adotar um patch que inclua as correções. Spring Boot 4.2.1 é candidato confirmado com Tomcat 11.0.30 e Spring Security 7.2.1. Integridade local e procedência final são tratadas abaixo. [Apache Tomcat](https://tomcat.apache.org/security-11.html#Fixed_in_Apache_Tomcat_11.0.30), [Spring Boot 4.2.1](https://github.com/spring-projects/spring-boot/releases/tag/v4.2.1) |
| **SEC-PRE-05 · Suporte e risco residual** | **Pendente de verificação** para a entrega. Node 22 tem manutenção até 30/04/2027, Angular 21 tem LTS até 06/2027 e Spring publica patches OSS nas linhas Boot 4.2/Security 7.2. Confirmar suporte na data efetiva e tratar alto/crítico aplicável. Qualquer exceção comercial requer decisão específica documentada. [Node](https://github.com/nodejs/Release/blob/main/schedule.json), [Angular](https://angular.dev/reference/releases#actively-supported-versions), [Spring](https://spring.io/projects/) |
| **E05A-DEV-01** | **Não aplicável à comercialização**. Aceite de 14/12/2026 só para desenvolvimento controlado, até 13/01/2027 ou antes, no primeiro build de lançamento ou mudança relevante de risco. Sem renovação automática. Antes de extração externa, comprovar execução sem privilégios e segredos, isolamento sem montagem de HOME/daemon e limites de disco, memória, CPU e tempo. Usar entradas revisadas e loopback. Encerrar com registro do responsável após remediar ou restringir as operações afetadas e comprovar os controles. [Aceite e condições](RELATORIO_FASE_04_BLOCO_05A.md#227-aceite-humano-e-encerramento-técnico-com-ressalvas--14122026) |

### SEC-PRE-03 · Quatro avisos Maven

| Aviso | Aplicabilidade no escopo |
| --- | --- |
| [CVE-2025-67030](https://github.com/advisories/GHSA-6fmv-xxpf-w3cw) · Plexus Utils 3.6.0/4.0.2 | **Não impeditivo com justificativa e controles**. Resources 3.5.0 copia recursos e Clean 3.5.0 remove saídas. A extração de arquivo não confiável pelo método afetado não foi identificada nesse uso. Manter entradas locais revisadas e proibir extração ad hoc. Correções da biblioteca: 3.6.1/4.0.3. [Resources](https://maven.apache.org/plugins/maven-resources-plugin/index.html), [Clean](https://maven.apache.org/plugins/maven-clean-plugin/index.html) |
| [CVE-2025-48734](https://commons.apache.org/proper/commons-beanutils/security.html) · BeanUtils 1.9.4 | **Não aplicável** ao empacotamento descrito. Dependency 3.11.0 foi usado para inventário, sem caminho de propriedade não confiável. Correção 1.x: 1.11.0. |
| [CVE-2026-75140](https://github.com/advisories/GHSA-65r4-943x-97jj) · jsoup 1.19.1 | **Não aplicável** ao empacotamento descrito. Help 3.5.2 foi usado para `effective-pom`, sem XML não confiável identificado no parser afetado. Faixa corrigida publicada: 1.23.2. |
| [CVE-2026-71497](https://github.com/advisories/GHSA-pmhh-3w7g-xqp8) · jsoup 1.19.1 | **Não aplicável** ao goal de Help observado. Exige HTML não confiável e `Safelist` personalizada para elementos raw-text, condições ausentes nesse uso. Correção: 1.23.1. |

### SEC-PRE-04 · Evidência e limites

- **Resolvido com evidência no recorte local.** JAR com 525 entradas, 108 bibliotecas, CRC válido e sem entradas duplicadas. SPA com 121 arquivos e 13 referências locais de script/estilo existentes. A inspeção de nomes, recursos próprios do JAR e conteúdo da SPA não encontrou segredos nos padrões conferidos, credenciais literais, fixtures executáveis, sourcemaps ou ferramentas de teste. `spring-boot-jarmode-tools` presente é ferramenta de empacotamento, não de teste. [Spring Boot](https://docs.spring.io/spring-boot/maven-plugin/packaging.html)
- **Riscos de produção conferidos.** Spring Security 7.2.0 está na faixa do CVE-2026-59458, **não aplicável à configuração versionada** com Resource Server stateless, sem sessão HTTP autenticada. Os avisos de Authorization Server não se aplicam ao módulo ausente. Angular 21.2.27 está na faixa de dois avisos de SSR, **não aplicáveis à SPA estática** entregue. CVE-2026-111753 (XSRF) está **resolvido com evidência de versão**, pois o patch da linha 21 precede 21.2.27. [Spring Resource Server](https://spring.io/security/cve-2026-59458/), [Spring Authorization Server](https://spring.io/security/cve-2026-59421/), [Angular SSR](https://github.com/angular/angular/security/advisories/GHSA-c5gg-3qwv-2g5v), [Angular SSR/SVG](https://github.com/angular/angular/security/advisories/GHSA-8w5q-8rmj-hq8m), [Angular XSRF](https://github.com/advisories/GHSA-jfgx-762w-99vr)
- **Dependências de desenvolvimento.** O audit histórico do mesmo lock frontend registrou 18 apontamentos dev, 17 moderados e um alto, em `tar`. `tar` 7.5.24, `glob`, `minimatch` e `css-what` são de tooling. O alto de extração permanece aplicável quando há arquivos não confiáveis. O zero do audit de produção informado não cobre essas operações, o npm instalado ou os componentes Java. [Aviso tar](https://github.com/advisories/GHSA-7c32-79xj-j3jp), [inventário histórico](RELATORIO_FASE_04_BLOCO_05A.md#2264-achados-efetivos-desenvolvimentobuild-versus-produção)
- **Pendente de verificação.** Vincular JAR/SPA finais ao código, locks, ferramentas e resultados do build controlado. Anexar inventário e auditoria correspondentes aos componentes efetivamente distribuídos. A inspeção local por padrões e os hashes abaixo identificam os arquivos lidos, sem atestar cadeia de procedência ou ausência universal de segredos.

```text
JAR target/bwserp-backend-0.1.0-SNAPSHOT.jar
SHA-256 4406c4c1bea8f4fedccd67891ea8ce4c8160dfa9b052d6947a7b66007a44d5bb
SPA dist/bws-erp/browser/
SHA-256 086b3b6aed9914d65dbb3f331bcd8475b50f2eb0913e47f584db3e28b8ac51f5
Manifesto da SPA: SHA-256 por arquivo, dois espaços, caminho POSIX relativo, LF, ordem por caminho.
```

### 06A.3 · Correção do Tomcat via Spring Boot

- **Alteração.** Apenas o parent do Spring Boot em `pom.xml` passou de 4.2.0 para 4.2.1, sem overrides. A release oficial documenta Tomcat **11.0.30** e Spring Security **7.2.1**. São versões esperadas, com resolução e empacotamento local **pendentes de verificação**. O JAR anterior permanece no `target`. [Spring Boot 4.2.1](https://github.com/spring-projects/spring-boot/releases/tag/v4.2.1), [Apache Tomcat](https://tomcat.apache.org/security-11.html#Fixed_in_Apache_Tomcat_11.0.30)
- **Evidência local.** Maven 3.9.11 confirmou Java 21.0.13.1 (Ubuntu). O parent e o BOM 4.2.1 estão ausentes do cache. O teste de isolamento via Bubblewrap falhou com `Operation not permitted` ao abrir NETLINK_ROUTE. A aquisição e os testes executáveis ficaram pendentes. A pendência do npm segue separada.

#### Aquisição e validação direcionada pelo operador

Executar em cópia limpa da raiz do backend com o `pom.xml` atualizado, dentro de VM ou runner descartável sem privilégios. Confirmar antes: nenhum HOME, credencial, socket de daemon ou dados reais montados, saída HTTPS limitada ao Maven Central, e limites efetivos de disco, memória, CPU e tempo (por exemplo, 8 GiB, 4 GiB de RAM, 2 vCPUs e 20 minutos). Usar Java 21 corrigido e Maven 3.9.11 já verificados no runner. Os comandos usam HOME, configurações e cache próprios desse ambiente. [Mirror Maven](https://maven.apache.org/guides/mini/guide-mirror-settings.html), [checksums estritos](https://maven.apache.org/ref/3.9.11/maven-embedder/cli.html)

```bash
set -euo pipefail
: "${JAVA_HOME:?Defina o Java 21 corrigido do runner}"
: "${MAVEN_HOME:?Defina o Maven 3.9.11 do runner}"
test "$(id -u)" -ne 0
umask 077
isolado=$(mktemp -d /tmp/gmf-maven-066a3.XXXXXX)
mkdir "$isolado/home" "$isolado/repo" "$isolado/tmp"
printf '%s\n' '<settings/>' > "$isolado/global.xml"
cat > "$isolado/settings.xml" <<'XML'
<settings>
  <mirrors>
    <mirror>
      <id>central-oficial</id>
      <mirrorOf>*</mirrorOf>
      <url>https://repo.maven.apache.org/maven2</url>
    </mirror>
  </mirrors>
</settings>
XML
maven_isolado() {
    timeout --kill-after=15s 20m env -i HOME="$isolado/home" JAVA_HOME="$JAVA_HOME" \
        PATH="$JAVA_HOME/bin:/usr/bin:/bin" LANG=C.UTF-8 TMPDIR="$isolado/tmp" \
        MAVEN_OPTS="-Duser.home=$isolado/home" \
        "$MAVEN_HOME/bin/mvn" -B -ntp -C -gs "$isolado/global.xml" \
        -s "$isolado/settings.xml" -Dmaven.repo.local="$isolado/repo" "$@"
}
maven_isolado --version
maven_isolado clean package \
    '-Dtest=AuthCookieFilterTest,SegurancaMvcTest#autenticacaoBearerNaoCriaSessaoNemAutenticaRequisicaoSeguinte+trocaSenhaExigeCsrfEBearerEEntregaNovosCookiesSomenteNoSucesso+openApiGeradoDocumentaRotasDTOsEIdempotenciaSemEntidades'
jar_path=target/bwserp-backend-0.1.0-SNAPSHOT.jar
"$JAVA_HOME/bin/jar" tf "$jar_path" > "$isolado/jar-entries.txt"
grep -Ex 'BOOT-INF/lib/tomcat-embed-core-11\.0\.30\.jar' "$isolado/jar-entries.txt"
grep -Ex 'BOOT-INF/lib/spring-security-core-7\.2\.1\.jar' "$isolado/jar-entries.txt"
grep -E '^BOOT-INF/lib/(tomcat-embed-|spring-security-)' "$isolado/jar-entries.txt" |
    awk '/tomcat-embed-/ && !/-11[.]0[.]30[.]jar$/ { fail=1 }
         /spring-security-/ && !/-7[.]2[.]1[.]jar$/ { fail=1 }
         { print } END { exit fail }'
sha256sum "$jar_path"
```

Registrar as versões observadas, SHA-256 e resultado dos testes selecionados. A regressão completa e o fechamento comercial continuam separados.

### Resultado da homologação pelo operador — 18/12/2026

- Java 21.0.13.1 confirmado.
- Spring Boot 4.2.1 compilado com sucesso.
- Tomcat 11.0.30 confirmado no JAR.
- Spring Security 7.2.1 confirmado no JAR.
- Maven verify: 537 testes, zero falhas, erros ou ignorados.
- Aquisição via Maven Central oficial, checksums estritos
  e configurações temporárias sem credenciais.
- Cache Maven local utilizado, sem isolamento integral.
- Risco residual do tooling e pendência npm permanecem abertos.
- Runtime de produção e artefatos finais sujeitos à validação.
- Aprovação desta atualização não equivale à liberação comercial.

332641a6cf5d988e185a4ae5a92490630c1892b7c4577d18f3e417d6d343575b  target/bwserp-backend-0.1.0-SNAPSHOT.jar
