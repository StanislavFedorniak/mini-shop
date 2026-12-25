# Mini Shop API _(mini-shop)_

[![CI](https://github.com/StanislavFedorniak/mini-shop/actions/workflows/ci.yml/badge.svg)](https://github.com/StanislavFedorniak/mini-shop/actions/workflows/ci.yml)

Online shop Web API: product catalog, orders and Stripe Checkout payments in test mode.

Visitors browse products; registered customers place orders and pay for them on a page hosted by Stripe; administrators manage the catalog and see all orders. The Maven artifact is named `backend` after its folder, because the repository is laid out as a monorepo with room for a web client.

## Table of Contents

- [Background](#background)
- [Install](#install)
  - [Dependencies](#dependencies)
  - [Configuration](#configuration)
- [Usage](#usage)
  - [Run everything in Docker](#run-everything-in-docker)
  - [Run the backend locally](#run-the-backend-locally)
  - [Make requests](#make-requests)
  - [Pay for an order](#pay-for-an-order)
- [Testing](#testing)
- [Project structure](#project-structure)
- [API](#api)
  - [Authentication](#authentication)
  - [Products](#products)
  - [Orders](#orders)
  - [Payments](#payments)
  - [Errors](#errors)
- [Maintainers](#maintainers)
- [Contributing](#contributing)
- [License](#license)

## Background

This is a training project built with production-grade practices. Its main design decisions:

- Prices and totals are calculated by the server, and the item price is fixed in the order when it is placed.
- Placing an order checks stock but does not reserve it. Stock is reduced only when Stripe confirms the payment; if it has run out by then, the payment is refunded and the order fails.
- The payment result comes only from a signed Stripe webhook, never from the customer's redirect. Each event is processed once.
- Card data never reaches the application.
- Money is stored in minor currency units (`1999` is 19.99 USD).

Stack: Java 25, Spring Boot 4 (Web MVC, Security, Data JPA), PostgreSQL 17, Flyway, Stripe, JUnit 5, Testcontainers, Docker, GitHub Actions.

## Install

```bash
git clone https://github.com/StanislavFedorniak/mini-shop.git
cd mini-shop
cp .env.example .env
```

Then replace the placeholders in `.env`.

### Dependencies

- [Docker](https://docs.docker.com/get-started/get-docker/) with Compose: PostgreSQL, integration tests and, optionally, the backend itself.
- [JDK 25](https://adoptium.net/): only to run the backend or the tests outside Docker. Maven is provided by the wrapper.
- [Stripe CLI](https://docs.stripe.com/stripe-cli) and a Stripe account in test mode: only to try payments.

### Configuration

All settings are environment variables, read from `.env`. The file is git-ignored; keep it as plain `KEY=value` lines without `export` or quotes. When the backend runs outside Docker, real environment variables take precedence over `.env`.

| Variable | Required | Description |
|---|---|---|
| `POSTGRES_DB`, `POSTGRES_USER`, `POSTGRES_PASSWORD` | yes | Database created by the PostgreSQL container |
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | outside Docker | Backend datasource, must match the values above. Ignored when the backend runs in Docker |
| `JWT_SECRET` | yes | Token signing secret, at least 32 characters |
| `JWT_TTL` | no | Access token lifetime, default `15m` |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | yes | Admin user created on startup if missing |
| `SHOP_CURRENCY` | no | ISO 4217 code supported by Stripe, default `USD` |
| `STRIPE_SECRET_KEY` | yes | Test mode key, `sk_test_...`. The placeholder is enough unless you start a payment |
| `STRIPE_WEBHOOK_SECRET` | yes | Webhook signing secret, `whsec_...`. The placeholder is enough unless you receive webhooks |
| `STRIPE_SUCCESS_URL`, `STRIPE_CANCEL_URL` | no | Where Stripe redirects the customer, default `localhost:8080` |

## Usage

Both options below serve the API on `http://localhost:8080`, so use one at a time. The database schema, sample products and the admin user are created on startup.

### Run everything in Docker

```bash
docker compose --profile app up -d --build
docker compose logs -f backend
```

Stop with `docker compose --profile app down`; add `-v` to also delete the data.

### Run the backend locally

Without the `app` profile, Compose starts only PostgreSQL:

```bash
docker compose up -d
cd backend
./mvnw spring-boot:run
```

The backend looks for `.env` in the working directory and its parent, so it can also be started from an IDE. Stop the database with `docker compose down`.

### Make requests

The easiest way is Swagger UI at <http://localhost:8080/swagger-ui.html>: call `POST /api/auth/login`, copy `accessToken` from the response and paste it into **Authorize**. The same with curl:

```bash
curl http://localhost:8080/actuator/health

curl 'http://localhost:8080/api/products?search=mouse'

curl -X POST http://localhost:8080/api/auth/register -H 'Content-Type: application/json' \
  -d '{"email":"user@example.com","password":"password123"}'

curl -X POST http://localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"user@example.com","password":"password123"}'

TOKEN='<accessToken from the login response>'

curl -X POST http://localhost:8080/api/orders -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' -d '{"items":[{"productId":1,"quantity":2}]}'
```

To manage products and see all orders, log in as the admin with `ADMIN_EMAIL` and `ADMIN_PASSWORD` from `.env`:

```bash
curl -X POST http://localhost:8080/api/auth/login -H 'Content-Type: application/json' \
  -d '{"email":"<ADMIN_EMAIL>","password":"<ADMIN_PASSWORD>"}'

ADMIN_TOKEN='<accessToken from the login response>'

curl http://localhost:8080/api/admin/orders -H "Authorization: Bearer $ADMIN_TOKEN"
```

Tokens expire after 15 minutes by default; log in again to get a new one.

### Pay for an order

1. Copy the secret key (`sk_test_...`) from the [API keys](https://dashboard.stripe.com/test/apikeys) page of your Stripe account in test mode into `STRIPE_SECRET_KEY`.
2. Connect the Stripe CLI to the same account with `stripe login`, and put the output of `stripe listen --print-secret` into `STRIPE_WEBHOOK_SECRET`. Restart the backend; in Docker, repeat the `up` command so that the container gets the new values.
3. Forward Stripe events to the backend:

   ```bash
   stripe listen \
     --events checkout.session.completed,checkout.session.async_payment_succeeded,checkout.session.async_payment_failed,checkout.session.expired \
     --forward-to localhost:8080/api/payments/stripe/webhook
   ```

4. Start the payment and open the returned `paymentUrl`:

   ```bash
   curl -X POST http://localhost:8080/api/orders/1/payments -H "Authorization: Bearer $TOKEN"
   ```

5. Pay with the [test card](https://docs.stripe.com/testing) `4242 4242 4242 4242`, any future expiry date and any CVC. There is no web client yet, so the page Stripe redirects to does not exist; check the order through the API instead. Its status becomes `PAID`.

To see a declined payment, use the card `4000 0000 0000 0002`. Stripe lets the customer try another card on the same page, so the order stays `PENDING_PAYMENT`. It becomes `FAILED` if the payment session expires.

## Testing

Docker must be running: integration tests start PostgreSQL through Testcontainers. They need no `.env` and never call Stripe.

```bash
cd backend
./mvnw verify
```

CI runs the same command on every pull request and on pushes to `main`. The tests cover:

- **Access control** (`AuthIntegrationTests`, `ProductIntegrationTests`, `OrderIntegrationTests`): 401 without a valid token, 403 for customers on admin endpoints, 404 for another customer's order.
- **Products** (`ProductIntegrationTests`, `ProductTest`): search, paging, validation, concurrent edits, archiving.
- **Orders** (`OrderIntegrationTests`, `OrderTest`): server-side prices, validation errors, insufficient stock, allowed status transitions.
- **Payments** (`PaymentIntegrationTests`): session reuse and retry, provider failures, cancellation.
- **Webhooks** (`PaymentWebhookIntegrationTests`): invalid signature, duplicated events, failed and expired payments, refund when stock has run out.
- **Errors and API docs** (`GlobalExceptionHandlerTests`, `OpenApiIntegrationTests`): common error format, documented access rules and responses.

Run a single class with `./mvnw test -Dtest=OrderIntegrationTests`.

## Project structure

```
backend/            Spring Boot application, packaged by feature
  auth/             registration, login, JWT, security rules
  user/             users and roles
  product/          catalog and stock
  order/            orders and their status transitions
  payment/          payments, webhooks, Stripe adapter behind PaymentGateway
  common/           error handling, paging, OpenAPI setup
docker-compose.yml  PostgreSQL and, with the "app" profile, the backend
.env.example        template for local configuration
```

## API

The running backend serves the full reference with request and response schemas: [Swagger UI](http://localhost:8080/swagger-ui.html) and the OpenAPI document at [`/v3/api-docs`](http://localhost:8080/v3/api-docs). Both are public. Below is an overview.

Requests and responses are JSON. Lists accept `page` (from 0) and `size` (default 20, at most 50) and return `content`, `page`, `size`, `totalElements` and `totalPages`.

### Authentication

Stateless JWT (HS256), sent as `Authorization: Bearer <accessToken>`. Passwords are stored as BCrypt hashes.

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/auth/register` | public | Create a `CUSTOMER` from `email` and `password` (8–72 characters). Email already used, in any case → 409 |
| POST | `/api/auth/login` | public | Returns `accessToken`, `tokenType` and `expiresIn` in seconds. Wrong email or password → the same 401 |
| GET | `/api/users/me` | authenticated | Current user's `id`, `email` and `role` |

### Products

| Method | Path | Access | Description |
|---|---|---|---|
| GET | `/api/products` | public | List. `search` filters by name, `sort` accepts `id`, `name` or `price`, e.g. `sort=price,desc` |
| GET | `/api/products/{id}` | public | Details with an `ETag` |
| POST | `/api/products` | admin | Create from `name`, `description` (optional), `price` and `stock` |
| PUT | `/api/products/{id}` | admin | Replace. Requires `If-Match` with the current `ETag`: missing → 428, outdated → 412 |
| DELETE | `/api/products/{id}` | admin | Archive: the product disappears from the catalog, existing orders keep it |

### Orders

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/orders` | authenticated | Create from `items`, 1–50 different products with `productId` and `quantity` (1–100). Insufficient stock → 409 |
| GET | `/api/orders` | authenticated | Own orders, newest first |
| GET | `/api/orders/{id}` | authenticated | Own order with its items. Another user's order → 404 |
| POST | `/api/orders/{id}/cancel` | authenticated | Cancel an unpaid order; the record is kept |
| GET | `/api/admin/orders` | admin | Orders of all users, newest first |
| GET | `/api/admin/orders/{id}` | admin | Any order |

An order changes status as follows; anything else → 409:

| From | To |
|---|---|
| `NEW` | `PENDING_PAYMENT`, `CANCELLED` |
| `PENDING_PAYMENT` | `PAID`, `FAILED`, `CANCELLED` |
| `FAILED` | `PENDING_PAYMENT` (payment retry), `CANCELLED` |
| `PAID`, `CANCELLED` | final |

### Payments

| Method | Path | Access | Description |
|---|---|---|---|
| POST | `/api/orders/{id}/payments` | authenticated | Start paying for own order. Returns `paymentId`, `paymentUrl` and `expiresAt`: 201 for a new payment, 200 if one is already open. Stripe unavailable → 502 |
| POST | `/api/payments/stripe/webhook` | Stripe signature | Payment result notifications. Invalid signature → 400 |

### Errors

Errors use the [RFC 9457](https://www.rfc-editor.org/rfc/rfc9457) `application/problem+json` format. Validation errors also list the invalid fields:

```json
{
  "type": "urn:problem-type:bad-request",
  "title": "Bad Request",
  "status": 400,
  "detail": "Request validation failed",
  "instance": "/api/auth/register",
  "errors": [
    { "field": "password", "message": "size must be between 8 and 72" }
  ]
}
```

## Maintainers

[@StanislavFedorniak](https://github.com/StanislavFedorniak)

## Contributing

Questions and bug reports are welcome in [GitHub Issues](https://github.com/StanislavFedorniak/mini-shop/issues), and pull requests are accepted. Please keep `./mvnw verify` passing, cover new behavior with tests, and follow [Conventional Commits](https://www.conventionalcommits.org/) in commit messages and pull request titles.

## License

UNLICENSED © Stanislav Fedorniak
