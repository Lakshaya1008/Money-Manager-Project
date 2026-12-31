import { createContext, useCallback, useContext, useEffect, useState } from "react";
import PropTypes from "prop-types";
import {sessionEnded} from "../util/session.js";

// eslint-disable-next-line react-refresh/only-export-components
export const AppContext = createContext(null);

export const AppContextProvider = ({ children }) => {
    // Read first: a sign-in that has run out is dropped before any page takes it for one.
    const [token, setToken] = useState(() => {
        const saved = localStorage.getItem("token");
        if (saved && sessionEnded(saved)) {
            localStorage.removeItem("token");
            localStorage.removeItem("user");
            return null;
        }
        return saved || null;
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
        setUser(userData);
        setToken(jwtToken);
        localStorage.setItem("user", JSON.stringify(userData));
        localStorage.setItem("token", jwtToken);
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
    }, []);

    // The server refused the sign-in on a page that stays put (see axiosConfig).
    useEffect(() => {
        window.addEventListener("session-ended", clearUser);
        return () => window.removeEventListener("session-ended", clearUser);
    }, [clearUser]);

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