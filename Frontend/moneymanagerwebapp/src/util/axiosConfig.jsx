import axios from "axios";
import toast from "react-hot-toast";
import {deletesSettled} from "./deletes.js";
import {turnSettled} from "./pageTurn.js";
import {BASE_URL} from "./apiEndpoints.js";
import {renewer} from "./renew.js";
import {noteSessionRanOut} from "./session.js";

const axiosConfig = axios.create({
    baseURL: BASE_URL,
    timeout: 60000, // the free server can take up to a minute to wake
    withCredentials: true, // the refresh cookie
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

// Plain axios: this request must not go through the interceptors that call it.
export const renew = renewer({
    storage: localStorage,
    locks: navigator.locks,
    post: async () => (await axios.post(`${BASE_URL}/refresh`, null, {withCredentials: true, timeout: 60000})).data.token,
});

const endSession = () => {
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
};

// ─── Response interceptor — renew a run-out sign-in, or end it ──────────────
axiosConfig.interceptors.response.use(
    (response) => response,
    async (error) => {
        const {config, response} = error;
        // The status, not errorCode: a refused download answers with a Blob. A wrong password is also a 401.
        // inLock: sent while holding the renewal lock, so renewing here would wait on itself
        if (response?.status !== 401 || config.url.endsWith("/login") || config.inLock) return Promise.reject(error);
        const sent = config.headers.Authorization?.slice("Bearer ".length);
        if (sent && !config.renewed) {
            try {
                if (await renew(sent)) return axiosConfig({...config, renewed: true});
            } catch (e) {
                // server asleep or offline: stay signed in
                if (e.response?.status !== 401) return Promise.reject(e);
            }
        }
        endSession();
        return Promise.reject(error);
    }
);

export default axiosConfig;
