// Run: node src/util/passbook.check.js
import assert from "node:assert/strict";
import {broughtForward, unusualSpending, NEW_OTHER, accountNumber, keyFor, sources, allEntries, chooseHead, columnsFit, guessCategory, moneyColumns, monthTotals,
    openingOf, parseLine, passbookRows, sameEntry, shiftMonth, spendingByHead, statementRows, unbalanced } from "./passbook.js";
import { deletesSettled, hiddenKeys, hide, sendDelete, unhide, watchHidden } from "./deletes.js";

assert.deepEqual(parseLine("250 swiggy"), { type: "expense", amount: 250, name: "Swiggy", daysAgo: 0 });
assert.deepEqual(parseLine("+1,200.50 refund yesterday"), { type: "income", amount: 1200.5, name: "Refund", daysAgo: 1 });
assert.equal(parseLine("swiggy").error, "Add an amount, like 250 swiggy");
assert.equal(parseLine("250").error, "Add a name, like 250 swiggy");
assert.ok(parseLine("0 x").error);

const cats = [{ id: 1, name: "Food" }, { id: 2, name: "Travel" }];
assert.equal(guessCategory("Swiggy", cats, []), 1);
assert.equal(guessCategory("Swiggy", cats, [{ name: "swiggy", categoryId: 2 }]), 2);
assert.equal(guessCategory("Gift", cats, []), "");

const cash = { id: 1, type: "CASH", openingBalance: 0, balance: 0.2 };
const rows = passbookRows([
    { id: 2, type: "expense", accountId: 1, amount: 0.1, date: "2026-01-01T00:00:00", createdAt: "b" },
    { id: 1, type: "income", accountId: 1, amount: 0.3, date: "2025-01-01T00:00:00", createdAt: "a" },
], [cash]);
assert.deepEqual(rows.map((r) => [r.key, r.balance]), [["2", 0.2], ["1", 0.3]]);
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
for (const line of ["45000 salary", "45000 december salary", "30000 internship salary", "45000 lilly salary", "120 interest",
    "340 bank interest", "1200 fd interest", "200 amazon refund", "500 refunded by amazon", "50 cashback", "800 received from Ravi"]) {
    assert.equal(parseLine(line).type, "income", line);
}

// a quantity or a date is not the amount
assert.match(parseLine("2 coffee 120").error, /Which number/);
assert.match(parseLine("12 jan rent 5000").error, /Which number/);
assert.deepEqual(parseLine("2 coffee ₹120"), { type: "expense", amount: 120, name: "2 coffee", daysAgo: 0 });
assert.equal(parseLine("12 jan rent ₹ 5,000").amount, 5000);
assert.equal(parseLine("2 books +500").amount, 500);
assert.match(parseLine("₹2 coffee ₹120").error, /Which number/);
assert.match(parseLine("100 bus pass 100").error, /Which number/);
// a leading number that is the biggest is the amount, and rs marks one
for (const [line, amount, name] of [["500 dinner for 4", 500, "Dinner for 4"], ["1299 iphone 15 cover", 1299, "Iphone 15 cover"],
    ["300 uber terminal 3", 300, "Uber terminal 3"], ["45,000 salary 2026", 45000, "Salary 2026"],
    ["2 coffee rs 120", 120, "2 coffee"], ["Rs.120 2 samosa", 120, "2 samosa"]]) {
    const parsed = parseLine(line);
    assert.deepEqual([parsed.amount, parsed.name], [amount, name], line);
}

// a choice made by hand lasts through edits of the line, not onto a cleared or replaced one
for (const [before, after] of [["5000 dad", "5000 dad gift"], ["5000 dad", "500 dad"], ["500 dad", "600 dad"],
    ["500 swigy lunch", "500 swiggy lunch"], ["250 swiggy", "250 "]]) {
    assert.equal(sameEntry(before, after), true, `${before} -> ${after}`);
}
for (const [before, after] of [["500 loan interest", "+45000 salary"], ["500 loan interest", "300 flat rent"],
    ["250 swiggy", ""], ["250 swiggy", "2"]]) {
    assert.equal(sameEntry(before, after), false, `${before} -> ${after}`);
}

// "Other" picked before it existed is still "Other" when the save is tried again
const withOther = [{ id: 1, name: "Food" }, { id: 9, name: "Other" }];
assert.equal(chooseHead(NEW_OTHER, "Swiggy", [withOther[0]], []), NEW_OTHER);
assert.equal(chooseHead(NEW_OTHER, "Swiggy", withOther, []), 9);
assert.equal(chooseHead(undefined, "Swiggy", withOther, []), 1);
assert.equal(chooseHead(undefined, "Gift", [], []), NEW_OTHER);

// entries far ahead or long ago are read too, from a server that, like ours, stops at today unless told otherwise
const stored = ["0999-05-01", "1850-05-01", "1999-05-01", "2026-12-30", "2031-01-01"];
const server = async ({ startDate = "2000-01-01", endDate = "2026-12-30", page }) =>
    ({ data: page ? [] : stored.filter((d) => d >= startDate && d <= endDate) });
assert.deepEqual(await allEntries(server), stored);

// category names that are also names of object properties
assert.deepEqual(spendingByHead([{ categoryName: "constructor", amount: 0.1 }, { categoryName: "constructor", amount: 0.2 },
    { categoryName: "__proto__", amount: 5 }]), [{ name: "constructor", amount: 0.3 }, { name: "__proto__", amount: 5 }]);

// a lakh with paise fits on one line: 12 characters of 9px
assert.ok(moneyColumns([{ amount: 1250000.5, balance: 10 }]).amount >= 108);
assert.deepEqual(moneyColumns([]), { amount: 104, balance: 112 });

// a currency word after the number marks it too
for (const [line, amount, name] of [["120 rs 2 coffee", 120, "2 coffee"], ["2 coffee 120rs", 120, "2 coffee"],
    ["2 coffee 120 rupees", 120, "2 coffee"], ["120₹ 2 samosa", 120, "2 samosa"], ["2 rs 120 coffee", 120, "2 coffee"],
    ["500 rs swiggy", 500, "Swiggy"], ["500 rsvp dinner", 500, "Rsvp dinner"]]) {
    const parsed = parseLine(line);
    assert.deepEqual([parsed.amount, parsed.name], [amount, name], line);
}
assert.match(parseLine("120 rs 2 coffee 30 rs").error, /Which number/);

// money that came back is money in, whatever paid for it
for (const line of ["500 emi cashback", "1200 advance refund", "800 loan received", "300 gas refund"]) {
    assert.equal(parseLine(line).type, "income", line);
}

// the month before January 1000 still has four figures, so it sorts and compares right
assert.equal(shiftMonth("1000-01", -1), "0999-12");

// Statements "All entries": each row keeps its true balance, however the list is narrowed or ordered
const book = passbookRows([
    { id: 1, type: "income", accountId: 1, name: "Pay", amount: 100, date: "2026-01-01T09:00:00" },
    { id: 2, type: "expense", accountId: 1, name: "Tea", amount: 10, date: "2026-02-01T23:59:00" },
    { id: 3, type: "expense", accountId: 1, name: "Rent", amount: 50, date: "2031-03-01T00:00:00" },
], [cash]);

// accounts: a transfer moves money between them, a card is not money you have
const accounts = [cash, { id: 2, type: "BANK", openingBalance: 1000, balance: 500 },
    { id: 3, type: "CARD", openingBalance: 0, balance: -200 }];
const moves = [
    { id: 1, type: "transfer", accountId: 2, toAccountId: 1, amount: 500, date: "2026-01-01" },
    { id: 2, type: "expense", accountId: 3, amount: 200, date: "2026-01-02" },
];
assert.deepEqual(passbookRows([...moves], accounts).map((r) => r.balance), [1000, 1000]);
assert.deepEqual(passbookRows([...moves], accounts, 2).map((r) => [r.id, r.balance]), [[1, 500]]);
assert.deepEqual(passbookRows([...moves], accounts, 3).map((r) => r.balance), [-200]);
assert.equal(openingOf(accounts), 1000);
assert.deepEqual(monthTotals(moves, "2026-01"), { income: 0, expense: 200 });
assert.deepEqual(unbalanced(moves, [{ ...cash, balance: 500 }, accounts[1], accounts[2]]), []);
assert.deepEqual(unbalanced(moves, [{ ...cash, balance: 0 }]).map((a) => a.id), [1]);
const see = (options) => statementRows(book, options).map((r) => [r.name, r.balance]);
assert.deepEqual(see({}), [["Rent", 40], ["Tea", 90], ["Pay", 100]]);
assert.deepEqual(see({ sortOrder: "asc" }), [["Pay", 100], ["Tea", 90], ["Rent", 40]]);
assert.deepEqual(see({ startDate: "2026-02-01", endDate: "2026-02-01" }), [["Tea", 90]]);
assert.deepEqual(see({ keyword: "eN" }), [["Rent", 40]]);
assert.deepEqual(see({ sortField: "amount" }), [["Pay", 100], ["Rent", 40], ["Tea", 90]]);
assert.deepEqual(see({ sortField: "name", sortOrder: "asc" }), [["Pay", 100], ["Rent", 40], ["Tea", 90]]);
assert.equal(book[0].name, "Rent"); // the rows given are left as they were

// one-line rows are used only where the name keeps its room
const usual = moneyColumns([{ amount: 250, balance: 5000 }]);
const huge = moneyColumns([{ amount: 999999999999.99, balance: -999999999999.99 }]);
assert.equal(columnsFit(848, usual), true);
assert.equal(columnsFit(848, huge), false);
assert.equal(columnsFit(700, usual), false);
assert.equal(columnsFit(704, usual, false), true); // no delete column
assert.equal(columnsFit(1200, huge), true);

// a delete sent: the row is hidden at once, the next read waits, and a refusal puts it back and is reported
let answer;
let failed = false;
let settled = false;
let heard = 0;
const stop = watchHidden(() => heard++);
const refused = sendDelete("expense-1", () => new Promise((resolve) => { answer = resolve; }), () => { failed = true; });
assert.ok(hiddenKeys().has("expense-1"));
const read = deletesSettled().then(() => { settled = true; });
await new Promise((resolve) => setTimeout(resolve, 10));
assert.equal(settled, false);
answer({ ok: false, status: 500 });
await Promise.all([refused, read]);
assert.equal(failed, true);
assert.ok(!hiddenKeys().has("expense-1"));
assert.equal(heard, 2);

// a request that throws, as when offline, puts the row back too
await sendDelete("expense-2", () => Promise.reject(new Error("offline")), () => {});
assert.ok(!hiddenKeys().has("expense-2"));

// one that works stays hidden, and so does one that is slow to answer, which holds reads up only briefly
await sendDelete("expense-3", async () => ({ status: 204 }), () => assert.fail("reported a delete that worked"));
assert.ok(hiddenKeys().has("expense-3"));
sendDelete("expense-4", () => new Promise(() => {}), () => {}, 20);
const gaveUp = await Promise.race([deletesSettled().then(() => true),
    new Promise((resolve) => setTimeout(() => resolve(false), 1000))]);
assert.equal(gaveUp, true);
assert.ok(hiddenKeys().has("expense-4"));

// undo
const before = hiddenKeys();
hide("income-1");
assert.notEqual(hiddenKeys(), before); // a new set, so the page redraws
unhide("income-1");
assert.ok(!hiddenKeys().has("income-1"));
stop();
// brought forward: what was held before the oldest row shown, whichever way the list is ordered
const ledger = [{id: 1, name: "Cash", type: "CASH", openingBalance: 100, balance: 120}];
const newest = passbookRows([{id: 1, type: "income", accountId: 1, amount: 50, date: "2026-01-01"},
    {id: 2, type: "expense", accountId: 1, amount: 30, date: "2026-01-02"}], ledger);
assert.equal(broughtForward(newest, ledger, 0, "desc"), 100);
assert.equal(broughtForward([...newest].reverse(), ledger, 0, "asc"), 100);
assert.equal(broughtForward(newest.slice(0, 1), ledger, 0, "desc"), 150);
// more than usual: over the 3 month average by more than 30% and by ₹500 or more, with 2 months of history
const spend = (date, amount, categoryId = 1, type = "expense") => ({type, date, amount, categoryId, categoryName: "Food"});
const threeMonths = [spend("2026-10-05", 4000), spend("2026-11-05", 4000), spend("2026-12-05", 4000)];
const unusual = (now, past = threeMonths) => unusualSpending([...past, spend("2027-01-03", now)], "2027-01");
assert.deepEqual(unusual(6200), [{id: 1, name: "Food", now: 6200, usual: 4000}]);
assert.deepEqual(unusual(5200), []); // exactly 30% over
assert.deepEqual(unusual(6200, threeMonths.slice(0, 1)), []); // one month of history
assert.equal(unusual(6200, threeMonths.slice(0, 2)).length, 1);
assert.deepEqual(unusual(899, [spend("2026-11-05", 600), spend("2026-12-05", 600)]), []); // ₹499 over the average of 400
assert.deepEqual(unusualSpending([...threeMonths, spend("2027-01-03", 9000, 1, "transfer")], "2027-01"), []);

// on the line: ₹500 over to the paisa shows, exactly 30% over does not
const each = (amount) => ["2026-10-05", "2026-11-05", "2026-12-05"].map((date) => spend(date, amount));
assert.equal(unusual(600.04, each(100.04)).length, 1);
assert.equal(unusual(2168.53, each(1668.1)).length, 0);

// money lent is not money you have: the All view drops by what went to the person
const withRavi = [{id: 1, name: "Cash", type: "CASH", openingBalance: 5000}, {id: 2, name: "Ravi", type: "PERSON", openingBalance: 0}];
const lent = [{id: 1, type: "transfer", accountId: 1, toAccountId: 2, amount: 500, date: "2027-01-02T10:00:00"}];
assert.equal(passbookRows(lent, withRavi)[0].balance, 4500);
assert.equal(passbookRows(lent, withRavi, 2)[0].balance, 500);

console.log("passbook check ok");

// a transfer says where it went, and is money in on the receiving account's tab
const [sent] = passbookRows([...moves], accounts, 2);
assert.equal(sent.categoryName, `${accounts[1].name} to ${accounts[0].name}`);
// paying a card bill from cash takes money out; paying the other way brings it in
const [billed] = passbookRows([{id: 9, type: "transfer", accountId: 3, toAccountId: 1, amount: 5, date: "2026-01-01"}], accounts);
assert.equal(billed.incoming, true);
// an open account and its cards can be picked; a closed one only for an entry already on it
const wallet = [{id: 1, name: "HDFC", last4: "1234", paymentMethods: [{id: 7, label: "Debit card", last4: "8890"}]},
    {id: 2, name: "Old", archived: true, paymentMethods: []}];
assert.deepEqual(sources(wallet).map((s) => [s.value, s.label]),
    [["1:0", "HDFC ••1234"], ["1:7", "HDFC · Debit card ••8890"]]);
assert.equal(sources(wallet, 2).length, 3);
// the same thing sent again keeps its key; a changed one gets a new key
const ref = {};
const first = keyFor(ref, {amount: 1});
assert.equal(keyFor(ref, {amount: 1}), first);
assert.notEqual(keyFor(ref, {amount: 2}), first);
