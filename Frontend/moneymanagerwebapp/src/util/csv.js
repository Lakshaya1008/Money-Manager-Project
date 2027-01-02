// A bank statement saved as CSV, read in the browser. Only the rows are sent to the server.

// commas, or the semicolons and tabs that some banks and spreadsheets write
const delimiterOf = (text) => {
    const start = text.slice(0, 5000);
    return [",", ";", "\t"].reduce((best, d) => (start.split(d).length > start.split(best).length ? d : best));
};

export function parseCsv(text) {
    const delimiter = delimiterOf(text);
    const rows = [];
    let row = [], cell = "", quoted = false;
    for (let i = 0; i < text.length; i++) {
        const c = text[i];
        if (quoted) {
            if (c !== '"') cell += c;
            else if (text[i + 1] === '"') { cell += '"'; i++; }
            else quoted = false;
        } else if (c === '"' && !cell.trim()) { quoted = true; cell = ""; } // later in a cell it is only a mark, as in 5"
        else if (c === delimiter) { row.push(cell); cell = ""; }
        else if (c === "\n") { rows.push([...row, cell]); row = []; cell = ""; }
        else if (c !== "\r") cell += c;
    }
    if (quoted) throw new Error("A quote in this file is opened and never closed");
    if (cell || row.length) rows.push([...row, cell]);
    return rows;
}

const MONTHS = ["jan", "feb", "mar", "apr", "may", "jun", "jul", "aug", "sep", "oct", "nov", "dec"];

// day first, as Indian banks write it, or year first. Anything after the date, such as a time, is left off.
export function parseDate(text) {
    const value = String(text ?? "").trim();
    let year, month, day, m;
    if ((m = value.match(/^(\d{4})[-/](\d{1,2})[-/](\d{1,2})(?!\d)/))) [, year, month, day] = m;
    else if ((m = value.match(/^(\d{1,2})(?:[-/. ](\d{1,2})[-/. ]|[-/. ]?([A-Za-z]{3,9})[-/. ]?)(\d{4}|\d{2})(?!\d)/))) {
        [, day, , , year] = m;
        month = m[2] ?? m[3];
    } else if ((m = value.match(/^([A-Za-z]{3,9}) (\d{1,2}),? (\d{4})(?!\d)/))) [, month, day, year] = m;
    else return null;
    if (/[A-Za-z]/.test(month)) month = MONTHS.indexOf(month.slice(0, 3).toLowerCase()) + 1;
    year = Number(year) < 100 ? 2000 + Number(year) : Number(year);
    const date = new Date(Date.UTC(year, month - 1, day));
    return date.getUTCMonth() === month - 1 && date.getUTCDate() === Number(day) ? date.toISOString().slice(0, 10) : null;
}

// "1,234.50", "-500", "250.00-", "(500)", "500 Dr", "1,000.00(Dr)". marked: the cell itself says Dr or Cr.
const readAmount = (text) => {
    let value = String(text ?? "").replace(/₹|rs\.?|inr|[,\s]/gi, "");
    const mark = value.match(/\(?(cr|dr)\.?\)?$/i);
    if (mark) value = value.slice(0, mark.index);
    const m = value.match(/^(?:\((\d+(?:\.\d+)?)\)|([+-])?(\d+(?:\.\d+)?)(-)?)$/);
    if (!m) return null;
    const [, bracketed, sign, digits, trailing] = m;
    const out = mark ? mark[1].toLowerCase() === "dr" : Boolean(bracketed) || sign === "-" || Boolean(trailing);
    return {amount: (out ? -1 : 1) * Number(bracketed ?? digits), marked: Boolean(mark)};
};

export const parseAmount = (text) => readAmount(text)?.amount ?? null;

const filled = (cells) => cells.some((c) => c.trim());
const dated = (cells) => cells.some((c) => parseDate(c));

// The column headings: the line just above the first dated one. Bank files often start with an address block.
export function headerOf(table) {
    const first = table.findIndex(dated);
    const above = table.slice(0, first < 0 ? table.length : first).filter(filled);
    return above.at(-1) ?? table.find(filled) ?? [];
}

// A bank's own number, or null. Short ones are cheque or serial numbers that repeat, and a spreadsheet that
// has rewritten a long number as 6.35712E+11 has lost it.
const referenceOf = (text) => {
    const raw = String(text ?? "").trim();
    if (/^\d(\.\d+)?E\+?\d+$/i.test(raw)) return null;
    const reference = raw.replace(/[^A-Za-z0-9]/g, "").replace(/^0+/, "");
    return reference.length >= 8 && reference.length <= 40 ? reference : null;
};

/*
 * The rows to send. columns: {date, description, amount, credit, mark, reference, flip}, each a column number,
 * -1 where there is none. With a credit column, "amount" is money out. mark: a column saying Dr or Cr.
 * flip: unmarked positive amounts are money spent.
 * Lines without a date and an amount, such as headings and totals, are counted as skipped. A line with more
 * cells than the rest, usually a comma in the description, would put money in the wrong column: it is listed
 * as unreadable and never guessed at.
 */
export function statementRows(table, columns) {
    const rows = [], unreadable = [];
    let skipped = 0;
    const header = headerOf(table);
    const lengths = {};
    table.filter(dated).forEach((cells) => { lengths[cells.length] = (lengths[cells.length] ?? 0) + 1; });
    const usual = Number(Object.keys(lengths).sort((a, b) => lengths[b] - lengths[a])[0] ?? 0);
    const width = Math.max(header.length, usual);
    table.forEach((cells, line) => {
        if (!filled(cells)) return;
        const date = parseDate(cells[columns.date]);
        if (date && cells.length > width) {
            unreadable.push(line + 1);
            return;
        }
        const read = readAmount(cells[columns.amount]);
        let amount = read?.amount;
        if (columns.credit >= 0) {
            const credit = parseAmount(cells[columns.credit]);
            if (credit) amount = Math.abs(credit);
            else if (amount) amount = -Math.abs(amount);
        } else if (columns.mark >= 0 && /^\s*[dc]/i.test(cells[columns.mark] ?? "")) {
            amount = (/^\s*d/i.test(cells[columns.mark]) ? -1 : 1) * Math.abs(amount ?? 0);
        } else if (columns.flip && read && !read.marked) {
            amount = -amount;
        }
        if (!date || !amount) {
            skipped++;
            return;
        }
        const reference = referenceOf(cells[columns.reference]);
        rows.push({line, date, amount: Math.round(amount * 100) / 100,
            description: String(cells[columns.description] ?? "").trim().slice(0, 255),
            ...(reference && {referenceNo: reference})});
    });
    return {rows, skipped, unreadable};
}

// the server takes at most 100 rows and 64 KB at a time, and a description in Hindi is several bytes a letter
export function chunksOf(rows, most = 100, bytes = 50_000) {
    const chunks = [];
    let size = 0;
    for (const row of rows) {
        const length = new TextEncoder().encode(JSON.stringify(row)).length + 1;
        if (!chunks.length || chunks.at(-1).length >= most || size + length > bytes) {
            chunks.push([]);
            size = 0;
        }
        chunks.at(-1).push(row);
        size += length;
    }
    return chunks;
}
