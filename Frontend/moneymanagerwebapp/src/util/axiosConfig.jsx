import axios from "axios";
import toast from "react-hot-toast";
import {deletesSettled} from "./deletes.js";
import {turnSettled} from "./pageTurn.js";
import {noteSessionRanOut} from "./session.js";

const BASE_URL = import.meta.env.VITE_API_BASE_URL || "http://localhost:8081/api/v1.0";

const axiosConfig = axios.create({
    baseURL: BASE_URL,
    timeout: 60000, // the free server can take up to a minute to wake
    headers: {
        "Content-Type": "application/json",
    },
});

// ─── Request interceptor — attach JWT ───────────────────────────────────────
axiosConfig.interceptors.request.use(
    (config) => {
        const token = localStorage.getItem("token");
        if (token) {
            config.headers.Authorization = `Bearer ${token}`;
        }
        return config;
    },
    (error) => Promise.reject(error)
);

// A page opened right after an entry was deleted waits for that delete. A delete itself cannot wait: it is the one.
axiosConfig.interceptors.request.use(async (config) => {
    if (config.method !== "delete") await deletesSettled();
    return config;
});

// Tell the user why a request is slow while a sleeping server starts.
let pending = 0;
let slowTimer = null;
const requestStarted = () => {
    if (pending++ === 0) {
        slowTimer = setTimeout(() => toast.loading("Waking the server, this can take a minute…", {id: "waking"}), 5000);
    }
};
const requestEnded = () => {
    if (pending > 0 && --pending === 0) {
        clearTimeout(slowTimer);
        toast.dismiss("waking");
    }
};
axiosConfig.interceptors.request.use((config) => { requestStarted(); return config; });
axiosConfig.interceptors.response.use(
    (response) => { requestEnded(); return response; },
    (error) => { requestEnded(); return Promise.reject(error); }
);

// What arrives while a page is turning is handed on once it has landed, so drawing it cannot jolt the turn.
axiosConfig.interceptors.response.use(async (response) => { await turnSettled(); return response; });

// ─── Response interceptor — handle auth errors ──────────────────────────────
axiosConfig.interceptors.response.use(
    (response) => response,
    (error) => {
        const errorCode = error.response?.data?.errorCode;

        // Any auth token error → clear storage and redirect to login
        if (
            errorCode === "AUTH_TOKEN_MISSING" ||
            errorCode === "AUTH_TOKEN_INVALID" ||
            errorCode === "AUTH_TOKEN_EXPIRED"
        ) {
            if (localStorage.getItem("token")) noteSessionRanOut(); // not after signing out on purpose
            localStorage.removeItem("token");
            localStorage.removeItem("user");
            if (window.location.pathname === "/home") {
                // Anyone may read the home page: it stays, and goes back to offering Sign in.
                window.dispatchEvent(new Event("session-ended"));
            } else if (window.location.pathname !== "/login") {
                // Redirect to login (avoid import cycle with navigate)
                window.location.href = "/login";
            }
        }

        return Promise.reject(error);
    }
);

export default axiosConfig;