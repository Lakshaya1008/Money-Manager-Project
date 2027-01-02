// node src/util/csv.check.js
import assert from "node:assert/strict";
import {parseAmount, parseCsv, parseDate, statementRows} from "./csv.js";

assert.deepEqual(parseCsv('a,"b, ""c""",d\r\n1,,"two\nlines"\n'), [["a", 'b, "c"', "d"], ["1", "", "two\nlines"]]);
assert.deepEqual(parseCsv("a,b"), [["a", "b"]]);

assert.equal(parseDate("23/12/26"), "2026-12-23");
assert.equal(parseDate("01-Jan-2027 10:15"), "2027-01-01");
assert.equal(parseDate("2026-02-03"), "2026-02-03");
assert.equal(parseDate("31/02/26"), null);
assert.equal(parseDate("Opening balance"), null);

assert.equal(parseAmount("1,00,000.50"), 100000.5);
assert.equal(parseAmount("-500"), -500);
assert.equal(parseAmount("(75.00)"), -75);
assert.equal(parseAmount("Rs. 250 Dr"), -250);
assert.equal(parseAmount("₹900 Cr"), 900);
assert.equal(parseAmount(""), null);
assert.equal(parseAmount("12/12"), null);

// separate money out and money in columns, as many banks have
const table = [["Date", "Narration", "Ref", "Withdrawal", "Deposit"],
    ["05/01/27", "UPI-SWIGGY", "635712345678", "250.00", ""],
    ["06/01/27", "SALARY", "000000000000", "", "45,000"],
    ["", "Total", "", "250", "45000"],
    [""]];
const read = statementRows(table, {date: 0, description: 1, amount: 3, credit: 4, reference: 2});
assert.deepEqual(read.rows, [
    {line: 1, date: "2027-01-05", amount: -250, description: "UPI-SWIGGY", referenceNo: "635712345678"},
    {line: 2, date: "2027-01-06", amount: 45000, description: "SALARY"}]);
assert.equal(read.skipped, 2);

// one column, as a card lists what was spent
const card = statementRows([["2027-01-05", "NETFLIX", "649"]], {date: 0, description: 1, amount: 2, credit: -1, reference: -1, flip: true});
assert.equal(card.rows[0].amount, -649);

console.log("csv check ok");
