export const BASE_URL = import.meta.env.VITE_API_BASE_URL || "http://localhost:8081/api/v1.0";

export const API_ENDPOINTS = {
    // ─── Auth (public) ──────────────────────────────────────────────
    REGISTER:           `${BASE_URL}/register`,
    LOGIN:              `${BASE_URL}/login`,
    LOGOUT:             `${BASE_URL}/logout`,
    ACTIVATE:           `${BASE_URL}/activate`,
    FORGOT_PASSWORD:    `${BASE_URL}/forgot-password`,
    RESET_PASSWORD:     `${BASE_URL}/reset-password`,
    RESEND_ACTIVATION:  `${BASE_URL}/resend-activation`,
    UNSUBSCRIBE:        `${BASE_URL}/unsubscribe`,

    // ─── Profile (protected) ────────────────────────────────────────
    GET_USER_INFO:      `${BASE_URL}/profile`,
    UPDATE_PROFILE:     `${BASE_URL}/profile`,
    UPDATE_NAME:        `${BASE_URL}/profile/update-name`,
    CHANGE_PASSWORD:    `${BASE_URL}/profile/change-password`,

    // ─── Categories ─────────────────────────────────────────────────
    GET_ALL_CATEGORIES:   `${BASE_URL}/categories`,
    GET_CATEGORY_BY_TYPE: (type) => `${BASE_URL}/categories/${type}`,
    ADD_CATEGORY:         `${BASE_URL}/categories`,
    UPDATE_CATEGORY:      (id) => `${BASE_URL}/categories/${id}`,
    DELETE_CATEGORY:      (id) => `${BASE_URL}/categories/${id}`,

    // ─── Entries and accounts ───────────────────────────────────────
    TRANSACTIONS: `${BASE_URL}/transactions`,
    TRANSACTION:  (id) => `${BASE_URL}/transactions/${id}`,
    ACCOUNTS:     `${BASE_URL}/accounts`,
    ACCOUNT:         (id) => `${BASE_URL}/accounts/${id}`,
    ACCOUNT_DEFAULT: (id) => `${BASE_URL}/accounts/${id}/default`,
    PAYMENT_METHODS: (accountId) => `${BASE_URL}/accounts/${accountId}/payment-methods`,
    PAYMENT_METHOD:  (id) => `${BASE_URL}/payment-methods/${id}`,

    // ─── Standing instructions ──────────────────────────────────────
    SAFE_TO_SPEND: `${BASE_URL}/insights/safe-to-spend`,
    CASH_FLOW:     `${BASE_URL}/insights/cash-flow`,
    SUBSCRIPTIONS: `${BASE_URL}/insights/subscriptions`,
    PARSE_MESSAGE: `${BASE_URL}/messages/parse`,
    IMPORTS:       `${BASE_URL}/imports`,
    RECURRING:     `${BASE_URL}/recurring`,
    RECURRING_ONE: (id) => `${BASE_URL}/recurring/${id}`,

    // ─── Filter ─────────────────────────────────────────────────────
    APPLY_FILTERS: `${BASE_URL}/filter`,

    // ─── Excel download ─────────────────────────────────────────────
    DOWNLOAD_INCOME_EXCEL:    `${BASE_URL}/excel/download/income`,
    DOWNLOAD_EXPENSE_EXCEL:   `${BASE_URL}/excel/download/expense`,
    DOWNLOAD_FULL_REPORT:     `${BASE_URL}/excel/download/full`,
    DOWNLOAD_FILTERED_REPORT: `${BASE_URL}/excel/download/filtered`,

    // ─── Email reports ──────────────────────────────────────────────
    EMAIL_INCOME_EXCEL:  `${BASE_URL}/email/income-excel`,
    EMAIL_EXPENSE_EXCEL: `${BASE_URL}/email/expense-excel`,
    EMAIL_FULL_EXCEL:    `${BASE_URL}/email/full-excel`,

    // ─── Health ─────────────────────────────────────────────────────
    HEALTH: `${BASE_URL}/health`,

    // ─── Cloudinary ─────────────────────────────────────────────────
    UPLOAD_IMAGE: `https://api.cloudinary.com/v1_1/${import.meta.env.VITE_CLOUDINARY_CLOUD_NAME}/image/upload`,
};