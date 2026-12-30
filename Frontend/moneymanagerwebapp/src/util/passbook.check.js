// Run: node src/util/passbook.check.js
import assert from "node:assert/strict";
import { NEW_OTHER, accountNumber, allEntries, chooseHead, guessCategory, moneyColumns, monthTotals, parseLine,
    passbookRows, picksFor, shiftMonth, spendingByHead } from "./passbook.js";
import { deleteOnLeave, deletesSettled } from "./leaveDelete.js";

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

// spending that only contains an income word
for (const line of ["500 loan interest", "5000 maid salary", "300 interesting book", "900 interest on loan", "2000 salary advance"]) {
    assert.equal(parseLine(line).type, "expense", line);
}
for (const line of ["45000 salary", "45000 december salary", "120 interest", "200 amazon refund", "50 cashback", "800 received from Ravi"]) {
    assert.equal(parseLine(line).type, "income", line);
}

// a quantity or a date is not the amount
assert.match(parseLine("2 coffee 120").error, /Which number/);
assert.match(parseLine("12 jan rent 5000").error, /Which number/);
assert.deepEqual(parseLine("2 coffee ₹120"), { type: "expense", amount: 120, name: "2 coffee", daysAgo: 0 });
assert.equal(parseLine("12 jan rent ₹ 5,000").amount, 5000);
assert.equal(parseLine("2 books +500").amount, 500);
assert.match(parseLine("₹2 coffee ₹120").error, /Which number/);

// a pick by hand does not follow onto the next entry
const picks = { name: "Swiggy", kind: "income", head: 3 };
assert.equal(picksFor(picks, "Swiggy"), picks);
assert.deepEqual(picksFor(picks, "Uber"), {});

// "Other" picked before it existed is still "Other" when the save is tried again
const withOther = [{ id: 1, name: "Food" }, { id: 9, name: "Other" }];
assert.equal(chooseHead(NEW_OTHER, "Swiggy", [withOther[0]], []), NEW_OTHER);
assert.equal(chooseHead(NEW_OTHER, "Swiggy", withOther, []), 9);
assert.equal(chooseHead(undefined, "Swiggy", withOther, []), 1);
assert.equal(chooseHead(undefined, "Gift", [], []), NEW_OTHER);

// entries far ahead or long ago are read too, from a server that, like ours, stops at today unless told otherwise
const stored = ["1999-05-01", "2026-12-30", "2031-01-01"];
const server = async ({ startDate = "2000-01-01", endDate = "2026-12-30", page }) =>
    ({ data: page ? [] : stored.filter((d) => d >= startDate && d <= endDate) });
assert.deepEqual(await allEntries(server, "income"), stored);

// category names that are also names of object properties
assert.deepEqual(spendingByHead([{ categoryName: "constructor", amount: 0.1 }, { categoryName: "constructor", amount: 0.2 },
    { categoryName: "__proto__", amount: 5 }]), [{ name: "constructor", amount: 0.3 }, { name: "__proto__", amount: 5 }]);

// a lakh with paise fits on one line: 12 characters of 9px
assert.ok(moneyColumns([{ amount: 1250000.5, balance: 10 }]).amount >= 108);
assert.deepEqual(moneyColumns([]), { amount: 104, balance: 112 });

// a delete sent while leaving: the next read waits for it, and a refusal is reported
let answer;
let failed = false;
let settled = false;
deleteOnLeave(() => new Promise((resolve) => { answer = resolve; }), () => { failed = true; });
const read = deletesSettled().then(() => { settled = true; });
await new Promise((resolve) => setTimeout(resolve, 10));
assert.equal(settled, false);
answer({ ok: false, status: 500 });
await read;
assert.equal(failed, true);
console.log("passbook check ok");
