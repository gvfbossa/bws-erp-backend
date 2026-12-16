#!/usr/bin/env python3
"""Ambiente local descartável da homologação Stripe, sem provisionamento remoto."""

import argparse
from base64 import b64encode
import json
import os
from pathlib import Path
import re
import secrets
import shlex
import shutil
import signal
import socket
import ssl
import stat
import subprocess
import tempfile
import time
from urllib.error import URLError
from urllib.request import HTTPSHandler, ProxyHandler, build_opener


BACKEND = Path(__file__).resolve().parent
FRONTEND = (BACKEND / "../../frontend/bws-erp").resolve()
ORIGEM = "https://127.0.0.1:4303"
HARNESS = BACKEND / "HOMOLOGAR_POSTGRES_F041A.sh"
CAMPOS_STRIPE = {
    "BWSERP_STRIPE_CHAVE": r"(?:rk|sk)_test_[A-Za-z0-9]+",
    "BWSERP_STRIPE_SEGREDO_WEBHOOK": r"whsec_[A-Za-z0-9]+",
    "BWSERP_STRIPE_PRECO": r"price_[A-Za-z0-9]+",
    "BWSERP_STRIPE_CONFIGURACAO_PORTAL": r"bpc_[A-Za-z0-9]+",
}
SONDA_BANCO = (
    "SELECT current_setting('server_version_num')::int / 10000, "
    "current_setting('bwserp.it_run_id'), current_database(), current_user, "
    "(SELECT count(*) FROM pg_class c JOIN pg_namespace n ON n.oid=c.relnamespace "
    "WHERE n.nspname='public' AND c.relkind IN ('r','p'))"
)


class Falha(RuntimeError):
    pass


def carregar_stripe(arquivo):
    pasta = arquivo.parent.resolve()
    mensagem = "Use stripe.properties em diretório privado fora dos dois repositórios."
    if arquivo.name != "stripe.properties" or any(
        pasta.is_relative_to(r) for r in (BACKEND, FRONTEND)
    ):
        raise Falha(mensagem)
    try:
        pasta_fd = os.open(pasta, os.O_RDONLY | os.O_DIRECTORY)
        try:
            info = os.fstat(pasta_fd)
            if info.st_uid != os.getuid() or stat.S_IMODE(info.st_mode) != 0o700:
                raise Falha(mensagem)
            fd = os.open(
                arquivo.name,
                os.O_RDONLY | os.O_NOFOLLOW | os.O_NONBLOCK,
                dir_fd=pasta_fd,
            )
            with os.fdopen(fd, "rb") as conteudo:
                info = os.fstat(conteudo.fileno())
                if (
                    not stat.S_ISREG(info.st_mode)
                    or info.st_uid != os.getuid()
                    or stat.S_IMODE(info.st_mode) != 0o600
                    or info.st_nlink != 1
                ):
                    raise Falha(mensagem)
                linhas = conteudo.read(4097).decode("ascii").splitlines()
                if info.st_size > 4096:
                    raise Falha(mensagem)
        finally:
            os.close(pasta_fd)
    except (OSError, UnicodeError):
        raise Falha(mensagem) from None

    valores = {}
    for linha in linhas:
        if not linha or linha.startswith("#"):
            continue
        nome, _, valor = linha.partition("=")
        if (
            nome in valores
            or nome not in CAMPOS_STRIPE
            or not re.fullmatch(CAMPOS_STRIPE[nome], valor)
        ):
            raise Falha("Configuração Stripe de teste inválida.")
        valores[nome] = valor
    if valores.keys() != CAMPOS_STRIPE.keys():
        raise Falha("Configuração Stripe de teste incompleta.")
    return valores


def executar(etapa, comando, env, *, cwd=BACKEND, capturar=False, exibir=False, timeout=None):
    try:
        resultado = subprocess.run(
            comando,
            cwd=cwd,
            env=env,
            stdin=subprocess.DEVNULL,
            stderr=None if exibir else subprocess.DEVNULL,
            stdout=(subprocess.PIPE if capturar else (None if exibir else subprocess.DEVNULL)),
            text=True,
            timeout=timeout,
            start_new_session=True,
        )
    except (OSError, subprocess.TimeoutExpired):
        raise Falha(f"{etapa} indisponível ou fora do prazo.") from None
    if resultado.returncode != 0:
        raise Falha(f"{etapa} falhou (código {resultado.returncode}).")
    return resultado.stdout.strip() if capturar else None


def verificar_banco(propriedades, env):
    dados = dict(linha.split("=", 1) for linha in propriedades.read_text().splitlines())
    identificador, porta, senha = dados["run.id"], dados["port"], dados["password"]
    if (
        not re.fullmatch(r"[0-9a-f]{32}", identificador)
        or not re.fullmatch(r"[0-9]{4,5}", porta)
        or not 1024 <= int(porta) <= 65535
        or porta in ("5432", "5433")
        or not re.fullmatch(r"[A-Za-z0-9_-]{30,}", senha)
    ):
        raise Falha("Conexão sintética inválida.")
    banco = f"bwserp_f041a_it_{identificador}"
    usuario = "bwserp_f041a_it"
    psql = [
        "psql",
        "-Xw",
        "-h",
        "127.0.0.1",
        "-p",
        porta,
        "-U",
        usuario,
        "-d",
        banco,
        "-Atqc",
    ]
    db_env = env | {"PGPASSWORD": senha, "PGCONNECT_TIMEOUT": "3"}
    resultado = executar(
        "Identificação do PostgreSQL",
        [*psql, SONDA_BANCO],
        db_env,
        capturar=True,
        timeout=5,
    )
    if resultado != f"17|{identificador}|{banco}|{usuario}|0":
        raise Falha("Identidade do PostgreSQL 17 vazio não confirmada.")
    return (
        psql,
        db_env,
        {
            "BWSERP_DB_URL": f"jdbc:postgresql://127.0.0.1:{porta}/{banco}",
            "BWSERP_DB_USERNAME": usuario,
            "BWSERP_DB_PASSWORD": senha,
        },
    )


def iniciar(etapa, comando, env, cwd):
    try:
        return subprocess.Popen(
            comando,
            cwd=cwd,
            env=env,
            stdin=subprocess.DEVNULL,
            stdout=subprocess.DEVNULL,
            stderr=subprocess.DEVNULL,
            start_new_session=True,
        )
    except OSError:
        raise Falha(f"Não foi possível iniciar {etapa}.") from None


def encerrar(processo):
    if processo.poll() is None:
        processo.terminate()
        try:
            processo.wait(timeout=10)
        except subprocess.TimeoutExpired:
            processo.kill()
            processo.wait()


def aguardar(etapa, condicao, processos, continuar):
    limite = time.monotonic() + 60
    while time.monotonic() < limite:
        continuar()
        if any(processo.poll() is not None for processo in processos):
            raise Falha("Backend ou preview encerrou antes da prontidão.")
        if condicao():
            return
        time.sleep(0.5)
    raise Falha(f"{etapa} não confirmou prontidão no prazo.")


def http_ok(cliente, url, *, html=False, csrf=False):
    try:
        with cliente.open(url, timeout=2) as resposta:
            if html:
                return (
                    resposta.headers.get_content_type() == "text/html"
                    and b"<app-root" in resposta.read()
                )
            if csrf:
                cookies = resposta.headers.get_all("Set-Cookie", [])
                return any(
                    c.startswith("__Host-bwserp-csrf=") and "; Secure" in c and "; HttpOnly" in c
                    for c in cookies
                )
            return json.load(resposta).get("status") == "UP"
    except (URLError, OSError, ValueError):
        return False


def servir(modo, stripe, execucao, runtime, env, continuar):
    psql, db_env, db = verificar_banco(execucao / "active/connection.properties", env)
    with socket.socket() as porta_livre:
        porta_livre.bind(("127.0.0.1", 0))
        porta = porta_livre.getsockname()[1]
    api = f"http://127.0.0.1:{porta}"
    certificado = runtime / "frontend.crt"
    chave = runtime / "frontend.key"
    executar(
        "Certificado HTTPS local",
        [
            "openssl",
            "req",
            "-x509",
            "-newkey",
            "rsa:2048",
            "-nodes",
            "-days",
            "180",
            "-subj",
            "/CN=127.0.0.1",
            "-addext",
            "subjectAltName=IP:127.0.0.1",
            "-addext",
            "basicConstraints=critical,CA:FALSE",
            "-keyout",
            chave,
            "-out",
            certificado,
        ],
        env,
        timeout=10,
    )
    backend_env = (
        env
        | db
        | stripe
        | {
            "SERVER_ADDRESS": "127.0.0.1",
            "SERVER_PORT": str(porta),
            "BWSERP_JWT_SECRET": b64encode(secrets.token_bytes(48)).decode("ascii"),
            "BWSERP_CORS_ORIGINS": ORIGEM,
            "BWSERP_AUTH_COOKIE_SECURE": "true",
            "BWSERP_EMPRESA_NOME": "Empresa sintética interna 05.6",
            "BWSERP_STRIPE_HABILITADO": "true" if stripe else "false",
            "BWSERP_STRIPE_AMBIENTE": "teste",
            "BWSERP_STRIPE_URL_SUCESSO": ORIGEM + "/assinatura/retorno/sucesso",
            "BWSERP_STRIPE_URL_CANCELAMENTO": ORIGEM + "/assinatura/retorno/cancelamento",
            "BWSERP_STRIPE_URL_PORTAL": ORIGEM + "/minha-assinatura",
        }
    )
    contas = {}
    for papel in ("admin", "super_admin_1", "super_admin_2"):
        email = f"{papel.replace('_', '-')}-056@example.invalid"
        senha = "Aa1!" + secrets.token_urlsafe(32)
        prefixo = f"BWSERP_{papel.upper()}"
        backend_env |= {
            f"{prefixo}_NOME": f"Operador sintético {papel}",
            f"{prefixo}_EMAIL": email,
            f"{prefixo}_SENHA": senha,
        }
        contas[papel] = {"email": email, "senha": senha}
    arquivo_contas = runtime / "contas-sinteticas.json"
    arquivo_contas.write_text(json.dumps(contas, indent=4) + "\n")

    jar = execucao / "build/target/bwserp-backend-0.1.0-SNAPSHOT.jar"
    backend = iniciar("backend", ["java", "-jar", jar], backend_env, runtime)
    try:
        cliente = build_opener(ProxyHandler({}))
        aguardar(
            "Health do backend",
            lambda: http_ok(cliente, api + "/actuator/health"),
            [backend],
            continuar,
        )
        consulta = (
            "SELECT count(*) FILTER (WHERE perfil='ADMIN'), "
            "count(*) FILTER (WHERE perfil='SUPER_ADMIN') FROM usuario WHERE ativo"
        )
        aguardar(
            "Bootstrap",
            lambda: executar("Bootstrap", [*psql, consulta], db_env, capturar=True, timeout=5)
            == "1|2",
            [backend],
            continuar,
        )
        front_env = env | {
            "BWS_API_TARGET": api,
            "BWS_PREVIEW_TLS_CERT": str(certificado),
            "BWS_PREVIEW_TLS_KEY": str(chave),
        }
        preview = iniciar(
            "preview",
            ["node", "scripts/preview.mjs", "--integration", "--tls"],
            front_env,
            runtime / "frontend",
        )
        try:
            tls = ssl.create_default_context(cafile=str(certificado))
            cliente = build_opener(ProxyHandler({}), HTTPSHandler(context=tls))
            for rota in (
                "/assinatura/retorno/sucesso",
                "/assinatura/retorno/cancelamento",
                "/minha-assinatura",
            ):
                aguardar(
                    "Retorno HTTPS do Angular",
                    lambda: http_ok(cliente, ORIGEM + rota, html=True),
                    [backend, preview],
                    continuar,
                )
            # A origem explícita exerce a allowlist e o proxy de mesma origem.
            cliente.addheaders.append(("Origin", ORIGEM))
            aguardar(
                "Cookie antiforgery seguro",
                lambda: http_ok(cliente, ORIGEM + "/api/v1/auth/csrf", csrf=True),
                [backend, preview],
                continuar,
            )
            print(
                "PostgreSQL 17, bootstrap, retornos HTTPS e cookie seguro verificados.",
                flush=True,
            )
            if modo != "verificar":
                print(
                    f"Frontend: {ORIGEM}\nAPI: {api}\nCertificado: {certificado}\n"
                    f"Contas sintéticas (0600): {arquivo_contas}\nCtrl+C encerra a sessão.",
                    flush=True,
                )
                while backend.poll() is None and preview.poll() is None:
                    continuar()
                    time.sleep(0.5)
                raise Falha("Backend ou preview encerrou durante a sessão.")
        finally:
            encerrar(preview)
    finally:
        encerrar(backend)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("modo", choices=("verificar", "local", "sandbox-autorizado"))
    parser.add_argument("configuracao", type=Path, nargs="?")
    args = parser.parse_args()
    if (args.modo == "sandbox-autorizado") != (args.configuracao is not None):
        parser.error("Informe stripe.properties apenas com sandbox-autorizado, após aprovação.")
    os.umask(0o077)
    stripe = carregar_stripe(args.configuracao) if args.configuracao else {}
    sinal = None

    def receber_sinal(numero, _frame):
        nonlocal sinal
        sinal = numero

    def continuar():
        if sinal is not None:
            raise SystemExit(128 + sinal)

    signal.signal(signal.SIGINT, receber_sinal)
    signal.signal(signal.SIGTERM, receber_sinal)
    env = {"PATH": os.environ["PATH"], "HOME": str(Path.home()), "LANG": "C.UTF-8"}
    docker_env = env | {"DOCKER_HOST": "unix:///var/run/docker.sock"}
    with tempfile.TemporaryDirectory(prefix="bwserp-f056-docker-") as docker_config:
        docker_env["DOCKER_CONFIG"] = docker_config
        executar(
            "Inspeção da imagem local postgres:17.12 via Docker",
            [
                "docker",
                "image",
                "inspect",
                "postgres:17.12",
                "--format",
                "{{.Id}}",
            ],
            docker_env,
            timeout=10,
        )
        with socket.socket() as porta_preview:
            porta_preview.bind(("127.0.0.1", 4303))
        continuar()
        pai = BACKEND / "target/f056-external"
        pai.mkdir(parents=True, exist_ok=True)
        execucao = pai / f"run.{secrets.token_hex(4)}"
        execucao.mkdir(mode=0o700)
        try:
            (execucao / "settings.xml").write_text(
                '<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"/>\n'
            )
            executar(
                "Empacotamento Maven offline",
                ["bash", HARNESS, "package", execucao],
                env,
                exibir=True,
            )
            continuar()
            with tempfile.TemporaryDirectory(prefix="local.", dir=execucao) as temporario:
                runtime = Path(temporario)
                app = runtime / "frontend"
                app.mkdir()
                arquivos = (
                    "angular.json",
                    "package.json",
                    "tsconfig.json",
                    "tsconfig.app.json",
                    ".postcssrc.json",
                )
                for arquivo in arquivos:
                    shutil.copyfile(FRONTEND / arquivo, app / arquivo)
                for diretorio in ("src", "public"):
                    shutil.copytree(FRONTEND / diretorio, app / diretorio)
                (app / "scripts").mkdir()
                shutil.copyfile(FRONTEND / "scripts/preview.mjs", app / "scripts/preview.mjs")
                (app / "node_modules").symlink_to(
                    FRONTEND / "node_modules", target_is_directory=True
                )
                local_env = env | {"HOME": str(runtime), "NG_CLI_ANALYTICS": "false"}
                executar(
                    "Build Angular com dependências locais",
                    ["node", "node_modules/@angular/cli/bin/ng.js", "build"],
                    local_env,
                    cwd=app,
                    exibir=True,
                )
                continuar()
                executar(
                    "Inicialização do PostgreSQL 17 descartável",
                    ["bash", HARNESS, "start", execucao],
                    docker_env,
                )
                continuar()
                servir(args.modo, stripe, execucao, runtime, local_env, continuar)
        finally:
            ativo = execucao / "active"
            if ativo.is_dir():
                try:
                    executar(
                        "Remoção do PostgreSQL descartável",
                        ["bash", HARNESS, "stop", execucao],
                        docker_env,
                    )
                except Falha:
                    for nome in (
                        "connection.properties",
                        "connection.pending",
                        "docker.env",
                    ):
                        (ativo / nome).unlink(missing_ok=True)
                    comando = shlex.join(
                        [
                            "env",
                            "-u",
                            "DOCKER_CONTEXT",
                            "DOCKER_HOST=unix:///var/run/docker.sock",
                            "bash",
                            str(HARNESS),
                            "stop",
                            str(execucao),
                        ]
                    )
                    raise Falha(f"Limpeza pendente. No Docker local, execute: {comando}") from None
                print("PostgreSQL descartado. Nenhum volume removido.", flush=True)
            shutil.rmtree(execucao)


if __name__ == "__main__":
    try:
        main()
    except (Falha, OSError, KeyError, ValueError) as erro:
        mensagem = (
            str(erro)
            if isinstance(erro, Falha)
            else "Falha local de arquivo, porta ou configuração."
        )
        raise SystemExit(mensagem) from None
