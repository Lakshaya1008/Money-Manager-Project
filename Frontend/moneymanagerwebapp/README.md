# 💰 Money Manager — Frontend

The web app of Money Manager, built with **React 19**, **Vite** and **Tailwind CSS**. It records income and expenses in a passbook, keeps the balance, and gives Excel reports.

---

## 🚀 Live Demo

[money.lakshayajain.dev](https://money.lakshayajain.dev)

---

## ✨ Features

### 📖 Passbook
- Quick entry from one line: `250 swiggy`, `+45000 salary`, `80 auto yesterday`
- Guesses the type and category; both can be changed before saving
- Running balance on each entry, all-time balance and month-by-month totals
- Edit, delete with a 5-second undo, undo a save
- Rubber-stamp animation on save and page turns between pages
- Charts for spending by category, and this month's spending and income

### 🔍 Statements
- Income, expenses or all entries
- Search by name, date range with This month, Last month and This year, sorting
- Download what is shown as Excel
- This month's income, this month's expenses and a full report, each downloaded or emailed, with progress on the button

### 🗂 Categories
- Add, edit and delete income and expense categories with emoji icons

### 🔐 Accounts
- Sign up, activate from the email link, ask for a new activation link from the sign-in page
- Forgot and reset password
- A sign-in that has run out is dropped, and protected pages go back to sign in

### 👤 Profile and About
- The first page of the passbook: account number, name, email, date of issue
- Photo upload (Cloudinary) or DiceBear avatar, name and password change
- Daily reminder and daily report emails, each on or off
- About page with the maker's stamp

---

## 🛠 Tech Stack

| Category | Technology |
|---|---|
| Framework | React 19 |
| Build Tool | Vite |
| Styling | Tailwind CSS v4 |
| Routing | React Router v8 |
| HTTP Client | Axios |
| State | React Context |
| Charts | Recharts |
| Animation | GSAP |
| Notifications | React Hot Toast |
| Icons | Lucide React |
| Media Upload | Cloudinary |
| Emoji Picker | emoji-picker-react |

---

## 📁 Project Structure

```
src/
├── components/
│   ├── Dashboard.jsx          # Layout of the signed-in pages
│   ├── Menubar.jsx            # Sidebar, or top bar on small screens
│   ├── Book.jsx               # The passbook's ruled entry list
│   ├── Summary.jsx            # Totals and charts
│   ├── SaveStamp.jsx          # Stamp shown on save
│   ├── PageTurn.jsx           # Links between passbook pages
│   ├── AuthCover.jsx          # Frame of the sign-in pages
│   ├── Turnstile.jsx          # Cloudflare "are you human" box
│   └── …                      # Forms, modals, category list, charts
├── context/
│   └── AppContext.jsx         # Signed-in user and token
├── hooks/
│   ├── useUser.jsx            # Loads the current user on protected pages
│   └── useSignedIn.js         # Whether a sign-in can still work
├── pages/
│   ├── LandingPage.jsx        # Public home page
│   ├── Login.jsx, Signup.jsx, Activate.jsx
│   ├── ForgotPassword.jsx, ResetPassword.jsx, Unsubscribe.jsx
│   ├── Passbook.jsx           # Entries, totals and charts
│   ├── Category.jsx
│   ├── Filter.jsx             # Statements and Excel reports
│   ├── Profile.jsx
│   └── About.jsx
├── util/
│   ├── apiEndpoints.js        # API addresses
│   ├── axiosConfig.jsx        # Axios with the token and error handling
│   ├── passbook.js            # Line parsing, balances, category guess
│   ├── passbookStore.js       # Passbook kept between pages
│   ├── deletes.js             # Deletes waiting for undo or the server
│   ├── saveReport.js          # Report download and its progress
│   ├── session.js             # Token expiry
│   ├── pageTurn.js            # Page turn animation
│   ├── *.check.js             # Checks run with Node
│   └── …
├── App.jsx                    # Routes
└── main.jsx                   # Entry point
```

---

## 🔒 API Integration

- Base URL from `VITE_API_BASE_URL`, default `http://localhost:8081/api/v1.0`
- Protected requests send `Authorization: Bearer <token>`
- The server's error response includes:
  ```json
  {
    "status": 400,
    "errorCode": "VALIDATION_ERROR",
    "message": "Readable error message"
  }
  ```
- `AUTH_TOKEN_MISSING`, `AUTH_TOKEN_INVALID` and `AUTH_TOKEN_EXPIRED` clear the stored sign-in and go to the sign-in page (the home page stays where it is)
- If a request takes more than 5 seconds, a message says the server is waking up

---

## 🔐 Routes

| Route | Type | Behaviour |
|---|---|---|
| `/` | Redirect | Passbook if signed in, otherwise `/home` |
| `/home` | Public | Home page |
| `/login`, `/signup` | Signed out only | Signed-in visitors go to the passbook |
| `/activate`, `/forgot-password`, `/reset-password`, `/unsubscribe` | Public | From email links, or the sign-in page |
| `/dashboard` | Protected | Passbook |
| `/category`, `/filter`, `/profile`, `/about` | Protected | Categories, Statements, Profile, About |
| `/income`, `/expense` | Redirect | Old addresses; go to the passbook |

---

## ⚙️ Getting Started

### Prerequisites
- Node.js 22.22 or newer
- npm
- The backend running (see the [backend README](../../Backend/moneymanager/README.md))

### Installation

```bash
git clone https://github.com/Lakshaya1008/Money-Manager-Project.git
cd Money-Manager-Project/Frontend/moneymanagerwebapp
npm install
```

Create `.env.local`:

```env
VITE_API_BASE_URL=http://localhost:8081/api/v1.0
VITE_CLOUDINARY_CLOUD_NAME=your_cloud_name
# Optional; the default is "moneymanager" (an unsigned preset)
VITE_CLOUDINARY_UPLOAD_PRESET=your_preset_name
# Optional; shows the Cloudflare Turnstile box
VITE_TURNSTILE_SITE_KEY=
```

```bash
npm run dev
```

The app runs at `http://localhost:5173`.

### Build and Checks

```bash
npm run build
npm run preview
npm run lint
node src/util/passbook.check.js
node src/util/saveReport.check.js
node src/util/session.check.js
```
