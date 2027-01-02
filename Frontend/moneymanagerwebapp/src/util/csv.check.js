// node src/util/csv.check.js
import assert from "node:assert/strict";
import {chunksOf, headerOf, parseAmount, parseCsv, parseDate, statementRows} from "./csv.js";

assert.deepEqual(parseCsv('a,"b, ""c""",d\r\n1,,"two\nlines"\n'), [["a", 'b, "c"', "d"], ["1", "", "two\nlines"]]);
assert.deepEqual(parseCsv("a,b"), [["a", "b"]]);
assert.deepEqual(parseCsv('PIPE 5" X,10\nTEA,2'), [['PIPE 5" X', "10"], ["TEA", "2"]]);
assert.throws(() => parseCsv('"never closed,1\n2,3'));
assert.deepEqual(parseCsv("a;b;c\n1,5;2;3"), [["a", "b", "c"], ["1,5", "2", "3"]]);

for (const [written, date] of [["23/12/26", "2026-12-23"], ["01-Jan-2027 10:15", "2027-01-01"], ["2026-02-03", "2026-02-03"],
    ["2027/01/05", "2027-01-05"], ["2027-01-05T10:00", "2027-01-05"], ["Dec 23, 2026", "2026-12-23"], ["23Dec2026", "2026-12-23"],
    ["31/02/26", null], ["Opening balance", null]]) {
    assert.equal(parseDate(written), date, written);
}

for (const [written, amount] of [["1,00,000.50", 100000.5], ["-500", -500], ["(75.00)", -75], ["Rs. 250 Dr", -250], ["₹900 Cr", 900],
    ["1,000.00(Dr)", -1000], ["250.00 (Cr)", 250], ["250.00-", -250], ["", null], ["12/12", null]]) {
    assert.equal(parseAmount(written), amount, written);
}

const columns = {date: 0, description: 1, amount: 2, credit: -1, mark: -1, reference: -1, flip: false};

// separate money out and money in columns, under an address block
const table = [["HDFC BANK", "", "", "", ""], ["Date", "Narration", "Ref", "Withdrawal", "Deposit"],
    ["05/01/27", "UPI-SWIGGY", "0000635712345678", "250.00", ""],
    ["06/01/27", "SALARY", "000000000000", "", "45,000"],
    ["07/01/27", "TEA", "6.35712E+11", "10", ""],
    ["08/01/27", "UPI-ACME", " PVT LTD", "", "300.00", ""], // a comma in the description: never guessed at
    ["", "Total", "", "260", "45000"],
    [""]];
assert.equal(headerOf(table)[1], "Narration");
const read = statementRows(table, {...columns, amount: 3, credit: 4, reference: 2});
assert.deepEqual(read.rows, [
    {line: 2, date: "2027-01-05", amount: -250, description: "UPI-SWIGGY", referenceNo: "635712345678"},
    {line: 3, date: "2027-01-06", amount: 45000, description: "SALARY"},
    {line: 4, date: "2027-01-07", amount: -10, description: "TEA"}]);
assert.deepEqual(read.unreadable, [6]);

// one column, as a card lists what was spent: a marked amount is never turned over
const card = statementRows([["2027-01-05", "NETFLIX", "649"], ["2027-01-06", "PAID", "5,000.00 Cr"], ["2027-01-07", "SHOP", "700 Dr"]],
    {...columns, flip: true});
assert.deepEqual(card.rows.map((r) => r.amount), [-649, 5000, -700]);

// one amount column and another saying which way
const marked = statementRows([["Date", "Description", "Amount", "Dr / Cr"], ["05/01/27", "A", "250.00", "DR"], ["05/01/27", "B", "90", "CR"]],
    {...columns, mark: 3});
assert.deepEqual(marked.rows.map((r) => r.amount), [-250, 90]);

const long = Array.from({length: 250}, (_, line) => ({line, description: "क".repeat(255)}));
const chunks = chunksOf(long);
assert.equal(chunks.flat().length, 250);
assert.ok(chunks.every((c) => c.length <= 100 && new TextEncoder().encode(JSON.stringify({rows: c})).length < 64 * 1024));

console.log("csv check ok");
