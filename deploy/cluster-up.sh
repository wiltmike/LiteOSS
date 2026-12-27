#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")/.."

env_file=.env.cluster
if [[ ! -f "$env_file" ]]; then
  (
    set -o noclobber
    umask 077
    {
      printf 'DEMO_MYSQL_ROOT_PASSWORD=%s\n' "$(openssl rand -hex 24)"
      printf 'DEMO_DB_PASSWORD=%s\n' "$(openssl rand -hex 24)"
      printf 'DEMO_REDIS_PASSWORD=%s\n' "$(openssl rand -hex 24)"
      printf 'GARAGE_RPC_SECRET=%s\n' "$(openssl rand -hex 32)"
      printf 'AWS_ACCESS_KEY_ID=GK%s\n' "$(openssl rand -hex 12)"
      printf 'AWS_SECRET_ACCESS_KEY=%s\n' "$(openssl rand -hex 32)"
    } > "$env_file"
  )
fi
compose() {
  docker compose --env-file "$env_file" "$@"
}

jar_found=false
for jar_file in target/liteoss-*.jar; do
  if [[ -f "$jar_file" ]]; then jar_found=true; break; fi
done
if [[ "$jar_found" != true ]]; then
  printf 'Build the application first with ./mvnw -DskipTests package\n' >&2
  exit 1
fi

compose build garage-a
compose up -d --no-build --wait --wait-timeout 90 mysql redis garage-a garage-b garage-c
garage() {
  compose exec -T garage-a /garage "$@"
}
connect_nodes() {
  local from=$1 to=$2 address
  address=$(compose exec -T "$to" /garage node id -q)
  compose exec -T "$from" /garage node connect "${address%%@*}@${to}:3901"
}
connect_nodes garage-a garage-b
connect_nodes garage-a garage-c
connect_nodes garage-b garage-c
if ! garage bucket info liteoss-data >/dev/null 2>&1; then
  if garage layout show | grep -Fq 'Current cluster layout version: 0'; then
    for node in garage-a garage-b garage-c; do
      node_address=$(compose exec -T "$node" /garage node id -q)
      garage layout assign -z "$node" -c 1G "${node_address%%@*}"
    done
    garage layout apply --version 1
  fi
  garage bucket create liteoss-data
fi
if ! garage key info liteoss-app >/dev/null 2>&1; then
  key=$(sed -n 's/^AWS_ACCESS_KEY_ID=//p' "$env_file")
  secret=$(sed -n 's/^AWS_SECRET_ACCESS_KEY=//p' "$env_file")
  garage key import --yes -n liteoss-app "$key" "$secret" >/dev/null
fi
garage bucket allow --read --write liteoss-data --key liteoss-app >/dev/null
compose build storage app-a gateway
compose up -d --no-build storage app-a app-b gateway
printf 'LiteOSS is starting at http://localhost:%s\n' "${LITEOSS_HTTP_PORT:-8081}"
