#!/usr/bin/env python3
"""Consultas públicas de metadados; executar manualmente fora do sandbox.

Sem --executar, apenas mostra o plano e não acessa rede nem escreve arquivos.
Não executa Maven/npm, instala pacotes, baixa JAR/tarball ou altera manifests.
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
FRONTEND = ROOT.parent.parent / "frontend" / "bws-erp"
MANUAL = ROOT / "target/validation/bloco-04-05a/manual"
NS = {"m": "http://maven.apache.org/POM/4.0.0"}
NPM_PACKAGES = [
    "@angular/cli", "@angular/build", "angular-eslint",
    "@angular-eslint/builder", "@angular-eslint/schematics",
    "pacote", "npm-packlist", "ignore-walk", "sigstore", "@sigstore/tuf",
    "tuf-js", "@tufjs/models", "tar", "glob", "minimatch", "beasties",
    "css-select", "css-what", "node-gyp", "cacache", "@npmcli/package-json",
    "@angular/core", "@angular/compiler-cli", "@angular/material", "@angular/cdk",
    "typescript", "eslint", "typescript-eslint", "@babel/core", "rolldown", "gensync",
]
DOCUMENTS = {
    "angular-versions.html": "https://angular.dev/reference/versions",
    "angular-releases.html": "https://angular.dev/reference/releases",
    "boot-generations.json": "https://api.spring.io/projects/spring-boot/generations",
    "boot-system-requirements.html": "https://docs.spring.io/spring-boot/4.2/system-requirements.html",
    "springdoc.html": "https://springdoc.org/",
    "spring-security-advisories.html": "https://spring.io/security",
    "node-releases.html": "https://nodejs.org/en/about/previous-releases",
    "ubuntu-openjdk-notices.html": "https://ubuntu.com/security/notices?package=openjdk-21",
    "maven-security.html": "https://maven.apache.org/security.html",
}


def load(path):
    return json.loads(path.read_text(encoding="utf-8"))


def coordinate(element, default_group=None):
    return (
        element.findtext("m:groupId", default_group, NS),
        element.findtext("m:artifactId", namespaces=NS),
        element.findtext("m:version", namespaces=NS),
    )


def npm_summary(document, installed):
    versions = document["versions"]
    stable = sorted(
        (v for v in versions if re.fullmatch(r"\d+\.\d+\.\d+", v)),
        key=lambda v: tuple(map(int, v.split("."))),
    )
    selected = set(installed) | set(document.get("dist-tags", {}).values())
    for current in installed:
        major = int(current.split(".")[0])
        for candidate_major in {major - 1, major, major + 1}:
            selected.update(v for v in stable if int(v.split(".")[0]) == candidate_major)
    fields = ["version", "engines", "peerDependencies", "peerDependenciesMeta",
              "dependencies", "optionalDependencies", "deprecated", "scripts"]
    return {
        "name": document["name"], "dist-tags": document.get("dist-tags", {}),
        "repository": document.get("repository"), "homepage": document.get("homepage"),
        "availableStableVersions": stable,
        "selectedVersions": {
            v: {key: versions[v][key] for key in fields if key in versions[v]}
            for v in sorted(selected) if v in versions
        },
        "note": "Metadados apenas. Versao publicada ou tag latest nao implica correcao/compatibilidade.",
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--executar", action="store_true", help="Executar no terminal normal do responsavel")
    args = parser.parse_args()
    inputs = [
        MANUAL / "effective-pom.xml",
        ROOT / "target/validation/bloco-04-05a/inventory-before.json",
        FRONTEND / "artifacts/bloco-04-05a/manual/npm-audit.json",
        FRONTEND / "artifacts/bloco-04-05a/manual/npm-audit-runtime.json",
        FRONTEND / "package-lock.json",
    ]
    for path in inputs:
        if not path.is_file():
            parser.error(f"Evidencia necessaria ausente: {path}")
    effective = ET.parse(inputs[0]).getroot()
    if coordinate(effective) != ("br.com.bossawebsolutions", "bwserp-backend", "0.1.0-SNAPSHOT"):
        parser.error("POM efetivo nao corresponde ao produto esperado")
    inventory = load(inputs[1])
    audit = load(inputs[2])
    if audit.get("error") or not isinstance(audit.get("vulnerabilities"), dict):
        parser.error("Auditoria manual invalida")
    lock = load(inputs[4])["packages"]
    packages = {(d["groupId"], d["artifactId"], d["version"]) for d in inventory["dependencies"]}
    plugins = {
        coordinate(p, "org.apache.maven.plugins")
        for p in effective.findall("m:build/m:plugins/m:plugin", NS)
    }
    processors = {
        coordinate(p) for p in effective.findall(".//m:annotationProcessorPaths/m:path", NS)
    }
    packages |= plugins | processors | {
        ("org.apache.maven.plugins", "maven-dependency-plugin", "3.11.0"),
        ("org.apache.maven.plugins", "maven-help-plugin", "3.5.2"),
        ("org.springframework.boot", "spring-boot-starter-parent", "4.2.0"),
        ("org.springframework.boot", "spring-boot-dependencies", "4.2.0"),
    }
    if any(not all(c) or any("${" in value for value in c)
           or c[0].startswith("br.com.bossawebsolutions") for c in packages):
        parser.error("Coordenada ausente, nao resolvida ou privada; nada sera transmitido")
    advisory_ids = sorted({
        a["url"].rsplit("/", 1)[-1]
        for value in audit["vulnerabilities"].values()
        for a in value["via"] if isinstance(a, dict)
    })
    if any(not re.fullmatch(r"GHSA-[a-z0-9]{4}-[a-z0-9]{4}-[a-z0-9]{4}", a) for a in advisory_ids):
        parser.error("Identificador advisory inesperado")
    print(f"Plano: {len(NPM_PACKAGES)} metadados npm; {len(packages)} coordenadas publicas OSV;")
    print(f"{len(advisory_ids)} advisories npm detalhados no GitHub; segunda consulta Maven;")
    print("POMs de plugins/processadores e seus pais; metadados Maven pertinentes; matrizes oficiais.")
    print("Nenhum .env, credencial, codigo-fonte ou dado comercial sera lido/enviado.")
    if not args.executar:
        print("Somente plano. Para executar manualmente fora do sandbox: adicionar --executar.")
        return

    stamp = datetime.datetime.now(datetime.timezone.utc).strftime("%Y%m%dT%H%M%S.%fZ")
    output = MANUAL / f"consultas-{stamp}"
    output.mkdir(parents=True, exist_ok=False)
    requests = []
    blocked = set()
    # HTTPS direto, sem .netrc, .npmrc, cookies ou credenciais de proxy do ambiente.
    opener = urllib.request.build_opener(urllib.request.ProxyHandler({}))

    def save(name, value):
        path = output / name
        path.parent.mkdir(parents=True, exist_ok=True)
        with path.open("x", encoding="utf-8") as handle:
            json.dump(value, handle, ensure_ascii=False, indent=2)
            handle.write("\n")

    def fetch(url, name, body=None, kind="json", transform=None, accept=None):
        host = urllib.parse.urlsplit(url).hostname
        entry = {"url": url, "method": "POST" if body is not None else "GET", "file": name}
        requests.append(entry)
        if host in blocked:
            entry["error"] = "Host indisponivel/limitado em chamada anterior; sem retry automatico"
            return None
        try:
            headers = {"User-Agent": "dependency-metadata-review/1.0", "Accept": accept or "application/json"}
            data = None
            if body is not None:
                headers["Content-Type"] = "application/json"
                data = json.dumps(body).encode("utf-8")
            request = urllib.request.Request(url, data=data, headers=headers)
            with opener.open(request, timeout=30) as response:
                entry["httpStatus"] = response.status
                entry["paginationPending"] = 'rel="next"' in response.headers.get("Link", "")
                raw = response.read(32 * 1024 * 1024 + 1)
            if len(raw) > 32 * 1024 * 1024:
                raise ValueError("Resposta excedeu 32MiB; coleta incompleta")
            if kind == "json":
                result = json.loads(raw)
                save(name, transform(result) if transform else result)
            else:
                if kind == "xml":
                    ET.fromstring(raw)
                path = output / name
                path.parent.mkdir(parents=True, exist_ok=True)
                with path.open("xb") as handle:
                    handle.write(raw)
                result = raw
            entry["validPayload"] = True
            return result
        except (OSError, ValueError, KeyError, TypeError, ET.ParseError, urllib.error.URLError) as error:
            entry.update(error=type(error).__name__, detail=str(error), validPayload=False)
            if isinstance(error, urllib.error.HTTPError):
                entry["httpStatus"] = error.code
                if error.code in {403, 429}:
                    blocked.add(host)
            elif isinstance(error, OSError):
                blocked.add(host)
            save(name + ".error.json", entry)
            return None

    save("inputs.json", {str(p.relative_to(ROOT)) if p.is_relative_to(ROOT) else str(p):
                         hashlib.sha256(p.read_bytes()).hexdigest() for p in inputs})
    save("public-coordinates.json", [list(c) for c in sorted(packages)])
    for name in NPM_PACKAGES:
        installed = {v["version"] for path, v in lock.items() if path.endswith("node_modules/" + name)}
        fetch("https://registry.npmjs.org/" + urllib.parse.quote(name, safe=""),
              "npm/" + name.replace("/", "__") + ".json",
              transform=lambda d, versions=installed: npm_summary(d, versions),
              accept="application/vnd.npm.install-v1+json")

    queries = [{"package": {"ecosystem": "Maven", "name": f"{g}:{a}"}, "version": v}
               for g, a, v in sorted(packages)]
    osv = fetch("https://api.osv.dev/v1/querybatch", "osv-batch.json", {"queries": queries})
    osv_complete = (
        isinstance(osv, dict) and len(osv.get("results", [])) == len(queries)
        and all(isinstance(r, dict) and not r.get("error") and not r.get("next_page_token")
                for r in osv["results"])
    )
    save("osv-validation.json", {
        "complete": osv_complete,
        "note": "Consulta incompleta ou paginada nao significa zero advisories",
    })
    needed_metadata = {"org.springframework.boot:spring-boot-starter-parent",
                       "org.springframework.boot:spring-boot-dependencies",
                       "org.springdoc:springdoc-openapi-starter-webmvc-ui"}
    if osv_complete:
        ids = sorted({v["id"] for r in osv["results"] for v in r.get("vulns", [])})
        for advisory in ids:
            details = fetch("https://api.osv.dev/v1/vulns/" + urllib.parse.quote(advisory, safe=""),
                            "osv-details/" + urllib.parse.quote(advisory, safe="") + ".json")
            if details:
                for affected in details.get("affected", []):
                    package = affected.get("package", {})
                    if package.get("ecosystem") == "Maven":
                        needed_metadata.add(package["name"])
    for advisory in advisory_ids:
        fetch("https://api.github.com/advisories/" + advisory, "github-npm/" + advisory + ".json")
    priority = {"org.springframework:spring-core", "org.springframework.security:spring-security-core",
                "org.hibernate.orm:hibernate-core", "tools.jackson.core:jackson-databind",
                "org.flywaydb:flyway-core", "org.postgresql:postgresql",
                "org.apache.tomcat.embed:tomcat-embed-core", "com.nimbusds:nimbus-jose-jwt",
                "ch.qos.logback:logback-core", "org.springdoc:springdoc-openapi-starter-webmvc-ui",
                "org.mapstruct:mapstruct-processor", "org.testcontainers:testcontainers"}
    for g, a, version in sorted(packages):
        if f"{g}:{a}" in priority:
            query = urllib.parse.urlencode({"ecosystem": "maven", "affects": f"{g}:{a}@{version}",
                                           "type": "reviewed", "per_page": 100})
            fetch("https://api.github.com/advisories?" + query, f"github-maven/{g}__{a}.json")

    for package in sorted(needed_metadata):
        if package not in {f"{g}:{a}" for g, a, _ in packages}:
            continue
        g, a = package.split(":", 1)
        fetch(f"https://repo.maven.apache.org/maven2/{g.replace('.', '/')}/{a}/maven-metadata.xml",
              f"maven-metadata/{g}__{a}.xml", kind="xml")
    seen = set()

    def pom(c, depth=0):
        if c in seen or depth > 12 or not all(c) or any("${" in x for x in c):
            return
        seen.add(c)
        g, a, v = c
        raw = fetch(f"https://repo.maven.apache.org/maven2/{g.replace('.', '/')}/{a}/{v}/{a}-{v}.pom",
                    f"plugin-poms/{g}__{a}__{v}.pom", kind="xml")
        if raw:
            parent = ET.fromstring(raw).find("m:parent", NS)
            if parent is not None:
                pom(coordinate(parent), depth + 1)

    for c in sorted(plugins | processors | {
        ("org.apache.maven.plugins", "maven-dependency-plugin", "3.11.0"),
        ("org.apache.maven.plugins", "maven-help-plugin", "3.5.2"),
    }):
        pom(c)
    for name, url in DOCUMENTS.items():
        fetch(url, "compatibilidade/" + name, kind="json" if name.endswith(".json") else "html",
              accept="application/json" if name.endswith(".json") else "text/html")
    save("request-summary.json", requests)
    incomplete = not osv_complete or any(
        not x.get("validPayload") or x.get("paginationPending") for x in requests
    )
    save("summary.json", {"requests": len(requests), "incomplete": incomplete,
                          "note": "Coleta de metadados, nao homologacao. POMs de plugins nao sao arvore transitiva resolvida."})
    print(f"Resultados: {output}")
    print("Coleta incompleta; revisar request-summary.json." if incomplete else "Consultas concluidas; aguardam analise tecnica.")
    if incomplete:
        raise SystemExit(1)


if __name__ == "__main__":
    main()
