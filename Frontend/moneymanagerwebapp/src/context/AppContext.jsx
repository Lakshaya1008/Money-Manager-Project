import { createContext, useCallback, useContext, useEffect, useState } from "react";
import PropTypes from "prop-types";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {forgetSessionRanOut, noteSessionRanOut} from "../util/session.js";

// eslint-disable-next-line react-refresh/only-export-components
export const AppContext = createContext(null);

// Ends the cookie after a sign-out, and is tried again until the server has heard: signing out offline still counts.
// Under the renewal lock, so that the cookie a renewal under way sets is the one ended. keepalive: the tab may close.
const SIGN_OUT = "signOutPending";
const endCookie = () => navigator.locks.request("renew", async () => {
    if (!localStorage.getItem(SIGN_OUT) || localStorage.getItem("token")) return;
    const response = await fetch(API_ENDPOINTS.LOGOUT, {method: "POST", credentials: "include", keepalive: true});
    if (response.ok) localStorage.removeItem(SIGN_OUT);
}).catch(() => {});

export const AppContextProvider = ({ children }) => {
    // A run-out access token still counts: the first request renews it from the refresh cookie.
    const [token, setToken] = useState(() => {
        const saved = localStorage.getItem("token");
        if (saved) forgetSessionRanOut(); // signed in, perhaps from another tab
        return saved;
    });

    const [user, setUser] = useState(() => {
        const stored = localStorage.getItem("user");
        try { return stored ? JSON.parse(stored) : null; }
        catch { return null; }
    });

    // Signing out or switching account in another tab reloads this one, so it cannot keep showing the old data.
    useEffect(() => {
        const onStorage = (event) => {
            if (event.key !== "user" || !event.oldValue) return;
            const before = JSON.parse(event.oldValue).id;
            const after = event.newValue ? JSON.parse(event.newValue).id : null;
            if (before !== after) window.location.reload();
        };
        window.addEventListener("storage", onStorage);
        return () => window.removeEventListener("storage", onStorage);
    }, []);

    // FIXED: wrapped in useCallback so these functions have stable references.
    // Without useCallback, every re-render of AppContextProvider creates new
    // function objects. useUser.jsx has [user, updateUser, clearUser, navigate]
    // in its useEffect dependency array — new references on every render caused
    // the effect to re-fire, triggering redundant GET /profile API calls.
    const login = useCallback((userData, jwtToken) => {
        forgetSessionRanOut();
        setUser(userData);
        setToken(jwtToken);
        localStorage.setItem("user", JSON.stringify(userData));
        localStorage.setItem("token", jwtToken);
        localStorage.removeItem(SIGN_OUT);
    }, []);

    const updateUser = useCallback((updatedUser) => {
        // A reply that arrives after signing out, or after another account signed in, is dropped.
        const stored = JSON.parse(localStorage.getItem("user") || "null");
        if (!localStorage.getItem("token") || (stored && stored.id !== updatedUser.id)) return;
        setUser(updatedUser);
        localStorage.setItem("user", JSON.stringify(updatedUser));
    }, []);

    const clearUser = useCallback(() => {
        setUser(null);
        setToken(null);
        localStorage.removeItem("user");
        localStorage.removeItem("token");
        localStorage.setItem(SIGN_OUT, "1");
        endCookie();
    }, []);

    useEffect(() => {
        endCookie();
        window.addEventListener("online", endCookie);
        return () => window.removeEventListener("online", endCookie);
    }, []);

    // Signing out because the sign-in ran out, which the sign-in page then says.
    const expireSession = useCallback(() => {
        clearUser();
        noteSessionRanOut();
    }, [clearUser]);

    // The server refused the sign-in on a page that stays put (see axiosConfig).
    useEffect(() => {
        window.addEventListener("session-ended", expireSession);
        return () => window.removeEventListener("session-ended", expireSession);
    }, [expireSession]);

    return (
        <AppContext.Provider value={{ user, token, login, updateUser, clearUser }}>
            {children}
        </AppContext.Provider>
    );
};

AppContextProvider.propTypes = {
    children: PropTypes.node.isRequired,
};

// eslint-disable-next-line react-refresh/only-export-components
export const useAppContext = () => useContext(AppContext);