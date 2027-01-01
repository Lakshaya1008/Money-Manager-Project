import {useEffect} from "react";
import {useLocation} from "react-router";
import {useAppContext} from "../context/AppContext.jsx";
import {sessionEnded} from "../util/session.js";

// A tab left open can outlive its sign-in: that is noticed on the next page, or when the tab is looked at again.
export const useSessionWatch = () => {
    const {token, expireSession} = useAppContext();
    const {pathname} = useLocation();

    useEffect(() => {
        const check = () => {
            // judged by the saved token, or a newer sign-in from another tab would be signed out with the old one
            if (token && sessionEnded(localStorage.getItem("token") ?? token)) expireSession();
        };
        check();
        document.addEventListener("visibilitychange", check);
        return () => document.removeEventListener("visibilitychange", check);
    }, [token, pathname, expireSession]);
};
