# Mini Shop API

[![CI](https://github.com/StanislavFedorniak/mini-shop/actions/workflows/ci.yml/badge.svg)](https://github.com/StanislavFedorniak/mini-shop/actions/workflows/ci.yml)

A small Web API in Java for an online shop: users browse products, place orders and pay for them through Stripe Checkout in test mode. An optional web client sits on top of the API.

> Work in progress. API and testing documentation will be added as the project is built.

## Repository layout

```
backend/            Spring Boot application (Maven)
frontend/           optional web client
docker-compose.yml  PostgreSQL for local development
.env.example        template for local configuration
```

## Prerequisites

* JDK 25
* Docker (PostgreSQL for local run, Testcontainers for tests)

## Configuration

Secrets are never committed. Create a local `.env` from the template and replace the placeholders:

```bash
cp .env.example .env
```

## Run locally

Start the database from the repository root:

```bash
docker compose up -d
```

The backend reads its settings from environment variables, so load `.env` into the shell first.

Bash:

```bash
set -a; source .env; set +a
cd backend
./mvnw spring-boot:run
```

PowerShell:

```powershell
Get-Content .env | Where-Object { $_ -match '^\s*[^#\s].*=' } | ForEach-Object {
  $name, $value = $_ -split '=', 2
  Set-Item "env:$name" $value
}
cd backend
./mvnw spring-boot:run
```

Check that the app is up:

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

Stop the database with `docker compose down` (add `-v` to also delete its data).

## Run the tests

Docker must be running: integration tests start PostgreSQL through Testcontainers and need no `.env`.

```bash
cd backend
./mvnw verify
```

CI runs the same command on every pull request and on pushes to `main`.
