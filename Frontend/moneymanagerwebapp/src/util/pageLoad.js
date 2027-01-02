// Pages are downloaded when first opened. A release renames those files, so a tab that was open before it
// asks for files that are gone. Loading the app again fetches the new ones.
const KEY = "page-reload-at";
export const RELOAD_ONCE_IN = 5 * 60 * 1000; // a file still missing after a reload is not asked for in a loop

const mayReload = (env, now) => {
    if (!env.navigator.onLine) return false; // offline, a reload would swap the app for the browser's error page
    try {
        if (now - Number(env.sessionStorage.getItem(KEY)) < RELOAD_ONCE_IN) return false;
        env.sessionStorage.setItem(KEY, String(now));
        return true;
    } catch {
        return false; // storage blocked: a reload could not be remembered, and might repeat for ever
    }
};

export function loadPage(load, env = window, now = Date.now()) {
    return load().catch((error) => {
        if (!mayReload(env, now)) throw error;
        env.location.reload();
        return new Promise(() => {}); // the page is going: "Loading…" stays until it does
    });
}
