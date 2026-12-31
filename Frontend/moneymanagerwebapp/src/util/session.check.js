// Run with: node src/util/session.check.js
import assert from "node:assert/strict";
import {Buffer} from "node:buffer";
import {sessionEnded} from "./session.js";

const part = (o) => Buffer.from(JSON.stringify(o)).toString("base64url");
const token = (payload) => `${part({alg: "HS256"})}.${part(payload)}.signature`;
const now = Date.parse("2026-12-31T06:00:00Z");
const seconds = now / 1000;

assert.equal(sessionEnded(token({sub: "a@b.test", exp: seconds + 60}), now), false); // still good
assert.equal(sessionEnded(token({sub: "a@b.test", exp: seconds - 1}), now), true); // ran out
assert.equal(sessionEnded(token({sub: "a@b.test", exp: seconds}), now), true); // runs out now
assert.equal(sessionEnded(token({sub: "zoë+?>@b.test", exp: seconds + 60}), now), false); // any characters in the name
assert.equal(sessionEnded(token({sub: "a@b.test"}), now), true); // no date: the server never issues this
assert.equal(sessionEnded("not-a-token", now), true);
assert.equal(sessionEnded("", now), true);

console.log("session check ok");
