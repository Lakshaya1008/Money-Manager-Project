// A bank statement saved as CSV, read in the browser. Only the rows are sent to the server.

export function parseCsv(text) {
    const rows = [];
    let row = [], cell = "", quoted = false;
    for (let i = 0; i < text.length; i++) {
        const c = text[i];
        if (quoted) {
            if (c !== '"') cell += c;
            else if (text[i + 1] === '"') { cell += '"'; i++; }
            else quoted = false;
        } else if (c === '"') quoted = true;
        else if (c === ",") { row.push(cell); cell = ""; }
        else if (c === "\n") { rows.push([...row, cell]); row = []; cell = ""; }
        else if (c !== "\r") cell += c;
    }
    if (cell || row.length) rows.push([...row, cell]);
    return rows;
}

const MONTHS = ["jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"];

// day first, as Indian banks write it; or yyyy-mm-dd. Anything after the date, such as a time, is left off.
export function parseDate(text) {
    const value = String(text ?? "").trim();
    let year, month, day, m;
    if ((m = value.match(/^(\d{4})-(\d{1,2})-(\d{1,2})\b/))) [, year, month, day] = m;
    else if ((m = value.match(/^(\d{1,2})[-/. ](\d{1,2}|[A-Za-z]{3,9})[-/. ](\d{4}|\d{2})\b/))) [, day, month, year] = m;
    else return null;
    if (/[A-Za-z]/.test(month)) month = MONTHS.indexOf(month.slice(0, 3).toLowerCase()) + 1;
    year = Number(year) < 100 ? 2000 + Number(year) : Number(year);
    const date = new Date(Date.UTC(year, month - 1, day));
    return date.getUTCMonth() === month - 1 && date.getUTCDate() === Number(day) ? date.toISOString().slice(0, 10) : null;
}

// "1,234.50", "-500", "(500)", "500 Dr", "₹ 1,00,000 Cr". Dr and brackets are money out. null if not an amount.
export function parseAmount(text) {
    const value = String(text ?? "").replace(/₹|rs\.?|inr|[,\s]/gi, "");
    const m = value.match(/^([+-])?(\()?(\d+(?:\.\d+)?)\)?(cr|dr)?\.?$/i);
    if (!m) return null;
    const [, sign, bracket, digits, mark] = m;
    const out = mark ? mark.toLowerCase() === "dr" : sign === "-" || Boolean(bracket);
    return (out ? -1 : 1) * Number(digits);
}

/*
 * The rows to send. columns: {date, description, amount, credit, reference, flip}, each a column number,
 * -1 where there is none. With a credit column, "amount" is money out. flip: positive amounts are money spent.
 * Lines without a date and an amount, such as headings and totals, are counted as skipped.
 */
export function statementRows(table, columns) {
    const rows = [];
    let skipped = 0;
    table.forEach((cells, line) => {
        if (cells.every((c) => !c.trim())) return;
        const date = parseDate(cells[columns.date]);
        let amount = parseAmount(cells[columns.amount]);
        if (columns.credit >= 0) {
            const credit = parseAmount(cells[columns.credit]);
            if (credit) amount = Math.abs(credit);
            else if (amount !== null) amount = -Math.abs(amount);
        } else if (columns.flip && amount !== null) {
            amount = -amount;
        }
        if (!date || !amount) {
            skipped++;
            return;
        }
        const reference = String(cells[columns.reference] ?? "").replace(/[^A-Za-z0-9]/g, "");
        rows.push({line, date, amount: Math.round(amount * 100) / 100,
            description: String(cells[columns.description] ?? "").trim().slice(0, 255),
            // short numbers are cheque or serial numbers that repeat
            ...(reference.length >= 8 && reference.length <= 40 && /[1-9]/.test(reference) && {referenceNo: reference})});
    });
    return {rows, skipped};
}
