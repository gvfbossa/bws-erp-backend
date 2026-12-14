#!/usr/bin/env python3
"""Coleta complementar PUBLICA de seguranca do baseline mantido.

Executar manualmente fora do sandbox. Migracao Angular adiada: sem consultas
de versoes/migracoes Angular, TypeScript ou bibliotecas para troca de major.

Sem --executar: plano local, sem rede ou escrita. --retomar DIRETORIO reaproveita
sucessos integros e repete apenas falhas/pendencias, em NOVO diretorio.
Nao instala, executa npm/Maven, baixa binarios ou executa conteudo recebido.
"""

import argparse
import datetime
import hashlib
import json
from pathlib import Path
import re
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET


ROOT = Path(__file__).resolve().parent
MANUAL = ROOT / "target/validation/bloco-04-05a/manual"
SOURCE = MANUAL / "consultas-20261214T200609.363777Z"
PLUGIN_INPUT = MANUAL / "analise-plugins-declarados-20261214T200609.363777Z.json"
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
HOSTS = {
    "registry.npmjs.org", "api.osv.dev", "api.github.com",
    "raw.githubusercontent.com", "nodejs.org",
    "spring.io", "docs.spring.io", "ubuntu.com", "www.oracle.com",
    "repo.maven.apache.org",
}
CVES = ["CVE-2026-59273", "CVE-2026-59329", "CVE-2026-59330",
        "CVE-2026-59331", "CVE-2026-59333"]
# Somente o npm efetivamente utilizado: nao e consulta de atualizacao/migracao.
NPM_VERSIONS = {
    "npm": "10.9.2",
}
DOCUMENTS = {
    "boot-support": "https://spring.io/projects/spring-boot#support",
    "security-support": "https://spring.io/projects/spring-security#support",
    "node-security": "https://nodejs.org/en/blog/vulnerability",
    "node-current-release": "https://nodejs.org/en/blog/release/v22.13.1",
    "jdk-ubuntu-package": "https://ubuntu.com/security/packages/noble/openjdk-21",
    "jdk-oracle-cpu": "https://www.oracle.com/security-alerts/cpuoct2026.html",
}


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def encoded(value):
    return json.dumps(value, sort_keys=True, ensure_ascii=False).encode("utf-8")


def digest(data):
    return hashlib.sha256(data).hexdigest()


def safe_url(url):
    parts = urllib.parse.urlsplit(url)
    if (parts.scheme != "https" or parts.hostname not in HOSTS
            or parts.username or parts.password or parts.port not in (None, 443)):
        raise ValueError("URL fora da allowlist publica")


class PublicRedirect(urllib.request.HTTPRedirectHandler):
    def redirect_request(self, req, fp, code, msg, headers, newurl):
        safe_url(newurl)
        return super().redirect_request(req, fp, code, msg, headers, newurl)


def validate(kind, data, expected):
    if kind == "npm":
        return (isinstance(data, dict) and data.get("name") == expected[0]
                and data.get("version") == expected[1] and bool(data.get("dist", {}).get("integrity")))
    if kind == "osv-batch":
        return (isinstance(data, dict) and isinstance(data.get("results"), list)
                and len(data["results"]) == expected
                and all(isinstance(x, dict) and not x.get("error")
                        and isinstance(x.get("vulns", []), list) for x in data["results"]))
    if kind == "osv-page":
        return isinstance(data, dict) and not data.get("error")
    if kind == "osv-detail":
        return isinstance(data, dict) and data.get("id") == expected
    if kind == "github":
        return isinstance(data, list) and all(isinstance(x, dict) and x.get("ghsa_id") for x in data)
    if kind == "node-index":
        return isinstance(data, list) and bool(data) and all("version" in x and "lts" in x for x in data)
    if kind == "npm-lock":
        return isinstance(data, dict) and isinstance(data.get("packages"), dict) and data.get("version") == "10.9.2"
    if kind == "ubuntu":
        return isinstance(data, dict) and isinstance(data.get("notices"), list) and isinstance(data.get("total_notices"), int)
    if kind == "pom":
        element = ET.fromstring(data)
        return element.tag == "{http://maven.apache.org/POM/4.0.0}project"
    # Sucesso no transporte nao certifica que um HTML dinamico contenha as faixas
    # afetadas/suporte. A revisao semantica permanece explicita na cobertura.
    return len(data) > 100 and (expected is None or expected.lower() in data.lower())


class Collector:
    def __init__(self, output, previous):
        self.output = output
        self.entries = []
        self.loaded = {}
        self.previous = {}
        if previous:
            # Uma rodada interrompida pode ter manifesto parcial. Reaproveitar tambem
            # sucessos anteriores, sem repetir os que faltam apenas no manifesto novo.
            history = sorted(p for p in previous.parent.glob("complementares-*")
                             if p.name <= previous.name and (p / "request-summary.json").is_file())
            if previous not in history:
                history.append(previous)
            for directory in history:
                for entry in load(directory / "request-summary.json"):
                    if entry.get("success") or entry["id"] not in self.previous:
                        self.previous[entry["id"]] = entry
        self.blocked = set()
        self.opener = urllib.request.build_opener(urllib.request.ProxyHandler({}), PublicRedirect())

    def checkpoint(self):
        # Apenas arquivo da execucao nova; nenhum checkpoint anterior e aberto para escrita.
        (self.output / "request-summary.json").write_bytes(encoded(self.entries))

    def fetch(self, url, kind, expected=None, body=None):
        safe_url(url)
        spec = {"url": url, "kind": kind, "expected": expected, "body": body}
        identity = digest(encoded(spec))
        if identity in self.loaded:
            return self.loaded[identity]
        self.loaded[identity] = None
        previous = self.previous.get(identity)
        entry = {"id": identity, **spec, "validPayload": False, "success": False}
        self.entries.append(entry)
        try:
            if previous and previous.get("success"):
                path = Path(previous["path"])
                raw = path.read_bytes()
                if digest(raw) != previous["sha256"]:
                    # Nao repetir silenciosamente consulta bem-sucedida com evidencia corrompida.
                    raise ValueError("Hash da evidencia anterior diverge; revisar integridade manualmente")
                data = self.decode(raw, kind)
                if not validate(kind, data, expected):
                    raise ValueError("Evidencia anterior invalida")
                entry.update({"success": True, "validPayload": True, "reused": True,
                              "path": str(path), "sha256": previous["sha256"],
                              "httpStatus": previous.get("httpStatus"),
                              "link": previous.get("link", "")})
                self.loaded[identity] = data
                return data
            host = urllib.parse.urlsplit(url).hostname
            if host in self.blocked:
                raise ValueError("Host indisponivel/limitado nesta execucao; repetir somente pendencias depois")
            headers = {"User-Agent": "bws-public-metadata-review/2.0", "Accept": "application/json"}
            if kind in ("text", "pom"):
                headers["Accept"] = "text/html, text/plain, application/xml"
            if body is not None:
                headers["Content-Type"] = "application/json"
            request = urllib.request.Request(url, data=encoded(body) if body is not None else None, headers=headers)
            with self.opener.open(request, timeout=35) as response:
                raw = response.read(40 * 1024 * 1024 + 1)
                entry.update({"httpStatus": response.status, "link": response.headers.get("Link", "")})
            if len(raw) > 40 * 1024 * 1024:
                raise ValueError("Resposta excede limite de 40 MiB")
            path = self.output / "responses" / (identity + ".response")
            with path.open("xb") as handle:
                handle.write(raw)
            entry.update({"path": str(path), "sha256": digest(raw)})
            data = self.decode(raw, kind)
            entry["validPayload"] = validate(kind, data, expected)
            entry["success"] = entry["httpStatus"] == 200 and entry["validPayload"]
            if not entry["success"]:
                raise ValueError("Payload nao atende ao formato esperado; HTTP 200 nao basta")
            self.loaded[identity] = data
            return data
        except urllib.error.HTTPError as error:
            entry.update({"httpStatus": error.code, "error": "HTTP " + str(error.code)})
            if error.code in (403, 429):
                self.blocked.add(urllib.parse.urlsplit(url).hostname)
        except urllib.error.URLError:
            entry["error"] = "Falha de conectividade/TLS; sem tentativa de contorno"
            self.blocked.add(urllib.parse.urlsplit(url).hostname)
        except (ValueError, OSError, ET.ParseError) as error:
            entry["error"] = type(error).__name__ + ": " + str(error)
            entry["success"] = False
        finally:
            self.checkpoint()
        return None

    @staticmethod
    def decode(raw, kind):
        value = raw.decode("utf-8")
        return value if kind in ("text", "pom") else json.loads(value)


def osv(collector, queries, label, coverage):
    if not queries:
        return
    body = {"queries": queries}
    result = collector.fetch("https://api.osv.dev/v1/querybatch", "osv-batch", len(queries), body)
    ids = set()
    pending = []
    if result is None:
        coverage[label] = {"queries": len(queries), "complete": False}
        return
    for query, item in zip(queries, result["results"]):
        ids.update(x["id"] for x in item.get("vulns", []) if x.get("id"))
        token = item.get("next_page_token")
        visited = set()
        while token and token not in visited and len(visited) < 100:
            visited.add(token)
            page = collector.fetch("https://api.osv.dev/v1/query", "osv-page", body={**query, "page_token": token})
            if page is None:
                break
            ids.update(x["id"] for x in page.get("vulns", []) if x.get("id"))
            token = page.get("next_page_token")
        if token:
            pending.append(query)
    details = []
    for identity in sorted(ids):
        if not re.fullmatch(r"[A-Za-z0-9_-]+", identity):
            pending.append({"invalidAdvisoryId": True})
            continue
        detail = collector.fetch("https://api.osv.dev/v1/vulns/" + identity, "osv-detail", identity)
        if detail is not None:
            details.append(identity)
    coverage[label] = {"queries": len(queries), "advisoryIds": sorted(ids),
                       "detailsReceived": details, "paginationPending": pending,
                       "complete": not pending and len(details) == len(ids)}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--executar", action="store_true")
    parser.add_argument("--retomar", type=Path, help="Diretorio de uma coleta COMPLEMENTAR anterior")
    args = parser.parse_args()
    integrity = load(MANUAL / "analise-cobertura-20261214T200609.363777Z.json")
    for relative, expected_hash in integrity["sourceFileHashes"].items():
        path = SOURCE / relative
        if digest(path.read_bytes()) != expected_hash:
            parser.error("Evidencia original divergente: " + relative)
    analysis = load(PLUGIN_INPUT)
    original = {tuple(x) for x in load(SOURCE / "public-coordinates.json")}
    coordinates = sorted(set(map(tuple, analysis["knownUnscannedBuildForVerifyAndInventory"])) - original)
    if len(coordinates) != 86 or any(not re.fullmatch(r"[A-Za-z0-9_.+-]+", v)
                                    for c in coordinates for v in c):
        parser.error("Lista publica de 86 coordenadas novas divergente; revisar antes de transmitir")
    if any(c[0].startswith("br.com.bossawebsolutions") for c in coordinates):
        parser.error("Coordenada privada recusada")
    if args.retomar:
        args.retomar = args.retomar.resolve()
        if args.retomar.parent != MANUAL.resolve() or not args.retomar.name.startswith("complementares-"):
            parser.error("Retomada deve apontar para complementares-* no diretorio manual deste bloco")
        load(args.retomar / "request-summary.json")
    else:
        # Evita repetir sucessos caso o responsavel rode o mesmo comando novamente.
        previous = sorted(p for p in MANUAL.glob("complementares-*")
                          if (p / "request-summary.json").is_file())
        args.retomar = previous[-1].resolve() if previous else None
    print("Plano: 86 coordenadas build OSV + POMs novos/pais; cinco CVEs Spring (fonte oficial e GitHub).")
    print("Baseline mantido: Angular 21; apenas npm 10.9.2 instalado, sem estudos de migracao.")
    print("Node index/security/release, npm 10.9.2 e bundle publico, JDK Ubuntu/CPU, suporte Spring.")
    print("Sucessos anteriores reaproveitados; sem npm/Maven, .env, credenciais ou codigo comercial.")
    if args.retomar:
        print("Reaproveitar sucessos de:", args.retomar)
    if not args.executar:
        print("PLANO SOMENTE: sem rede/escrita. Responsavel: --executar [--retomar DIRETORIO].")
        return
    stamp = datetime.datetime.now(datetime.timezone.utc).strftime("%Y%m%dT%H%M%S.%fZ")
    output = MANUAL / ("complementares-" + stamp)
    output.mkdir(exist_ok=False)
    (output / "responses").mkdir()
    collector = Collector(output, args.retomar)
    coverage = {"source": str(SOURCE), "originalQueriesNotRepeated": 116,
                "scope": "Seguranca do baseline Angular21 e backend; migracao adiada",
                "scriptSha256": digest(Path(__file__).read_bytes()),
                "resumedFrom": str(args.retomar) if args.retomar else None,
                "semanticReviewRequired": True,
                "mavenRealmFullyResolved": False,
                "note": "POMs/descritivos nao substituem realm mediado. HTML exige revisao de faixas e paginacao."}
    (output / "inputs.json").write_bytes(encoded({str(PLUGIN_INPUT): digest(PLUGIN_INPUT.read_bytes()),
                                                "newBuildCoordinates": coordinates}))
    osv(collector, [{"package": {"ecosystem": "Maven", "name": g + ":" + a}, "version": v}
                    for g, a, v in coordinates], "build86", coverage)
    for name, version in NPM_VERSIONS.items():
        url = "https://registry.npmjs.org/" + urllib.parse.quote(name, safe="") + "/" + version
        collector.fetch(url, "npm", [name, version])
    for cve in CVES:
        collector.fetch("https://spring.io/security/" + cve.lower(), "text", cve)
        url = "https://api.github.com/advisories?" + urllib.parse.urlencode({"cve_id": cve, "per_page": 100})
        page = 1
        while url and page <= 10:
            collector.fetch(url, "github")
            link = collector.entries[-1].get("link", "")
            match = re.search(r'<([^>]+)>;\s*rel="next"', link)
            url = match.group(1) if match else None
            page += 1
        if url:
            coverage.setdefault("githubPaginationPending", []).append(cve)
    for url in DOCUMENTS.values():
        collector.fetch(url, "text")
    node = collector.fetch("https://nodejs.org/dist/index.json", "node-index")
    if node:
        coverage["nodeCurrentVersion"] = "22.13.1"
        coverage["nodeCurrentVersionPublished"] = any(x["version"] == "v22.13.1" for x in node)
        coverage["nodeSelectionNote"] = "Sem piso de migracao ou upgrade automatico; correlacionar boletins ao patch instalado."
    npm_lock = collector.fetch("https://raw.githubusercontent.com/npm/cli/v10.9.2/package-lock.json", "npm-lock")
    npm_queries = [{"package": {"ecosystem": "npm", "name": "npm"}, "version": "10.9.2"}]
    npm_packages = set()
    if npm_lock:
        for path, item in npm_lock["packages"].items():
            if not path or item.get("dev") or "node_modules/" not in path:
                continue
            name = item.get("name") or path.rsplit("node_modules/", 1)[-1]
            version = item.get("version", "")
            if re.fullmatch(r"@?[a-z0-9_.-]+(?:/[a-z0-9_.-]+)?", name) and re.fullmatch(r"\d+\.\d+\.\d+(?:[-+][A-Za-z0-9_.-]+)?", version):
                npm_packages.add((name, version))
        npm_queries.extend({"package": {"ecosystem": "npm", "name": n}, "version": v}
                           for n, v in sorted(npm_packages))
    coverage["npmBundlePublicLockReceived"] = npm_lock is not None
    coverage["npmBundleLimitation"] = "Lock publico nao atesta o conteudo do binario instalado; dev do fornecedor excluido."
    for start in range(0, len(npm_queries), 500):
        osv(collector, npm_queries[start:start + 500], "npm-toolchain-" + str(start), coverage)
    osv(collector, [{"package": {"ecosystem": "Maven", "name": n}, "version": v} for n, v in
                    [("org.apache.maven:maven-core", "3.9.11"),
                     ("org.apache.maven:maven-embedder", "3.9.11"),
                     ("org.apache.maven.wrapper:maven-wrapper", "3.3.4")]], "maven-toolchain", coverage)
    coverage["wrapperApplicability"] = "Wrapper only-script; coordenada jar nao prova execucao desse jar."
    ubuntu = collector.fetch("https://ubuntu.com/security/notices.json?details=openjdk-21&release=noble&limit=100", "ubuntu")
    coverage["ubuntuPaginationPending"] = (None if ubuntu is None else ubuntu["total_notices"] > len(ubuntu["notices"]))
    # Apenas novos POMs e pais literais. Nao implementa um resolvedor Maven paralelo.
    old_poms = {}
    for path in (SOURCE / "plugin-poms").glob("*.pom"):
        old_poms[path.stem.replace("__", ":")] = path.read_text(encoding="utf-8")
    queue = list(coordinates)
    seen = set()
    unresolved = []
    while queue and len(seen) < 300:
        coord = queue.pop(0)
        if coord in seen:
            continue
        seen.add(coord)
        g, a, v = coord
        text = old_poms.get(":".join(coord))
        if text is None:
            url = "https://repo.maven.apache.org/maven2/" + g.replace(".", "/") + f"/{a}/{v}/{a}-{v}.pom"
            text = collector.fetch(url, "pom")
        if text is None:
            continue
        element = ET.fromstring(text)
        parent = element.find("m:parent", NS)
        if parent is not None:
            values = tuple(parent.findtext("m:" + k, "", NS) for k in ("groupId", "artifactId", "version"))
            if all(re.fullmatch(r"[A-Za-z0-9_.+-]+", x) for x in values):
                queue.append(values)
            else:
                unresolved.append({"coordinate": coord, "parent": values})
    coverage["pomParentPropertiesPending"] = unresolved
    coverage["pomQueuePending"] = queue
    coverage["requests"] = len(collector.entries)
    coverage["failedOrInvalid"] = [x["id"] for x in collector.entries if not x.get("success")]
    coverage["transportAndSchemaComplete"] = not coverage["failedOrInvalid"]
    coverage["securityAuditConcluded"] = False
    (output / "coverage.json").write_bytes(encoded(coverage))
    print("Resultados novos:", output)
    print("Requisicoes:", len(collector.entries), "Falhas/invalidos:", len(coverage["failedOrInvalid"]))
    print("Revisar achados/faixas/exposicao e cobertura do build; nao e homologacao automatica.")
    return 1 if coverage["failedOrInvalid"] else 0


if __name__ == "__main__":
    raise SystemExit(main())
