// Run with: node src/util/pageLoad.check.js
import assert from "node:assert/strict";
import {readFileSync} from "node:fs";
import {loadPage, RELOAD_ONCE_IN} from "./pageLoad.js";

// stands in for the browser: counts reloads, and keeps what a tab keeps across them
const tab = ({onLine = true, storage = true} = {}) => {
    const kept = new Map(), env = {reloads: 0, navigator: {onLine}, location: {reload: () => env.reloads++}};
    Object.defineProperty(env, "sessionStorage", {get: () => {
        if (!storage) throw new Error("storage is blocked");
        return {getItem: (k) => kept.get(k) ?? null, setItem: (k, v) => kept.set(k, String(v))};
    }});
    return env;
};
const gone = () => Promise.reject(new TypeError("Failed to fetch dynamically imported module"));
const stillPending = (promise) => Promise.race([promise.then(() => false, () => false),
    new Promise((resolve) => setTimeout(() => resolve(true), 0))]);
const now = Date.parse("2027-01-01T06:00:00Z");

// a page that downloads is handed on, and nothing reloads
{
    const env = tab();
    assert.equal(await loadPage(() => Promise.resolve("page"), env, now), "page");
    assert.equal(env.reloads, 0);
}

// a file that is gone reloads the app once, and the page stays on "Loading…" meanwhile
{
    const env = tab();
    assert.equal(await stillPending(loadPage(gone, env, now)), true);
    assert.equal(env.reloads, 1);
    // still gone after that reload: no loop, the error screen gets it
    await assert.rejects(loadPage(gone, env, now + 2000), /dynamically imported/);
    assert.equal(env.reloads, 1);
    // a later release, much later, is reloaded for again
    assert.equal(await stillPending(loadPage(gone, env, now + RELOAD_ONCE_IN)), true);
    assert.equal(env.reloads, 2);
}

// offline, a reload would swap the app for the browser's own error page
{
    const env = tab({onLine: false});
    await assert.rejects(loadPage(gone, env, now), /dynamically imported/);
    assert.equal(env.reloads, 0);
}

// where nothing can be remembered, a reload could repeat for ever, so there is none
{
    const env = tab({storage: false});
    await assert.rejects(loadPage(gone, env, now), /dynamically imported/);
    assert.equal(env.reloads, 0);
}

// hosting: every page address gets the app, a missing built file gets "not found"
{
    const {rewrites} = JSON.parse(readFileSync(new URL("../../vercel.json", import.meta.url)));
    const app = (path) => rewrites.some((r) => r.destination === "/index.html" && new RegExp(`^${r.source}$`).test(path));
    for (const path of ["/", "/home", "/login", "/dashboard", "/activate", "/reset-password", "/assets-help"]) {
        assert.equal(app(path), true, path);
    }
    for (const path of ["/assets/Login-abc123.js", "/assets/index-abc123.css"]) {
        assert.equal(app(path), false, path);
    }
}

console.log("pageLoad check ok");
