#!/usr/bin/env bash
set -Eeuo pipefail

# Se ejecuta DENTRO de la EC2 (lo envía deploy-to-instance.sh por Systems Manager).
# Descarga la imagen, el wallet (S3) y las credenciales (Secrets Manager) y
# reemplaza el contenedor ms-usuarios, con rollback automático si algo falla.
# El contenedor se conecta a la red Docker 'foro-net' para que los microservicios
# se encuentren por nombre (ms-foro llama a http://ms-usuarios:8081).

image="${1:?image URI is required}"
region="${2:?AWS region is required}"
secret_arn="${3:?Oracle credentials secret ARN is required}"
wallet_bucket="${4:?Oracle wallet bucket is required}"
wallet_key="${5:?Oracle wallet object key is required}"

if [[ ! "$image" =~ ^[0-9]{12}\.dkr\.ecr\.[a-z0-9-]+\.amazonaws\.com/ms-usuarios:[0-9a-f]{40}$ ]]; then
  echo "Invalid ms-usuarios ECR image URI." >&2
  exit 2
fi
if [[ ! "$region" =~ ^[a-z0-9-]+$ \
  || ! "$secret_arn" =~ ^arn:aws:secretsmanager:${region}:[0-9]{12}:secret:[A-Za-z0-9/_+=.@-]+$ \
  || ! "$wallet_bucket" =~ ^[a-z0-9][a-z0-9.-]{1,61}[a-z0-9]$ \
  || ! "$wallet_key" =~ ^[A-Za-z0-9._/-]{1,1024}$ ]]; then
  echo "Invalid Oracle resource identifier." >&2
  exit 2
fi

registry="${image%%/*}"
docker_config="$(mktemp -d /tmp/ms-usuarios-ecr-docker.XXXXXX)"
env_file="$(mktemp /tmp/ms-usuarios-env.XXXXXX)"
wallet_zip="$(mktemp /tmp/ms-usuarios-wallet.XXXXXX)"
wallet_dir="/opt/foro/wallet-usuarios"
container="ms-usuarios"
network="foro-net"
export DOCKER_CONFIG="$docker_config"
cleanup() {
  if [[ -n "$docker_config" ]]; then
    rm -rf -- "$docker_config"
    docker_config=""
  fi
  if [[ -n "$env_file" ]]; then
    rm -f -- "$env_file"
    env_file=""
  fi
  if [[ -n "$wallet_zip" ]]; then
    rm -f -- "$wallet_zip"
    wallet_zip=""
  fi
}
trap cleanup EXIT

aws ecr get-login-password --region "$region" \
  | docker login --username AWS --password-stdin "$registry" >/dev/null
docker pull "$image"
docker logout "$registry" >/dev/null 2>&1 || true
rm -f -- "$docker_config/config.json"

# Wallet: se descarga de S3 y se descomprime en la EC2 (solo root puede leerlo).
# Se monta en el contenedor como solo lectura; nunca entra a la imagen ni a Git.
mkdir -p "$(dirname "$wallet_dir")"
aws s3 cp "s3://${wallet_bucket}/${wallet_key}" "$wallet_zip" \
  --region "$region" --only-show-errors
rm -rf -- "${wallet_dir}.new"
mkdir -p "${wallet_dir}.new"
chmod 700 "$(dirname "$wallet_dir")" 2>/dev/null || true
python3 -c 'import sys, zipfile; zipfile.ZipFile(sys.argv[1]).extractall(sys.argv[2])' \
  "$wallet_zip" "${wallet_dir}.new"
if [[ ! -f "${wallet_dir}.new/tnsnames.ora" ]]; then
  echo "The wallet ZIP does not contain tnsnames.ora at its root." >&2
  exit 1
fi
rm -rf -- "$wallet_dir"
mv -- "${wallet_dir}.new" "$wallet_dir"
chmod -R go-rwx "$wallet_dir"

# Credenciales: se leen de Secrets Manager a un archivo temporal (600) que se borra al terminar.
aws secretsmanager get-secret-value \
  --secret-id "$secret_arn" \
  --query SecretString \
  --output text \
  --region "$region" \
  | python3 -c '
import json
import sys

secret = json.load(sys.stdin)
with open(sys.argv[1], "w", encoding="utf-8") as output:
    for key in ("DB_URL", "DB_USERNAME", "DB_PASSWORD"):
        value = secret.get(key)
        if not isinstance(value, str) or "\n" in value or "\r" in value:
            raise SystemExit(f"Secret is missing a valid {key} value.")
        output.write(f"{key}={value}\n")
' "$env_file"
printf 'TNS_ADMIN=/app/wallet\n' >> "$env_file"
chmod 600 "$env_file"

backup=""
new_container_attempted=false
rollback() {
  status=$?
  trap - EXIT
  if (( status != 0 )); then
    if [[ "$new_container_attempted" == true ]] && docker inspect "$container" >/dev/null 2>&1; then
      docker rm -f "$container" >/dev/null
    fi
    if [[ -n "$backup" ]] && docker inspect "$backup" >/dev/null 2>&1; then
      docker rename "$backup" "$container"
      docker start "$container"
      echo "ms-usuarios deployment failed; previous container restored." >&2
    fi
  fi
  cleanup
  exit "$status"
}
trap rollback EXIT

if docker inspect "$container" >/dev/null 2>&1; then
  backup="${container}-rollback-$(date +%s%N)"
  docker rename "$container" "$backup"
  docker stop "$backup" >/dev/null || true
fi

# Red compartida entre ms-usuarios y ms-foro
if ! docker network inspect "$network" >/dev/null 2>&1; then
  docker network create "$network" >/dev/null
fi

new_container_attempted=true
docker run -d \
  --name "$container" \
  --restart unless-stopped \
  --network "$network" \
  --publish 127.0.0.1:8081:8081 \
  --env-file "$env_file" \
  --volume "${wallet_dir}:/app/wallet:ro" \
  "$image" >/dev/null
rm -f -- "$env_file"
env_file=""

healthy=false
for attempt in $(seq 1 60); do
  if curl --fail --silent --max-time 10 http://127.0.0.1:8081/api/usuarios \
    | python3 -c 'import json,sys; data=json.load(sys.stdin); assert isinstance(data,list)' 2>/dev/null; then
    healthy=true
    break
  fi
  sleep 5
done
if [[ "$healthy" != true ]]; then
  echo "ms-usuarios health check failed: /api/usuarios did not return a JSON list." >&2
  echo "----- Errores encontrados en el log de $container -----" >&2
  docker logs "$container" 2>&1 \
    | grep -E "ERROR|Caused by|ORA-[0-9]+|Exception:|APPLICATION FAILED" \
    | grep -v "DEBUG" | tail -n 25 >&2 || true
  echo "----- Últimas 15 líneas -----" >&2
  docker logs --tail 15 "$container" >&2 || true
  exit 1
fi

if [[ -n "$backup" ]]; then
  docker rm "$backup" >/dev/null
fi
backup=""
cleanup
trap - EXIT
echo "ms-usuarios deployed successfully: $image"
