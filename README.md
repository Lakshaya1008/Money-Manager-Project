<p align="center">
  <h1 align="center">💰 Money Manager</h1>
  <p align="center">
    Record what you earn and spend, and keep the balance like a bank passbook
    <br />
    <strong>React 19 + Vite</strong> frontend · <strong>Spring Boot 4.2 + Java 21</strong> backend · <strong>PostgreSQL</strong> database
  </p>
</p>

<p align="center">
  <img src="https://img.shields.io/badge/Java-21-orange?style=for-the-badge&logo=openjdk" alt="Java 21" />
  <img src="https://img.shields.io/badge/Spring%20Boot-4.2.1-green?style=for-the-badge&logo=springboot" alt="Spring Boot 4.2.1" />
  <img src="https://img.shields.io/badge/React-19-61DAFB?style=for-the-badge&logo=react" alt="React 19" />
  <img src="https://img.shields.io/badge/PostgreSQL-database-blue?style=for-the-badge&logo=postgresql" alt="PostgreSQL" />
  <img src="https://img.shields.io/badge/Backend-Render-46E3B7?style=for-the-badge&logo=render" alt="Render" />
  <img src="https://img.shields.io/badge/Frontend-Vercel-black?style=for-the-badge&logo=vercel" alt="Vercel" />
</p>

---

## 🚀 Live Demo

| | URL |
|---|---|
| 🌐 **Frontend** | [money.lakshayajain.dev](https://money.lakshayajain.dev) |
| ⚙️ **Backend API** | [api.money.lakshayajain.dev/api/v1.0](https://api.money.lakshayajain.dev/api/v1.0/health) |

> ⚠️ The backend is hosted on Render's free tier and can take up to a minute to wake on the first request.

---

## 📋 Table of Contents

- [Overview](#-overview)
- [Features](#-features)
- [Tech Stack](#-tech-stack)
- [Architecture](#-architecture)
- [Repository Structure](#-repository-structure)
- [Getting Started](#-getting-started)
- [Environment Variables](#-environment-variables)
- [API Reference](#-api-reference)
- [Security](#-security)
- [Deployment](#-deployment)
- [Tests and Checks](#-tests-and-checks)
- [License](#-license)

---

## 🎯 Overview

Money Manager is a personal income and expense tracker. You sign up, activate the account from an email link, and write entries in a passbook by typing one line such as `250 swiggy`. The passbook keeps a running balance, shows totals and charts, and gives Excel reports that you can download or have emailed to you.

---

## ✨ Features

### 📖 Passbook
- Quick entry from one line: `250 swiggy`, `+45000 salary`, `80 auto yesterday`
- Guesses whether it is income or spending, and the category; you can change both before saving
- Running balance on every entry, all-time balance and month-by-month totals
- Accounts for cash, banks, wallets and credit cards, with transfers between them, debit cards and UPI, and a tab per account
- Money lent and borrowed: a running figure for each person, a date to pay back by, and one button to settle up
- A fuller entry slip that writes the amount in words
- Standing instructions for rent, salary and bills, added each month and stamped in the passbook, with a reminder email before bills are due
- Edit entries, delete with a 5-second undo, undo a save
- A rubber-stamp animation on save and page turns between pages
- Charts for spending by category, and this month's spending and income

### 🔍 Statements
- Show income, expenses, transfers or all entries, for one account or all
- Search by name, filter by date range (with This month, Last month and This year), sort by date, amount or name
- Download what is shown as Excel
- Excel reports: this month's income, this month's expenses, or a full report for the chosen dates and search
- Each report can be downloaded or emailed to your own address; the buttons show progress
- Excel files carry the rupee stamp, Indian digit grouping and totals

### 🗂 Categories
- Default categories are created when an account is activated
- Add, edit and delete your own income and expense categories with emoji icons
- A category that still has entries cannot be deleted

### 🔐 Accounts
- Sign up with name, email and password; the account is activated from an email link (valid for 24 hours), and a new link can be requested from the sign-in page
- Forgot password: a reset link by email (valid for 1 hour)
- Changing or resetting the password signs out other devices
- Optional Cloudflare Turnstile check on sign-up, forgot password and resend

### 👤 Profile and About
- The profile opens like the first page of a passbook: account number, name, email and date of issue
- Upload a photo (Cloudinary) or choose a DiceBear avatar, change name and password
- Turn the daily reminder and the daily report on or off, each on its own
- An About page with the maker's stamp

### ⏰ Emails
- A reminder at 10 PM IST to add the day's entries
- A report at 6 AM IST for the previous day, with an Excel file, if there were entries
- These two are queued in the database and retried if sending fails; if the server was asleep at the scheduled time, they are queued when it wakes (a reminder only on the same evening)
- Stop them from the profile, the link in the email, or the mail app's Unsubscribe button

---

## 🛠 Tech Stack

### Frontend
| Technology | Purpose |
|---|---|
| React 19 | UI framework |
| Vite | Build tool and dev server |
| React Router v8 | Client-side routing |
| Tailwind CSS v4 | Styling |
| Axios | HTTP client with JWT interceptors |
| Recharts | Charts |
| GSAP | Page turn and save stamp animations |
| Lucide React | Icons |
| React Hot Toast | Notifications |
| emoji-picker-react | Category icons |

### Backend
| Technology | Purpose |
|---|---|
| Java 21 | Runtime |
| Spring Boot 4.2.1 | Application framework |
| Spring Security | Authentication and authorization |
| Spring Data JPA + Hibernate | Data access |
| PostgreSQL | Database |
| Flyway | Database migrations |
| JJWT | JWT tokens |
| Apache POI | Excel files |
| ShedLock | Scheduled jobs run on one instance only |
| Brevo HTTP API (SMTP fallback) | Email |
| springdoc | Swagger UI in development |
| Docker | Containerization |

> **Why Brevo's HTTP API?** Render's free tier blocks outbound SMTP on port 587.

---

## 🏗 Architecture

```
┌─────────────────────────────────────────┐
│        React Frontend (Vercel)          │
│  Axios → JWT interceptors → API calls   │
└────────────────────┬────────────────────┘
                     │ HTTPS
                     ▼
┌─────────────────────────────────────────┐
│      Spring Boot Backend (Render)       │
│  Security filters → REST controllers    │
│  → services → Spring Data JPA           │
│  Scheduled jobs → email queue → Brevo   │
└────────────────────┬────────────────────┘
                     ▼
┌─────────────────────────────────────────┐
│           PostgreSQL Database           │
│  profile, tbl_categories, accounts,     │
│  transactions, account_entries, ...     │
│  email_jobs, shedlock, rate_limit       │
└─────────────────────────────────────────┘
```

---

## 📁 Repository Structure

```
Money-Manager-Project/
├── .github/                      # CI, CodeQL and Dependabot
├── Frontend/
│   └── moneymanagerwebapp/       # React + Vite application
│       ├── public/
│       ├── src/
│       │   ├── components/
│       │   ├── pages/
│       │   ├── context/          # Signed-in user (AppContext)
│       │   ├── hooks/
│       │   └── util/             # API endpoints, Axios, passbook logic, checks
│       ├── vercel.json
│       ├── vite.config.js
│       └── package.json
│
└── Backend/
    └── moneymanager/             # Spring Boot application
        ├── src/main/java/in/lakshayajain/moneymanager/
        │   ├── config/           # Security, CORS, errors, scheduling, time zone
        │   ├── controller/       # REST endpoints
        │   ├── service/          # Business logic, email, Excel
        │   ├── repository/       # JPA repositories
        │   ├── entity/           # Table mappings
        │   ├── dto/              # Request and response shapes
        │   ├── exception/
        │   ├── security/         # JWT filter, rate limits, captcha
        │   └── util/             # JWT, email layout, date ranges, unsubscribe links
        ├── src/main/resources/
        │   ├── db/migration/     # Flyway migrations
        │   ├── application.properties
        │   └── application-prod.properties
        ├── src/test/
        ├── .env.example
        ├── Dockerfile
        └── pom.xml
```

---

## ⚙️ Getting Started

### Prerequisites

- Java 21
- Node.js 22.22 or newer
- PostgreSQL (the tests run on 16)
- Docker (for the backend tests)

Maven is not needed; the wrapper is included.

### 1. Clone

```bash
git clone https://github.com/Lakshaya1008/Money-Manager-Project.git
cd Money-Manager-Project
```

### 2. Database Setup

```sql
CREATE DATABASE moneymanager;
CREATE USER moneymanager_user WITH ENCRYPTED PASSWORD 'your_password';
GRANT ALL PRIVILEGES ON DATABASE moneymanager TO moneymanager_user;
\c moneymanager
GRANT ALL ON SCHEMA public TO moneymanager_user;
```

The tables are created by Flyway when the backend starts.

### 3. Backend

```bash
cd Backend/moneymanager

# Set the environment variables (see below), then run.
# Linux / macOS
sh ./mvnw spring-boot:run

# Windows
.\mvnw.cmd spring-boot:run
```

The backend starts at `http://localhost:8081/api/v1.0`.

### 4. Frontend

In a second terminal, from the repository root:

```bash
cd Frontend/moneymanagerwebapp
```

Create `.env.local`:

```env
VITE_API_BASE_URL=http://localhost:8081/api/v1.0
VITE_CLOUDINARY_CLOUD_NAME=your_cloud_name
```

Then:

```bash
npm install
npm run dev
```

The frontend starts at `http://localhost:5173`.

---

## 🔐 Environment Variables

### Backend

| Variable | Required | Description |
|---|:---:|---|
| `DATABASE_URL` | ✅ | PostgreSQL JDBC URL |
| `DATABASE_USERNAME` | ✅ | Database username |
| `DATABASE_PASSWORD` | ✅ | Database password |
| `JWT_SECRET` | ✅ | Signing secret, at least 32 characters. Generate: `openssl rand -base64 32` |
| `BREVO_API_KEY` | For email | Brevo API key |
| `BREVO_SENDER_EMAIL` | For email | Verified sender in Brevo |
| `CORS_ALLOWED_ORIGINS` | In production | Comma-separated frontend origins |
| `FRONTEND_URL` | In production | Frontend address used in emails |
| `ACTIVATION_BASE_URL` | In production | Frontend address used in activation and reset links |

The rest (token lifetime, separate sender addresses, unsubscribe webhook, Turnstile, SMTP, pool size and logging) are listed in the [backend README](Backend/moneymanager/README.md#-environment-variables).

### Frontend

| Variable | Required | Description |
|---|:---:|---|
| `VITE_API_BASE_URL` | In production | Backend URL ending with `/api/v1.0` (default: `http://localhost:8081/api/v1.0`) |
| `VITE_CLOUDINARY_CLOUD_NAME` | For photo upload | Cloudinary cloud name |
| `VITE_CLOUDINARY_UPLOAD_PRESET` | ❌ | Unsigned upload preset (default: `moneymanager`) |
| `VITE_TURNSTILE_SITE_KEY` | ❌ | Cloudflare Turnstile site key. Set it before the backend's `TURNSTILE_SECRET_KEY`, or sign-up is refused |

> ⚠️ Never commit `.env` files.

---

## 📚 API Reference

**Base URL:** `/api/v1.0`. Request details and examples are in the [backend README](Backend/moneymanager/README.md#-api-reference).

### Public Endpoints

| Method | Endpoint | Description |
|:---:|---|---|
| `GET` | `/health`, `/status` | Health check, including the database |
| `POST` | `/register` | Create an account |
| `POST` | `/activate` | Activate with `{token, password}` from the email link |
| `POST` | `/resend-activation` | Send a new activation link |
| `POST` | `/login` | Sign in and receive a JWT and the refresh cookie |
| `POST` | `/refresh` | New JWT and refresh cookie, from the cookie |
| `POST` | `/logout` | End this browser's refresh cookie |
| `POST` | `/forgot-password` | Send a password reset email |
| `POST` | `/reset-password` | Reset the password with the token |
| `POST` | `/unsubscribe` | Turn reminder and report emails off with the token from an email |
| `POST` | `/brevo/events` | Brevo unsubscribe webhook (needs `X-Webhook-Token`) |

### Protected Endpoints *(Bearer token required)*

| Method | Endpoint | Description |
|:---:|---|---|
| `GET`, `PUT` | `/profile` | Read or update the profile |
| `PUT` | `/profile/update-name` | Change name |
| `PUT` | `/profile/change-password` | Change password |
| `GET`, `POST` | `/categories` | List or add categories |
| `GET` | `/categories/{type}` | `INCOME` or `EXPENSE` categories |
| `PUT`, `DELETE` | `/categories/{id}` | Edit or delete a category |
| `GET`, `POST` | `/accounts` | Your accounts with balances, or add one |
| `PUT`, `DELETE` | `/accounts/{id}` | Edit, or close an account |
| `POST` | `/accounts/{id}/default` | Use it for new entries |
| `POST` | `/accounts/{id}/payment-methods` | Add a debit card or UPI ID |
| `DELETE` | `/payment-methods/{id}` | Remove one |
| `GET`, `POST` | `/recurring` | Standing instructions, or add one |
| `PUT`, `DELETE` | `/recurring/{id}` | Change future entries, or delete (past entries stay) |
| `POST` | `/recurring/{id}/pause`, `/resume` | Stop for now, or start again |
| `POST` | `/recurring/{id}/confirm`, `/skip` | Record or skip a bill that asks for its amount |
| `GET` | `/insights/safe-to-spend` | What can be spent today, with every part of the sum |
| `GET` | `/insights/cash-flow?days=30` | Estimated money at the end of each of the next 7, 30 or 90 days |
| `GET` | `/insights/subscriptions` | Payments that come round each month |
| `POST` | `/insights/subscriptions/dismiss` | Hide one that is not a subscription |
| `POST` | `/messages/parse` | A draft entry from a pasted bank or UPI message; saves nothing |
| `POST`, `GET` | `/imports`, `/imports/{id}/rows`, `/imports/{id}` | Send a statement's rows and see which are new |
| `POST` | `/imports/{id}/confirm` | Add the picked rows as entries |
| `POST` | `/transactions` | Add income, an expense or a transfer; a `requestKey` sent twice saves once |
| `PUT`, `DELETE` | `/transactions/{id}` | Edit or delete an entry |
| `POST` | `/filter` | Search entries, in pages |
| `GET` | `/excel/download/income`, `/excel/download/expense` | This month's entries as `.xlsx` |
| `GET` | `/excel/download/full`, `/excel/download/filtered` | Report for chosen dates and search |
| `POST` | `/email/income-excel`, `/email/expense-excel`, `/email/full-excel` | Email a report to yourself |

---

## 🔒 Security

| Measure | How |
|---|---|
| Password storage | BCrypt; never returned in a response |
| Authentication | 15 minute JWT renewed by a one-time refresh token in an HttpOnly cookie; a password change ends other sessions |
| Authorization | Data is read and changed only for the signed-in user |
| Attempt limits | On sign-in, password change, activation, the forms that send email and report emails |
| Bot check | Optional Cloudflare Turnstile |
| Account privacy | Sign-up, sign-in, forgot password and resend do not reveal whether an email is registered |
| Request size | Bodies over 64 KB are refused |
| Errors | Generic messages; no stack traces |
| Framing | The frontend cannot be embedded in another site (Vercel headers) |

---

## 🚢 Deployment

### Backend → Render

1. Create a web service that builds `Backend/moneymanager/Dockerfile` (it runs the `prod` profile)
2. Set the backend environment variables
3. Leave `JPA_DDL_AUTO` unset (`validate`); Flyway applies database changes at startup

### Frontend → Vercel

1. Import the repository with `Frontend/moneymanagerwebapp` as the root directory
2. Set the frontend environment variables
3. Vercel builds `main` for production and gives other branches a preview

### Docker (Backend)

```bash
cd Backend/moneymanager
docker build -t money-manager:latest .
docker run -d -p 8081:8081 --env-file .env money-manager:latest
```

---

## ✅ Tests and Checks

```bash
# Backend, from Backend/moneymanager (needs Docker, for a temporary PostgreSQL)
sh ./mvnw verify

# Frontend, from Frontend/moneymanagerwebapp
npm run lint
npm run build
node src/util/passbook.check.js
node src/util/saveReport.check.js
node src/util/session.check.js
```

GitHub Actions runs the backend tests, the frontend build and lint, and a Docker build on pull requests and `main`. CodeQL scans pull requests and `main`, and runs weekly.

---

## 📄 License

This project is built for educational and demonstration purposes.
