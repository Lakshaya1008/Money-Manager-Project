import { useEffect, useRef } from "react";
import PropTypes from "prop-types";

const SITE_KEY = import.meta.env.VITE_TURNSTILE_SITE_KEY;
const SCRIPT = "https://challenges.cloudflare.com/turnstile/v0/api.js?render=explicit";

// Cloudflare's "are you human" box. Shows nothing until a site key is configured.
// A token works once: give the component a new `key` after each send.
const Turnstile = ({ onToken }) => {
    const box = useRef(null);

    useEffect(() => {
        if (!SITE_KEY) return;
        let widget;
        const render = () => {
            if (widget !== undefined || !window.turnstile || !box.current) return;
            widget = window.turnstile.render(box.current, {
                sitekey: SITE_KEY,
                callback: onToken,
                "expired-callback": () => onToken(""),
                "error-callback": () => onToken(""),
            });
        };
        let script = document.querySelector(`script[src="${SCRIPT}"]`);
        if (!script) {
            script = document.createElement("script");
            script.src = SCRIPT;
            document.head.appendChild(script);
        }
        script.addEventListener("load", render);
        render();
        return () => {
            script.removeEventListener("load", render);
            if (widget !== undefined) window.turnstile.remove(widget);
            onToken("");
        };
    }, [onToken]);

    return SITE_KEY ? <div ref={box} className="flex justify-center" /> : null;
};

Turnstile.propTypes = { onToken: PropTypes.func.isRequired };

export default Turnstile;
