// Run: node src/util/passbook.check.js
import assert from "node:assert/strict";
import { accountNumber, guessCategory, monthTotals, parseLine, passbookRows, shiftMonth } from "./passbook.js";

assert.deepEqual(parseLine("250 swiggy"), { type: "expense", amount: 250, name: "Swiggy", daysAgo: 0 });
assert.deepEqual(parseLine("+1,200.50 refund yesterday"), { type: "income", amount: 1200.5, name: "Refund", daysAgo: 1 });
assert.equal(parseLine("swiggy").error, "Add an amount, like 250 swiggy");
assert.equal(parseLine("250").error, "Add a name, like 250 swiggy");
assert.ok(parseLine("0 x").error);

const cats = [{ id: 1, name: "Food" }, { id: 2, name: "Travel" }];
assert.equal(guessCategory("Swiggy", cats, []), 1);
assert.equal(guessCategory("Swiggy", cats, [{ name: "swiggy", categoryId: 2 }]), 2);
assert.equal(guessCategory("Gift", cats, []), "");

const rows = passbookRows(
    [{ id: 1, amount: 0.3, date: "2025-01-01T00:00:00", createdAt: "a" }],
    [{ id: 1, amount: 0.1, date: "2026-01-01T00:00:00", createdAt: "b" }],
);
assert.deepEqual(rows.map((r) => [r.key, r.balance]), [["expense-1", 0.2], ["income-1", 0.3]]);
assert.deepEqual(monthTotals(rows, "2026-01"), { income: 0, expense: 0.1 });
assert.equal(shiftMonth("2026-01", -1), "2025-12");
assert.equal(shiftMonth("2025-12", 1), "2026-01");
// whole words only: "chocolate" is not "ola"
const heads = [{ id: 1, name: "Transport" }, { id: 2, name: "Bills" }, { id: 3, name: "Food" }];
assert.equal(guessCategory("Chocolate", heads, []), "");
assert.equal(guessCategory("Parent gift", heads, []), "");
assert.equal(guessCategory("Ola ride", heads, []), 1);
assert.equal(guessCategory("Snacks", heads, []), 3);
// a lone unrelated category is not used: the entry goes under "Other"
assert.equal(guessCategory("Gift", [{ id: 1, name: "Food" }], []), "");
assert.equal(guessCategory("Gift", [{ id: 1, name: "Food" }, { id: 9, name: "OTHER" }], []), 9);
assert.equal(accountNumber(7), "MM 0000 0007");
assert.equal(accountNumber(123456789), "MM 12345 6789");
console.log("passbook check ok");
