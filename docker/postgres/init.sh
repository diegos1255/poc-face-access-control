#!/bin/bash
# Roda uma vez, com o volume vazio (docker-entrypoint-initdb.d). Cria o banco "academia", os esquemas
# "academia" e "biometria" e um usuário dono de cada um, sem USAGE no esquema do outro (PJ-03).
# Trocar as senhas depois exige "docker compose down -v" (apaga os dados).
set -euo pipefail

: "${ACADEMIA_DB_PASSWORD:?defina ACADEMIA_DB_PASSWORD no .env}"
: "${BIOMETRIA_DB_PASSWORD:?defina BIOMETRIA_DB_PASSWORD no .env}"

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname "$POSTGRES_DB" \
  -v academia_senha="$ACADEMIA_DB_PASSWORD" -v biometria_senha="$BIOMETRIA_DB_PASSWORD" <<'SQL'
CREATE DATABASE academia;
CREATE ROLE academia_app LOGIN PASSWORD :'academia_senha';
CREATE ROLE biometria_app LOGIN PASSWORD :'biometria_senha';
REVOKE ALL ON DATABASE academia FROM PUBLIC;
GRANT CONNECT ON DATABASE academia TO academia_app, biometria_app;
SQL

psql -v ON_ERROR_STOP=1 --username "$POSTGRES_USER" --dbname academia <<'SQL'
REVOKE ALL ON SCHEMA public FROM PUBLIC;
CREATE SCHEMA academia AUTHORIZATION academia_app;
CREATE SCHEMA biometria AUTHORIZATION biometria_app;
REVOKE ALL ON SCHEMA academia FROM PUBLIC;
REVOKE ALL ON SCHEMA biometria FROM PUBLIC;
ALTER ROLE academia_app SET search_path = academia;
ALTER ROLE biometria_app SET search_path = biometria;
SQL
