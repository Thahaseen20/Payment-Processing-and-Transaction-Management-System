# Payment Processing and Transaction Management System

A Java 21, Spring Boot, and MySQL REST API for simulated payment processing. It includes payment creation, transaction tracking, status management, full refunds, request validation, audit history, idempotency, and HTTP Basic authentication.

> This is a learning/demo system. Payments and refunds are simulated; it does not connect to a payment processor or move real money.

## Requirements

- Java 21+
- Maven 3.9+
- MySQL 8+

## Run locally

Create a MySQL database (or allow the configured JDBC URL to create it), then set credentials and run:

```bash
export DB_URL='jdbc:mysql://localhost:3306/payment_db?createDatabaseIfNotExist=true&serverTimezone=UTC'
export DB_USERNAME='root'
export DB_PASSWORD='your-mysql-password'
export PAYMENT_API_USERNAME='payments'
export PAYMENT_API_PASSWORD='replace-this-local-demo-password'
mvn spring-boot:run
```

The demo has one configured API user. Override the demo credentials before exposing the service; use a production identity provider and secret manager for deployed systems. Hibernate updates the schema automatically for local development.

## API

All endpoints require HTTP Basic authentication. Set an `Idempotency-Key` header for payment creation and refunds. Keys are limited to 128 characters and are unique across payment/refund operations. Repeating a request with the same key returns the original payment result; reusing a key for a different operation is rejected.

| Method | Path | Description |
| --- | --- | --- |
| `POST` | `/api/payments` | Create a payment in `PENDING` status |
| `GET` | `/api/payments/{paymentId}` | Retrieve payment status and details |
| `GET` | `/api/payments/{paymentId}/transactions` | List payment and refund transactions |
| `GET` | `/api/payments/{paymentId}/audit` | Read status audit history |
| `PATCH` | `/api/payments/{paymentId}/status` | Change a `PENDING` payment to simulated `SUCCEEDED` or `FAILED` |
| `POST` | `/api/payments/{paymentId}/refund` | Simulate a full refund of a successful payment |

Example:

```bash
curl -u "$PAYMENT_API_USERNAME:$PAYMENT_API_PASSWORD" \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: order-123' \
  -d '{"amount":25.50,"currency":"USD","description":"Order payment"}' \
  http://localhost:8080/api/payments
```

Payment amounts must be positive with at most two decimal places. Currency is a three-letter uppercase code. API errors use `application/problem+json`.

New payments begin in `PENDING`. Update the status to `SUCCEEDED` before simulating a refund; only successful payments can be refunded.

## Tests

Tests use an in-memory H2 database and do not require MySQL:

```bash
mvn test
```

GitHub Actions runs `mvn verify` for pushes to `main` and pull requests.
