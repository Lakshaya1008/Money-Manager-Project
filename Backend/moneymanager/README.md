<p align="center">
  <h1 align="center">💰 Money Manager API</h1>
  <p align="center">
    The REST API behind Money Manager, a personal income and expense tracker
    <br />
    Built with Spring Boot 4.2 • Java 21 • PostgreSQL
  </p>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21-orange?style=for-the-badge&logo=openjdk" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring%20Boot-4.2.1-green?style=for-the-badge&logo=springboot" alt="Spring Boot" />
  <img src="https://img.shields.io/badge/PostgreSQL-database-blue?style=for-the-badge&logo=postgresql" alt="PostgreSQL" />
  <img src="https://img.shields.io/badge/Deployed%20on-Render-46E3B7?style=for-the-badge&logo=render" alt="Render" />
  <img src="https://img.shields.io/badge/Docker-Ready-2496ED?style=for-the-badge&logo=docker" alt="Docker" />
</p>

---

## 📋 Table of Contents

- [Overview](#-overview)
- [Features](#-features)
- [Tech Stack](#-tech-stack)
- [Architecture](#-architecture)
- [Quick Start](#-quick-start)
- [Environment Variables](#-environment-variables)
- [API Reference](#-api-reference)
- [Docker Deployment](#-docker-deployment)
- [Project Structure](#-project-structure)
- [Security](#-security)
- [Database changes](#database-changes)
- [API documentation](#api-documentation)
- [Tests](#tests)

---

## 🎯 Overview

This service handles accounts, categories, income and expense entries, search, Excel reports and the emails of Money Manager. The web app that uses it is in [`Frontend/moneymanagerwebapp`](../../Frontend/moneymanagerwebapp).

---

## ✨ Features

| Feature | Description |
|---------|-------------|
| 🔐 **Accounts** | JWT sign-in, activation by email, password reset, sign-out of other devices on password change |
| 💵 **Entries and accounts** | Income, expenses and transfers between your accounts, in one ledger; add, edit and delete |
| 📁 **Categories** | Per-user `INCOME` and `EXPENSE` categories with icons; defaults are created on activation |
| 🔍 **Search** | By date range and name, sorted by date, amount or name, in pages |
| 📥 **Excel** | This month's income or expenses, a filtered list, or a full report with totals |
| 📧 **Email reports** | Send this month's income or expenses, or the full report, to your own address |
| ⏰ **Scheduled emails** | Reminder at 10 PM IST; report for the previous day at 6 AM IST, if there were entries |
| 🔕 **Unsubscribe** | Link in the email, profile setting and Brevo webhook |
| 🛡️ **Abuse limits** | Attempt limits, optional Cloudflare Turnstile, request size limit |

---

## 🛠 Tech Stack

### Core
| Technology | Purpose |
|------------|---------|
| Java 21 | Runtime |
| Spring Boot 4.2.1 | Application framework |
| Spring Security | Authentication and authorization |
| Spring Data JPA + Hibernate | Data access |

### Database
| Technology | Purpose |
|------------|---------|
| PostgreSQL | Database (the tests run on 16) |
| Flyway | Migrations |
| HikariCP | Connection pool |

### Libraries
| Technology | Version | Purpose |
|------------|---------|---------|
| JJWT | 0.13.0 | JWT tokens |
| Apache POI | 6.0.1 | Excel files |
| ShedLock | 7.13.0 | Scheduled jobs run on one instance only |
| springdoc | 3.3.1 | Swagger UI in development |
| Lombok | | Less boilerplate |

### Running and testing
| Technology | Purpose |
|------------|---------|
| Maven (wrapper included) | Build |
| Testcontainers | Tests against a real PostgreSQL |
| Docker | Containerization |
| Render | Hosting |

> **Note on email:** mail goes through the **Brevo HTTP API** because Render's free tier blocks outbound SMTP on port 587. SMTP is used as a fallback where it is configured.

---

## 🏗 Architecture

```
┌──────────────────────────────────────────────┐
│               Web app (React)                │
└──────────────────────┬───────────────────────┘
                       ▼ HTTPS
┌──────────────────────────────────────────────┐
│ Filters: CORS, body size limit, JWT          │
├──────────────────────────────────────────────┤
│ Controllers: profile, categories, accounts,  │
│ transactions, filter, excel, email,          │
│ health, Brevo webhook                        │
├──────────────────────────────────────────────┤
│ Services: business rules, Excel, email,      │
│ scheduled jobs and the email queue           │
├──────────────────────────────────────────────┤
│ Spring Data JPA repositories                 │
└──────────────────────┬───────────────────────┘
                       ▼
┌──────────────────────────────────────────────┐
│ PostgreSQL: profile, tbl_categories,         │
│ accounts, transactions, account_entries,     │
│ email_jobs, shedlock, rate_limit             │
└──────────────────────────────────────────────┘
```

---

## 🚀 Quick Start

### Prerequisites

- ☕ Java 21
- 🐘 PostgreSQL
- 🐳 Docker (for the tests, or to run in a container)

Maven is not needed; the wrapper is included.

### 1️⃣ Clone the Repository

```bash
git clone https://github.com/Lakshaya1008/Money-Manager-Project.git
cd Money-Manager-Project/Backend/moneymanager
```

### 2️⃣ Create Database

```sql
CREATE DATABASE moneymanager;
CREATE USER moneymanager_user WITH ENCRYPTED PASSWORD 'your_secure_password';
GRANT ALL PRIVILEGES ON DATABASE moneymanager TO moneymanager_user;
\c moneymanager
GRANT ALL ON SCHEMA public TO moneymanager_user;
```

### 3️⃣ Configure Environment Variables

<details>
<summary>🐧 Linux / macOS</summary>

```bash
export DATABASE_URL=jdbc:postgresql://localhost:5432/moneymanager
export DATABASE_USERNAME=moneymanager_user
export DATABASE_PASSWORD=your_secure_password
export JWT_SECRET=$(openssl rand -base64 32)
export BREVO_API_KEY=xkeysib-your-brevo-api-key
export BREVO_SENDER_EMAIL=noreply@yourdomain.com
export CORS_ALLOWED_ORIGINS=http://localhost:5173
export FRONTEND_URL=http://localhost:5173
export ACTIVATION_BASE_URL=http://localhost:5173
```
</details>

<details>
<summary>🪟 Windows PowerShell</summary>

```powershell
$env:DATABASE_URL="jdbc:postgresql://localhost:5432/moneymanager"
$env:DATABASE_USERNAME="moneymanager_user"
$env:DATABASE_PASSWORD="your_secure_password"
$env:JWT_SECRET=""   # paste the output of: openssl rand -base64 32
$env:BREVO_API_KEY="xkeysib-your-brevo-api-key"
$env:BREVO_SENDER_EMAIL="noreply@yourdomain.com"
$env:CORS_ALLOWED_ORIGINS="http://localhost:5173"
$env:FRONTEND_URL="http://localhost:5173"
$env:ACTIVATION_BASE_URL="http://localhost:5173"
```
</details>

### 4️⃣ Build and Run

```bash
# Linux / macOS
sh ./mvnw spring-boot:run

# Windows
.\mvnw.cmd spring-boot:run
```

Flyway creates the tables on the first start.

### 5️⃣ Verify Installation

```bash
curl http://localhost:8081/api/v1.0/health
# {"status":"UP","app":"Money Manager","timestamp":"..."}
```

The API runs at `http://localhost:8081/api/v1.0`. Without a Brevo key or SMTP settings it starts, but cannot send activation emails.

---

## 🔐 Environment Variables

| Variable | Required | Default | Description |
|----------|:--------:|---------|-------------|
| **Database** ||||
| `DATABASE_URL` | ✅ | — | PostgreSQL JDBC connection URL |
| `DATABASE_USERNAME` | ✅ | — | Database username |
| `DATABASE_PASSWORD` | ✅ | — | Database password |
| `DB_POOL_SIZE` | ❌ | `10` (`20` in prod) | Maximum connection pool size |
| `DB_MIN_IDLE` | ❌ | `5` (`10` in prod) | Minimum idle connections |
| `JPA_DDL_AUTO` | ❌ | `validate` | Hibernate schema mode — use `validate` in production |
| **JWT** ||||
| `JWT_SECRET` | ✅ | — | Signing secret (min 32 chars). Generate: `openssl rand -base64 32` |
| `JWT_EXPIRATION_MINUTES` | ❌ | `15` | Access token validity; the refresh cookie lasts 30 days |
| **Email — Brevo HTTP API** ||||
| `BREVO_API_KEY` | For email | — | Brevo API key (`xkeysib-...`) from your Brevo dashboard |
| `BREVO_SENDER_EMAIL` | For email | — | Verified sender email in Brevo |
| `BREVO_SENDER_NAME` | ❌ | `Money Manager` | Display name on outgoing emails |
| `BREVO_REMINDER_SENDER_EMAIL` | ❌ | `BREVO_SENDER_EMAIL` | Address for the daily reminder and daily report, so unsubscribing does not block password resets |
| `BREVO_REPORT_SENDER_EMAIL` | ❌ | `BREVO_SENDER_EMAIL` | Address for the Excel files a user asks for |
| `BREVO_WEBHOOK_TOKEN` | ❌ | — | Must match the `X-Webhook-Token` header set on the Brevo webhook; empty refuses all calls |
| `EMAIL_USE_API` | ❌ | `false` (`true` in prod) | Send through Brevo's API; keep `true` on Render |
| **Email — SMTP fallback** ||||
| `MAIL_HOST`, `MAIL_PORT` | ❌ | `smtp.gmail.com` (`smtp.example.com` in prod), `587` | SMTP server |
| `MAIL_USERNAME`, `MAIL_PASSWORD` | ❌ | — | SMTP sign-in |
| `MAIL_FROM` | ❌ | `noreply@moneymanager.app` | SMTP sender address |
| **Application URLs** ||||
| `TURNSTILE_SECRET_KEY` | ❌ | — | Cloudflare Turnstile secret; turns the check on. Set the frontend site key first |
| `CORS_ALLOWED_ORIGINS` | In production | localhost in development | Comma-separated frontend origins |
| `FRONTEND_URL` | In production | `http://localhost:5173` in development | Frontend address used in emails |
| `ACTIVATION_BASE_URL` | In production | `http://localhost:5173` in development | Frontend address used in activation and reset links |
| **Server** ||||
| `SERVER_PORT` | ❌ | `8081` | Application port |
| `CLIENT_IP_HEADER` | ❌ | `CF-Connecting-IP` (prod) | Header the proxy sets with the visitor's address, for attempt limits |
| `LOG_LEVEL_ROOT` | ❌ | `INFO` | Root logging level |
| `LOG_LEVEL_APP` | ❌ | `INFO` | Application logging level |

---

## 📚 API Reference

**Base URL:** `https://your-api.render.com/api/v1.0`

### Public Endpoints (no token required)

| Method | Endpoint | Description |
|:------:|----------|-------------|
| `GET` | `/health`, `/status` | Health check; `503` if the database is unreachable |
| `POST` | `/register` | Register a new account |
| `POST` | `/activate` | Activate with `{token, password}` from the email link |
| `POST` | `/resend-activation` | Send a new activation link |
| `POST` | `/login` | Sign in and receive a JWT and the refresh cookie |
| `POST` | `/refresh` | New JWT and refresh cookie, from the cookie |
| `POST` | `/logout` | End this browser's refresh cookie |
| `POST` | `/forgot-password` | Send a password reset email |
| `POST` | `/reset-password` | Reset the password with `{token, newPassword}` |
| `POST` | `/unsubscribe` | Turn reminder and report emails off with `{token}` from an email |
| `POST` | `/brevo/events` | Brevo unsubscribe webhook, with `X-Webhook-Token` |

When `TURNSTILE_SECRET_KEY` is set, `/register`, `/forgot-password` and `/resend-activation` also need an `X-Captcha-Token` header.

### Protected Endpoints (Bearer token required)

| Method | Endpoint | Description |
|:------:|----------|-------------|
| **Profile** |||
| `GET` | `/profile` | Get the current user |
| `PUT` | `/profile` | Update name, photo, `remindersEnabled` or `reportsEnabled` |
| `PUT` | `/profile/update-name` | Change name |
| `PUT` | `/profile/change-password` | Change password; returns a new token |
| **Categories** |||
| `GET` | `/categories` | All categories |
| `GET` | `/categories/{type}` | By type (`INCOME` or `EXPENSE`) |
| `POST` | `/categories` | Create a category |
| `PUT` | `/categories/{id}` | Update a category |
| `DELETE` | `/categories/{id}` | Delete a category that has no entries |
| **Entries and accounts** |||
| `GET` | `/accounts` | Your accounts, their balances, cards and UPI IDs |
| `POST` | `/accounts` | Add a cash, bank, wallet or card account (30 at most) |
| `PUT` | `/accounts/{id}` | Change name, last 4 digits, credit limit or today's balance |
| `DELETE` | `/accounts/{id}` | Close an account with entries, or remove an unused one; not the default |
| `POST` | `/accounts/{id}/default` | Use it for new entries |
| `POST` | `/accounts/{id}/payment-methods` | Add a debit card (last 4 digits only) or UPI ID |
| `DELETE` | `/payment-methods/{id}` | Remove one |
| **Standing instructions** |||
| `GET`, `POST` | `/recurring` | List, or add one (100 at most); entries are added monthly, just after midnight IST |
| `PUT`, `DELETE` | `/recurring/{id}` | Change future entries, or delete (past entries stay) |
| `POST` | `/recurring/{id}/pause`, `/resume` | Stop for now, or start again |
| `POST` | `/recurring/{id}/confirm`, `/skip` | `dueDate` and, to record, `amount` of a bill that asks |
| `GET` | `/insights/safe-to-spend` | What can be spent today; set `payday` (1 to 31) and `monthlySavingsTarget` with `PUT /profile` |
| `GET` | `/insights/cash-flow?days=30` | Estimate for the next 7, 30 or 90 days; a card's bill needs `statementDay` and `dueDay` on the account |
| `GET` | `/insights/subscriptions` | Same shop, about the same amount, about a month apart, 3 times running |
| `POST` | `/insights/subscriptions/dismiss` | `name` of one to stop suggesting |
| `POST` | `/messages/parse` | `text` of one bank or UPI message; not stored or logged; one with an OTP is refused |
| `POST` | `/imports` | `accountId`, `fileHash` (SHA-256 of the file); a file can be imported once |
| `POST` | `/imports/{id}/rows` | Up to 100 rows: `line`, `date`, `amount` (below 0 is money out), `description`, `referenceNo` |
| `GET` | `/imports/{id}` | Each row as `NEW`, `MATCHED` or `UNCLEAR` |
| `POST` | `/imports/{id}/confirm` | `rows`: `id` and `categoryId` of those to add, all or none |
| `POST` | `/transactions` | Add `income`, `expense` or `transfer` (with `toAccountId`); a `requestKey` sent twice saves once |
| `PUT` | `/transactions/{id}` | Change only what is sent |
| `DELETE` | `/transactions/{id}` | Delete an entry |
| `POST` | `/filter` | Search by `type` (or all) and `accountId`; `page` from 0, `size` up to 500 (default 100) |
| **Excel** |||
| `GET` | `/excel/download/income` | This month's income |
| `GET` | `/excel/download/expense` | This month's expenses |
| `GET` | `/excel/download/full` | Income and expenses on one sheet; optional `startDate`, `endDate`, `keyword` |
| `GET` | `/excel/download/filtered` | One `type`; optional dates, `keyword`, `sortField`, `sortOrder` |
| `POST` | `/email/income-excel` | Email this month's income |
| `POST` | `/email/expense-excel` | Email this month's expenses |
| `POST` | `/email/full-excel` | Email the full report; same options as the download |

Report dates in the query string are date and time, for example `2026-01-01T00:00:00`. Without dates, every entry is included. Report emails are limited to 5 in 15 minutes and 10 a day.

### Example Requests

<details>
<summary>📝 Register User</summary>

```bash
curl -X POST https://your-api.render.com/api/v1.0/register \
  -H "Content-Type: application/json" \
  -d '{
    "fullName": "John Doe",
    "email": "john@example.com",
    "password": "securePass123"
  }'
```

**Response:** `201` with `"message": "Check your email to finish signing up."`
</details>

<details>
<summary>🔑 Login</summary>

```bash
curl -X POST https://your-api.render.com/api/v1.0/login \
  -H "Content-Type: application/json" \
  -d '{
    "email": "john@example.com",
    "password": "securePass123"
  }'
```

**Response:**
```json
{
  "token": "eyJhbGciOiJIUzI1NiIs...",
  "id": 1,
  "fullName": "John Doe",
  "email": "john@example.com",
  "profileImageUrl": null,
  "createdAt": "2026-01-01T10:00:00",
  "updatedAt": "2026-01-01T10:00:00"
}
```
</details>

<details>
<summary>💵 Add an entry</summary>

```bash
curl -X POST https://your-api.render.com/api/v1.0/transactions \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -d '{
    "type": "income",
    "name": "Monthly Salary",
    "amount": 5000.00,
    "categoryId": 1,
    "date": "2026-02-01",
    "icon": "💰"
  }'
```
</details>

<details>
<summary>🔍 Filter Transactions</summary>

```bash
curl -X POST https://your-api.render.com/api/v1.0/filter \
  -H "Content-Type: application/json" \
  -H "Authorization: Bearer YOUR_JWT_TOKEN" \
  -d '{
    "type": "expense",
    "startDate": "2026-01-01",
    "endDate": "2026-01-31",
    "keyword": "food",
    "sortField": "amount",
    "sortOrder": "desc",
    "page": 0,
    "size": 100
  }'
```
</details>

### Error Response Format

All errors follow a consistent structure:

```json
{
  "timestamp": "2026-01-01T10:00:00",
  "status": 400,
  "error": "Bad Request",
  "errorCode": "VALIDATION_ERROR",
  "message": "Validation failed: email: Email is required"
}
```

---

## 🐳 Docker Deployment

### Build Image

```bash
docker build -t money-manager:latest .
```

### Run Container

```bash
docker run -d \
  --name money-manager \
  -p 8081:8081 \
  -e DATABASE_URL=jdbc:postgresql://host.docker.internal:5432/moneymanager \
  -e DATABASE_USERNAME=your_username \
  -e DATABASE_PASSWORD=your_password \
  -e JWT_SECRET="$(openssl rand -base64 32)" \
  -e BREVO_API_KEY=xkeysib-your-api-key \
  -e BREVO_SENDER_EMAIL=noreply@yourapp.com \
  -e EMAIL_USE_API=true \
  -e CORS_ALLOWED_ORIGINS=https://your-frontend.com \
  -e FRONTEND_URL=https://your-frontend.com \
  -e ACTIVATION_BASE_URL=https://your-frontend-domain.com \
  money-manager:latest
```

### Using Environment File

```bash
docker run -d \
  --name money-manager \
  -p 8081:8081 \
  --env-file .env \
  money-manager:latest
```

### Health Check

```bash
# Check container status
docker ps

# Check health
docker inspect --format='{{.State.Health.Status}}' money-manager

# View logs
docker logs -f money-manager
```

---

## 📁 Project Structure

```
moneymanager/
├── src/
│   ├── main/
│   │   ├── java/in/lakshayajain/moneymanager/
│   │   │   ├── MoneymanagerApplication.java    # Entry point
│   │   │   ├── config/                         # Security, CORS, errors, scheduling, time zone
│   │   │   ├── controller/                     # REST endpoints
│   │   │   ├── service/                        # Business logic, email, Excel
│   │   │   ├── repository/                     # Spring Data JPA queries
│   │   │   ├── entity/                         # Table mappings
│   │   │   ├── dto/                            # Request and response shapes
│   │   │   ├── exception/                      # Custom exceptions
│   │   │   ├── security/                       # JWT filter, rate limits, captcha, body size
│   │   │   └── util/                           # JWT, email layout, date ranges, unsubscribe links
│   │   └── resources/
│   │       ├── db/migration/                   # Flyway migrations
│   │       ├── stamp.png                       # Stamp at the top of Excel files
│   │       ├── application.properties          # Base config
│   │       └── application-prod.properties     # Production overrides
│   └── test/                                   # API, upgrade and unit tests
├── .env.example
├── Dockerfile
├── pom.xml
└── README.md
```

---

## 🔒 Security

### Implemented Measures

| Measure | Implementation |
|---------|----------------|
| 🔑 Authentication | Stateless JWT with a token version, so a password change or reset ends other sessions |
| 🔐 Password storage | BCrypt; never stored or returned in plain text |
| 🔗 Email links | Reset tokens are stored hashed and work for 1 hour; activation links work for 24 hours and need the password |
| 🌐 CORS | Allowed origins list |
| 🛡️ SQL injection | Parameterized queries |
| 📝 Input validation | Server-side |
| 🚫 Error exposure | Generic messages; no stack traces |
| 👤 Data isolation | Data is read and changed only for the signed-in user |
| 📧 Account privacy | Sign-up, sign-in, forgot password and resend do not reveal whether an email is registered |
| ⏱️ Attempt limits | Sign-in, password change, activation, the forms that send email and report emails |
| 📦 Size limits | 64 KB request bodies; 10,000 entries of each type and 200 categories per user |

### Recommendations

1. **Generate a strong JWT secret** (example secrets once published in this repository are refused at startup):
   ```bash
   openssl rand -base64 32
   ```
2. **Use HTTPS in production**
3. **Never commit secrets**
4. **Keep `JPA_DDL_AUTO=validate`** and change the database through Flyway

---

## 🤝 Contributing

1. Fork the repository
2. Create your feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

---

## Database changes

Flyway applies the files in `src/main/resources/db/migration` when the app starts. A database that already has tables is treated as version 1. Add a new file for every change; never edit one that has been applied.

## API documentation

With the app running locally, open `http://localhost:8081/api/v1.0/swagger-ui.html`. It is turned off in production.

## Tests

`sh ./mvnw test` (Windows: `.\mvnw.cmd test`) needs Docker, which it uses to start a temporary PostgreSQL.
