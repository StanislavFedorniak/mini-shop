# Mini Shop API

[![CI](https://github.com/StanislavFedorniak/mini-shop/actions/workflows/ci.yml/badge.svg)](https://github.com/StanislavFedorniak/mini-shop/actions/workflows/ci.yml)

A small Web API in Java for an online shop: users browse products, place orders and pay for them through Stripe Checkout in test mode. An optional web client sits on top of the API.

> Work in progress. API and testing documentation will be added as the project is built.

## Repository layout

```
backend/            Spring Boot application (Maven)
frontend/           optional web client
docker-compose.yml  PostgreSQL and, with the "app" profile, the backend
.env.example        template for local configuration
```

## Prerequisites

* Docker (PostgreSQL, Testcontainers for tests, optionally the backend itself)
* JDK 25 (not needed to only [run everything in Docker](#run-everything-in-docker))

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

Run the backend:

```bash
cd backend
./mvnw spring-boot:run
```

The backend imports `.env` from the working directory or its parent (`spring.config.import` in `application.yml`), so it works when started from `backend/` or from the repository root, including from an IDE. The file is read as a `.properties` file: plain `KEY=value` lines, no `export` and no quotes. Real environment variables take precedence over values from `.env`.

Check that the app is up:

```bash
curl http://localhost:8080/actuator/health
# {"status":"UP"}
```

Stop the database with `docker compose down` (add `-v` to also delete its data).

## Run everything in Docker

The backend service is behind the `app` profile, so a plain `docker compose up` starts only the database. To build and start both from the repository root:

```bash
docker compose --profile app up -d --build
```

The API is available on the same `http://localhost:8080`; stop a locally running backend first, as it uses the same port. Configuration comes from the same `.env`, except that the datasource is derived from the `POSTGRES_*` variables and `DB_*` values are ignored.

View the logs and stop everything:

```bash
docker compose logs -f backend
docker compose --profile app down
```

## Authentication

Stateless JWT (HS256). Passwords are stored as BCrypt hashes. Errors, including 401 and 403, use the RFC 9457 `application/problem+json` format.

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create a `CUSTOMER`. Duplicate email (case-insensitive) → 409 |
| POST | `/api/auth/login` | public | Returns `accessToken`, `tokenType`, `expiresIn` (seconds). Wrong email or password → the same 401 |
| GET | `/api/users/me` | authenticated | Current user's id, email and role |

Send the token as `Authorization: Bearer <accessToken>`.

```bash
curl -X POST localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"user@example.com","password":"password123"}'
curl -X POST localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"user@example.com","password":"password123"}'
```

Validation: email format, password 8–72 characters.

Environment variables (see `.env.example`):

| Variable | Description |
|---|---|
| `JWT_SECRET` | Signing secret, at least 32 characters |
| `JWT_TTL` | Access token lifetime, default `15m` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | Admin user created on startup if missing |

## Run the tests

Docker must be running: integration tests start PostgreSQL through Testcontainers and need no `.env`.

```bash
cd backend
./mvnw verify
```

CI runs the same command on every pull request and on pushes to `main`.
