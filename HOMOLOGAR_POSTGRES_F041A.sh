#!/bin/bash
# Banco descartável dos gates PostgreSQL do backend. Sem downloads ou volumes.
set +x
set -euo pipefail
umask 077
project=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")" && pwd)
state="$project/target/f041a-external/active"
label='br.com.bossawebsolutions.bwserp.it'
fail() { printf '%s\n' "$1" >&2; exit 1; }

testes=PostgresSessionIT
build="$project/target/f041a-build"
settings="$project/target/f041a-checks/settings.xml"
run_dir="${2:-}"
if [[ -n "$run_dir" ]]; then
    run_parent=$(dirname -- "$run_dir")
    [[ "$(basename -- "$run_dir")" =~ ^run[.][A-Za-z0-9]{8}$ &&
        -d "$run_dir" && ! -L "$run_dir" ]] || fail 'Diretório de homologação inválido.'
    case "$run_parent" in
        "$project/target/f042a-external")
            testes=PostgresMultiempresaIT,PostgresFlywayIT,PostgresBootstrapIT,PostgresConstraintsIT,PostgresJpaPersistenceIT,PostgresRollbackAndFinancialIT,PostgresConcurrencyIT,PostgresQueryMeasurementIT,PostgresSessionIT
            ;;
        "$project/target/f044a-external")
            testes=PostgresContasPublicasIT,PostgresFlywayIT,PostgresSessionIT,PostgresMultiempresaIT,PostgresBootstrapIT
            ;;
        "$project/target/f051-external")
            testes=PostgresAssinaturasIT,PostgresFlywayIT,PostgresContasPublicasIT,PostgresMultiempresaIT
            ;;
        "$project/target/f052-external")
            testes=PostgresStripeIT,PostgresAssinaturasIT,PostgresFlywayIT,PostgresContasPublicasIT,PostgresMultiempresaIT
            ;;
        "$project/target/f056-cycle-external")
            testes=PostgresCicloStripeF056IT,PostgresStripeIT,PostgresAssinaturasIT
            unset DOCKER_CONTEXT
            export DOCKER_HOST=unix:///var/run/docker.sock DOCKER_CONFIG="$run_dir/docker-config"
            ;;
        "$project/target/f055-external"|"$project/target/f056-external")
            testes=
            ;;
        *) fail 'Diretório de homologação inválido.' ;;
    esac
    state="$run_dir/active"
    build="$run_dir/build"
    settings="$run_dir/settings.xml"
fi

case "${1:-}" in
    ciclo-stripe-f056)
        [[ $# == 1 ]] || fail 'Uso: bash HOMOLOGAR_POSTGRES_F041A.sh ciclo-stripe-f056'
        run_parent="$project/target/f056-cycle-external"
        mkdir -p "$run_parent"
        run_dir=$(mktemp -d "$run_parent/run.XXXXXXXX")
        unset DOCKER_CONTEXT
        export DOCKER_HOST=unix:///var/run/docker.sock DOCKER_CONFIG="$run_dir/docker-config"
        encerrar_ciclo_f056() {
            local resultado=$?
            trap - EXIT
            if [[ -d "$run_dir/active" ]]; then
                if ! bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" stop "$run_dir" >/dev/null 2>&1; then
                    for file in connection.properties connection.pending docker.env; do
                        rm -f -- "$run_dir/active/$file"
                    done
                    if [[ -d "$run_dir/build" ]]; then
                        find "$run_dir/build" -depth -delete
                    fi
                    find "$run_dir" -maxdepth 1 -type f -name 'diagnostico-*.txt' -delete
                    fail "Limpeza pendente. No Docker local execute: bash HOMOLOGAR_POSTGRES_F041A.sh stop '$run_dir'"
                fi
                printf '%s\n' 'PostgreSQL descartado. Nenhum volume removido.'
            fi
            find "$run_dir" -depth -delete
            exit "$resultado"
        }
        trap encerrar_ciclo_f056 EXIT
        trap 'exit 130' INT
        trap 'exit 143' TERM
        mkdir "$DOCKER_CONFIG"
        docker image inspect postgres:17.12 --format '{{.Id}}' >/dev/null 2>&1 \
            || fail 'Docker local ou imagem descartável postgres:17.12 indisponível.'
        printf '%s\n' '<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"/>' > "$run_dir/settings.xml"
        bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" start "$run_dir" >/dev/null 2>&1 \
            || fail 'PostgreSQL descartável 05.6 não ficou pronto.'
        printf '%s\n' 'Executando PostgreSQL 17 com provedor simulado no gate opt-in 05.6.'
        status=0
        bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" test "$run_dir" >/dev/null 2>&1 || status=$?
        python3 - "$run_dir/build/target/surefire-reports" "$status" <<'PYF056'
from pathlib import Path
import sys
import xml.etree.ElementTree as xml

reports = Path(sys.argv[1])
failed = sys.argv[2] != '0'
for suite in ('PostgresCicloStripeF056IT', 'PostgresStripeIT', 'PostgresAssinaturasIT'):
    try:
        report = reports / f'TEST-br.com.bossawebsolutions.bwserp.integration.{suite}.xml'
        data = xml.parse(report).getroot().attrib
        total, failures, errors, skipped = (int(data[key]) for key in ('tests', 'failures', 'errors', 'skipped'))
        if min(total, failures, errors, skipped) < 0:
            raise ValueError()
    except (OSError, xml.ParseError, KeyError, ValueError):
        print(f'{suite}: resultado indisponível.')
        failed = True
        continue
    print(f'{suite}: {total} testes, {failures} falhas, {errors} erros, {skipped} ignorados.')
    failed |= total == 0 or bool(failures or errors or skipped)
raise SystemExit(failed)
PYF056
        ;;
    integrada)
        [[ $# == 1 ]] || fail 'Uso: bash HOMOLOGAR_POSTGRES_F041A.sh integrada'
        frontend=$(realpath "$project/../../frontend/bws-erp")
        unset DOCKER_CONTEXT
        export DOCKER_HOST="${DOCKER_HOST:-unix:///var/run/docker.sock}"
        [[ "$DOCKER_HOST" == unix:///* ]] || fail 'O gate integrado requer um socket Docker local.'
        docker image inspect postgres:17.12 --format '{{.Id}}' >/dev/null
        mkdir -p "$project/target/f055-external"
        run_dir=$(mktemp -d "$project/target/f055-external/run.XXXXXXXX")
        encerrar_integrada() {
            if [[ -n "${frontend_pid:-}" ]]; then
                kill "$frontend_pid" 2>/dev/null || true
                wait "$frontend_pid" 2>/dev/null || true
            fi
            if [[ -d "$run_dir/active" ]]; then
                if ! bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" stop "$run_dir"; then
                    for file in connection.properties connection.pending docker.env; do
                        rm -f -- "$run_dir/active/$file"
                    done
                    fail "Limpeza pendente. Quando o Docker local voltar, execute: bash HOMOLOGAR_POSTGRES_F041A.sh stop '$run_dir'"
                fi
            fi
        }
        trap encerrar_integrada EXIT
        trap 'exit 130' INT
        trap 'exit 143' TERM
        printf '%s\n' '<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"/>' > "$run_dir/settings.xml"
        bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" package "$run_dir"
        bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" start "$run_dir"
        bash "$frontend/scripts/homologar-auth-041b.sh" "$run_dir/active/connection.properties" \
            "$run_dir/build/target/bwserp-backend-0.1.0-SNAPSHOT.jar" --integrada-055 &
        frontend_pid=$!
        status=0
        wait "$frontend_pid" || status=$?
        frontend_pid=
        (( status == 0 )) || exit "$status"
        encerrar_integrada
        trap - EXIT
        printf '%s\n' 'Gate integrado 05.5 concluído e PostgreSQL descartado.'
        ;;
    multiempresa|contas-publicas|assinaturas|stripe)
        [[ -z "$run_dir" ]] || fail 'O gate gera seu próprio diretório.'
        case "$1" in
            multiempresa) run_parent="$project/target/f042a-external" ;;
            contas-publicas) run_parent="$project/target/f044a-external" ;;
            assinaturas) run_parent="$project/target/f051-external" ;;
            stripe) run_parent="$project/target/f052-external" ;;
        esac
        mkdir -p "$run_parent"
        run_dir=$(mktemp -d "$run_parent/run.XXXXXXXX")
        encerrar() {
            if [[ -d "$run_dir/active" ]]; then
                bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" stop "$run_dir"
            fi
        }
        trap encerrar EXIT
        printf '%s\n' '<settings xmlns="http://maven.apache.org/SETTINGS/1.0.0"/>' > "$run_dir/settings.xml"
        bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" start "$run_dir"
        bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" test "$run_dir"
        encerrar
        trap - EXIT
        ;;
    start)
        image_id=$(docker image inspect postgres:17.12 --format '{{.Id}}')
        [[ "$image_id" =~ ^sha256:[a-f0-9]{64}$ ]] || fail 'Imagem local inválida.'
        python3 - "$state" <<'PY'
import pathlib, secrets, sys, uuid
state = pathlib.Path(sys.argv[1])
state.mkdir(parents=True, exist_ok=False)
run = uuid.uuid4().hex
password = secrets.token_urlsafe(32)
(state / 'run.id').write_text(run)
(state / 'container.name').write_text('bwserp-f041a-it-' + run)
(state / 'connection.pending').write_text(f'run.id={run}\npassword={password}\n')
(state / 'docker.env').write_text(
    f'POSTGRES_USER=bwserp_f041a_it\nPOSTGRES_DB=bwserp_f041a_it_{run}\n'
    f'POSTGRES_PASSWORD={password}\nPGDATA=/var/lib/postgresql/data/pgdata\n')
PY
        run_id=$(cat "$state/run.id")
        container=$(cat "$state/container.name")
        if docker container inspect "$container" >/dev/null 2>&1; then
            fail 'Colisão de nome; nenhum container existente foi alterado.'
        fi
        docker run --detach --pull=never --name "$container" \
            --label "$label=f041a" --label "$label.run=$run_id" \
            --memory=768m --cpus=1 --pids-limit=128 \
            --publish 127.0.0.1::5432 --env-file "$state/docker.env" \
            --tmpfs /var/lib/postgresql/data:rw,nosuid,nodev,noexec,size=256m,mode=1777 \
            "$image_id" postgres -c timezone=UTC -c "bwserp.it_run_id=$run_id" \
            -c log_error_verbosity=terse -c log_min_error_statement=panic \
            -c log_parameter_max_length_on_error=0 -c 'log_line_prefix=%m [%p] %e ' >/dev/null
        ready=false
        for ((attempt=0; attempt<60; attempt++)); do
            if [[ "$(docker inspect --format '{{.State.Running}}' "$container")" != true ]]; then
                break
            fi
            if docker exec "$container" pg_isready -h 127.0.0.1 -U bwserp_f041a_it \
                -d "bwserp_f041a_it_$run_id" >/dev/null 2>&1; then
                ready=true
                break
            fi
            sleep 1
        done
        if [[ "$ready" != true ]]; then
            bash "$project/HOMOLOGAR_POSTGRES_F041A.sh" diagnose "$run_dir"
            fail 'PostgreSQL não ficou pronto; diagnóstico preservado. Executar stop.'
        fi
        docker inspect --type container --format \
            '{"labels":{{json .Config.Labels}},"image":{{json .Image}},"state":{{json .State.Status}},"host":{{json .HostConfig}},"ports":{{json .NetworkSettings.Ports}},"mounts":{{json .Mounts}},"user":{{json .Config.User}}}' \
            "$container" > "$state/../server-$run_id.json"
        python3 - "$state" <<'PY'
import json, pathlib, sys
state = pathlib.Path(sys.argv[1])
run = (state / 'run.id').read_text()
info = json.loads((state.parent / f'server-{run}.json').read_text())
bindings = info['ports']['5432/tcp']
assert len(bindings) == 1 and bindings[0]['HostIp'] == '127.0.0.1'
port = int(bindings[0]['HostPort'])
assert 1024 <= port <= 65535 and port not in (5432, 5433)
assert info['labels']['br.com.bossawebsolutions.bwserp.it.run'] == run
assert info['state'] == 'running' and not info['host']['Privileged']
assert not info['host']['Binds'] and all(m['Type'] == 'tmpfs' for m in info['mounts'])
assert info['host']['Memory'] == 768 * 1024 * 1024
assert info['host']['NanoCpus'] == 1_000_000_000 and info['host']['PidsLimit'] == 128
pending = state / 'connection.pending'
with (state / 'connection.properties').open('x') as output:
    output.write(pending.read_text() + f'port={port}\n')
pending.unlink()
(state / 'docker.env').unlink()
print(f'PostgreSQL descartável pronto em loopback, porta {port}; credenciais não exibidas.')
PY
        ;;
    test|package)
        connection=()
        if [[ "$1" == test ]]; then
            [[ -n "$testes" ]] || fail 'Use o gate integrada para este diretório.'
            [[ -f "$state/connection.properties" ]] || fail 'Executar start primeiro.'
            connection=(--ro-bind "$state/connection.properties" /integration.properties
                --setenv BWSERP_IT_EXTERNAL_CONFIG /integration.properties)
            if [[ "$(dirname -- "$run_dir")" == "$project/target/f056-cycle-external" ]]; then
                connection+=(--setenv BWSERP_F056_INTEGRACAO simulado)
            fi
            goals=(-Dtest="$testes" test)
        else
            case "$(dirname -- "$run_dir")" in
                "$project/target/f055-external"|"$project/target/f056-external") ;;
                *) fail 'Diretório de empacotamento inválido.' ;;
            esac
            goals=(-Dmaven.test.skip=true package)
        fi
        cache_path="${BWSERP_IT_M2_CACHE:-$HOME/.m2/repository}"
        mkdir -p "$build"
        [[ -f "$settings" ]] || fail 'Settings sintéticos ausentes.'
        exec bwrap --unshare-user --unshare-pid --unshare-ipc --unshare-uts --die-with-parent --new-session \
            --ro-bind /usr /usr --ro-bind /lib /lib --ro-bind /lib64 /lib64 \
            --ro-bind /etc/maven/m2.conf /etc/maven/m2.conf --dir /etc/maven/logging \
            --ro-bind "$settings" /etc/maven/settings.xml \
            --ro-bind /etc/java-21-openjdk /etc/java-21-openjdk --symlink usr/bin /bin \
            --proc /proc --dev /dev --tmpfs /tmp --dir /home/build \
            --bind "$build" /work --ro-bind "$cache_path" /m2 \
            --ro-bind "$project/pom.xml" /work/pom.xml --ro-bind "$project/src" /work/src \
            --clearenv --setenv HOME /home/build --setenv USER build \
            "${connection[@]}" \
            --setenv JAVA_HOME /usr/lib/jvm/java-21-openjdk-amd64 --setenv PATH /usr/bin:/bin --chdir /work \
            /usr/share/maven/bin/mvn -o -gs /etc/maven/settings.xml -s /etc/maven/settings.xml \
            -Dmaven.repo.local=/m2 -Dstyle.color=never "${goals[@]}"
        ;;
    diagnose)
        python3 - "$state" <<'PYDIAG'
import pathlib, re, subprocess, sys
state = pathlib.Path(sys.argv[1])
run = (state / 'run.id').read_text().strip()
name = (state / 'container.name').read_text().strip()
if not re.fullmatch('[a-f0-9]{32}', run) or name != 'bwserp-f041a-it-' + run:
    raise SystemExit('Identificação inválida; diagnóstico interrompido.')
values = []
for filename in ('connection.pending', 'connection.properties', 'docker.env'):
    path = state / filename
    if path.exists():
        for line in path.read_text().splitlines():
            key, _, value = line.partition('=')
            if key in ('password', 'POSTGRES_PASSWORD') and value:
                values.append(value)
identity = subprocess.run(['docker', 'inspect', '--type', 'container', '--format',
    '{{index .Config.Labels "br.com.bossawebsolutions.bwserp.it.run"}}', name],
    capture_output=True, text=True, timeout=10)
if identity.returncode == 0 and identity.stdout.strip() != run:
    raise SystemExit('Label divergente; logs não consultados.')
commands = [
    ['docker', 'inspect', '--type', 'container', '--format',
     'status={{.State.Status}} exit={{.State.ExitCode}} erro={{.State.Error}}', name],
    ['docker', 'logs', '--tail', '80', name],
]
output = []
failed = False
for command in commands:
    result = subprocess.run(command, capture_output=True, text=True, timeout=10)
    output.append(result.stdout + result.stderr)
    failed = failed or result.returncode != 0
text = '\n'.join(output)
for value in values:
    text = text.replace(value, '[credencial sintética omitida]')
(state.parent / ('diagnostico-' + run + '.txt')).write_text(text)
print(text)
raise SystemExit(1 if failed else 0)
PYDIAG
        ;;
    stop)
        [[ -f "$state/container.name" && -f "$state/run.id" ]] || fail 'Sem execução identificada para encerrar.'
        container=$(cat "$state/container.name")
        run_id=$(cat "$state/run.id")
        [[ "$run_id" =~ ^[a-f0-9]{32}$ && "$container" == "bwserp-f041a-it-$run_id" ]] || fail 'Identificação inválida.'
        docker info --format '{{.ServerVersion}}' >/dev/null
        found=$(docker container ls --all --filter "name=^/${container}$" --format '{{.Names}}')
        if [[ -n "$found" ]]; then
            [[ "$found" == "$container" ]] || fail 'Nome divergente; nenhum recurso foi alterado.'
            actual=$(docker inspect --type container --format \
                '{{index .Config.Labels "br.com.bossawebsolutions.bwserp.it.run"}}' "$container")
            [[ "$actual" == "$run_id" ]] || fail 'Label divergente; nenhum recurso foi alterado.'
            docker rm --force "$container" >/dev/null
        fi
        for file in container.name run.id connection.properties connection.pending docker.env; do
            rm -f -- "$state/$file"
        done
        rmdir -- "$state"
        printf '%s\n' 'Container exclusivo encerrado; storage tmpfs descartado. Nenhum volume removido.'
        ;;
    *) fail 'Uso: bash HOMOLOGAR_POSTGRES_F041A.sh integrada|ciclo-stripe-f056|multiempresa|contas-publicas|assinaturas|stripe|start|test|diagnose|stop' ;;
esac
