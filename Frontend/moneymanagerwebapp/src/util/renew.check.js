// Run with: node src/util/renew.check.js
import assert from "node:assert/strict";
import {renewer} from "./renew.js";

// Runs the callbacks one after another, as the browser's lock of one name does.
let queue = Promise.resolve();
const locks = {request: (name, run) => (queue = queue.then(run, run))};
const store = (token) => {
    const values = new Map([["token", token]]);
    return {getItem: (k) => values.get(k) ?? null, setItem: (k, v) => values.set(k, v), removeItem: (k) => values.delete(k)};
};

let storage = store("old"), posts = 0;
const renew = renewer({storage, locks, post: async () => `new${++posts}`});
// two requests refused with the same token: the server is asked once, and both get its answer
assert.deepEqual(await Promise.all([renew("old"), renew("old")]), ["new1", "new1"]);
assert.equal(posts, 1);

// signing out while the server answers leaves the browser signed out
storage = store("old");
const late = renewer({storage, locks, post: async () => { storage.removeItem("token"); return "new"; }});
assert.equal(await late("old"), null);
assert.equal(storage.getItem("token"), null);

// a refused renewal is passed on, and the next one is still tried
storage = store("old");
const refused = renewer({storage, locks, post: async () => { throw new Error("401"); }});
await assert.rejects(refused("old"), /401/);
assert.equal(storage.getItem("token"), "old");
console.log("renew check ok");
