import { formatMoney } from "./util.js";

// One typed line -> entry draft. Same limits as the backend: name 1-255, amount 0.01 and up, 12+2 digits.
const WORDS = {
    Food: /\b(?:swiggy|zomato|food|chai|coffee|lunch|dinner|breakfast|grocer(?:y|ies)|milk|snack|biryani|pizza)s?\b/,
    Transport: /\b(?:uber|ola|rapido|metro|bus|auto|cab|petrol|fuel|train|parking)s?\b/,
    Bills: /\b(?:rent|electricity|electric|wifi|internet|recharge|bill|emi|water|gas|phone)s?\b/,
    Shopping: /\b(?:amazon|flipkart|myntra|shoe|shirt|clothes|shopping)s?\b/,
    Salary: /\b(?:salary|stipend|payslip)s?\b/,
};
// Money that came back is money in, whatever paid for it: "emi cashback", "advance refund".
const BACK = /\b(?:refund(?:ed)?|cashback|received)s?\b/;
// These words mean money in, unless another says the money went out: "maid salary", "loan interest".
const INCOME = /\b(?:salary|salaries|stipend|payslip|interest|freelance)s?\b/;
const SPENDING = /\b(?:maid|driver|cook|nanny|gardener|watchman|loan|emi|paid|advance)s?\b/;

// A number on its own, with the currency written before it ("rs 120") or after it ("120rs", "120 rupees").
const NUMBER = /(^|\s)(\+)?((?:₹|rs\.?)\s*)?(\d[\d,]*(?:\.\d+)?)(\s*(?:₹|rs\.?|rupees?))?(?=\s|$)/gi;

function findNumbers(text) {
    const numbers = [...text.matchAll(NUMBER)].map((m) => ({
        start: m.index, end: m.index + m[0].length, value: Number(m[4].replace(/,/g, "")),
        plus: !!m[2], before: !!m[3], after: !!m[5], suffix: m[5]?.length ?? 0,
    }));
    // In "2 rs 120" the currency sits between two numbers: it goes with the bigger one.
    numbers.forEach((n, i) => {
        const next = numbers[i + 1];
        if (!n.after || !next || next.before || next.start !== n.end || next.value <= n.value) return;
        n.after = false;
        n.end -= n.suffix;
        next.before = true;
        next.start = n.end;
    });
    return numbers;
}

export function parseLine(line) {
    let text = String(line || "").trim();
    let daysAgo = 0;
    if (/\byesterday\b/i.test(text)) { daysAgo = 1; text = text.replace(/\byesterday\b/i, " "); }
    const numbers = findNumbers(text);
    if (!numbers.length) return { error: "Add an amount, like 250 swiggy" };
    // A ₹, rs or + says which number is the money. Without one it is the first, if that is also the biggest.
    const marked = numbers.filter((n) => n.plus || n.before || n.after);
    const first = numbers.every((n, i) => i === 0 || n.value < numbers[0].value) ? numbers[0] : null;
    const m = marked.length === 1 ? marked[0] : marked.length ? null : first;
    if (!m) return { error: "Which number is the amount? Put ₹ or rs before it, like 2 coffee rs 120" };
    const amount = Math.round(m.value * 100) / 100;
    if (!(amount >= 0.01) || amount >= 1e12) return { error: "Use an amount from 0.01 up to 12 digits" };
    let name = (text.slice(0, m.start) + " " + text.slice(m.end)).replace(/\s+/g, " ").trim();
    if (!name) return { error: "Add a name, like 250 swiggy" };
    if (name.length > 255) return { error: "Keep the name under 255 characters" };
    const lower = name.toLowerCase();
    const type = m.plus || BACK.test(lower) || (INCOME.test(lower) && !SPENDING.test(lower)) ? "income" : "expense";
    return { type, amount, name: name[0].toUpperCase() + name.slice(1), daysAgo };
}

// Picks one of the user's own categories; "" means none fits, so it goes under "Other".
export function guessCategory(name, categories, pastEntries) {
    const lower = name.toLowerCase();
    const byName = (wanted) => categories.find((c) => c.name.toLowerCase() === wanted);
    const inLine = categories.find((c) => lower.split(" ").includes(c.name.toLowerCase()));
    const last = pastEntries.find((e) => e.name.toLowerCase() === lower && categories.some((c) => c.id === e.categoryId));
    const word = Object.keys(WORDS).find((k) => WORDS[k].test(lower));
    return inLine?.id ?? last?.categoryId ?? (word && byName(word.toLowerCase())?.id) ?? byName("other")?.id ?? "";
}

export const NEW_OTHER = 0; // the "Other" head that does not exist yet; real ids start at 1
export const isOther = (c) => c.name.toLowerCase() === "other";

// A choice made by hand lasts while the line is being edited. A line cleared, or typed or pasted over,
// is a new entry: an edit keeps at least half of what was there.
export function sameEntry(before, after) {
    const most = Math.min(before.length, after.length);
    if (!most || (after.length < 2 && before.length > 2)) return false;
    let start = 0;
    while (start < most && before[start] === after[start]) start++;
    let end = 0;
    while (end < most - start && before.at(-1 - end) === after.at(-1 - end)) end++;
    return (start + end) * 2 >= most;
}

// The head an entry is written under. A picked "Other" stays "Other" after it has been made.
export function chooseHead(picked, name, categories, pastEntries) {
    if (categories.some((c) => c.id === picked)) return picked;
    if (picked === NEW_OTHER) return categories.find(isOther)?.id ?? NEW_OTHER;
    return guessCategory(name, categories, pastEntries) || NEW_OTHER;
}

export const PAGE_SIZE = 500; // the most /filter returns at once

// Every entry, however old or far ahead. The dates are sent for a server that would otherwise stop at today.
export async function allEntries(post) {
    const all = [];
    for (let page = 0; ; page++) {
        const { data } = await post({ startDate: "0001-01-01", endDate: "9999-12-31", sortOrder: "desc", size: PAGE_SIZE, page });
        all.push(...data);
        if (data.length < PAGE_SIZE) return all;
    }
}

// A Map, so that a category called "constructor" is only a name.
export function spendingByHead(expenses) {
    const paise = new Map();
    for (const e of expenses) paise.set(e.categoryName, (paise.get(e.categoryName) ?? 0) + Math.round(e.amount * 100));
    return [...paise].map(([name, total]) => ({ name, amount: total / 100 }));
}

// Doto's characters are all 0.6 of the font size wide. The money columns grow to hold the longest figure.
export function moneyColumns(rows) {
    const longest = (field) => rows.reduce((most, r) => Math.max(most, formatMoney(r[field]).length), 0);
    return {
        amount: Math.max(104, Math.ceil(longest("amount") * 9) + 4),      // 15px figures
        balance: Math.max(112, Math.ceil(longest("balance") * 8.4) + 4),  // 14px figures
    };
}

// The one-line rows: date, name, head, two money columns, balance and the delete button. Below this
// the name gets less than 140px, so the rows are stacked instead.
export const columnsFit = (width, { amount, balance }, removable = true) =>
    width >= (removable ? 418 : 384) + 2 * amount + balance;

// Made up for the passbook's first page. It is not a bank account number.
export const accountNumber = (id) => `MM ${String(id ?? 0).padStart(8, "0").replace(/(\d{4})$/, " $1")}`;

// month is "2026-12"
export const shiftMonth = (month, by) => {
    const [y, m] = month.split("-").map(Number);
    const total = y * 12 + m - 1 + by;
    return `${String(Math.floor(total / 12)).padStart(4, "0")}-${String(total % 12 + 1).padStart(2, "0")}`;
};

export function monthTotals(rows, month) {
    const paise = { income: 0, expense: 0 };
    // a transfer is neither money in nor money spent
    for (const r of rows) if (r.date.startsWith(month) && r.type in paise) paise[r.type] += Math.round(r.amount * 100);
    return { income: paise.income / 100, expense: paise.expense / 100 };
}

// Heads whose spending this month is over their 3 month average by more than 30% and by ₹500 or more, and
// which were used in at least 2 of those months. Added in paise.
export function unusualSpending(entries, month) {
    const before = [1, 2, 3].map((n) => shiftMonth(month, -n));
    const heads = new Map();
    for (const e of entries) {
        const at = e.date.slice(0, 7), i = before.indexOf(at);
        if (e.type !== "expense" || (at !== month && i < 0)) continue;
        const h = heads.get(e.categoryId) ?? {id: e.categoryId, name: e.categoryName, now: 0, past: [0, 0, 0]};
        if (at === month) h.now += Math.round(e.amount * 100);
        else h.past[i] += Math.round(e.amount * 100);
        heads.set(e.categoryId, h);
    }
    return [...heads.values()]
        .filter((h) => h.past.filter(Boolean).length >= 2)
        .map((h) => ({...h, sum: h.past[0] + h.past[1] + h.past[2]}))
        // in whole paise against the 3 month sum, so that a figure on the line falls on the right side of it
        .filter((h) => h.now * 30 > h.sum * 13 && h.now * 3 - h.sum >= 150000)
        .map((h) => ({id: h.id, name: h.name, now: h.now / 100, usual: Math.round(h.sum / 3) / 100}));
}

// What an entry did to the money in the accounts shown.
export const effect = (t, shown) =>
    (shown.has(t.accountId) ? (t.type === "income" ? t.amount : -t.amount) : 0)
    + (t.type === "transfer" && shown.has(t.toAccountId) ? t.amount : 0);

// Money you can spend: not a card, and not what is owed between you and a person.
export const spendable = (a) => a.type === "CASH" || a.type === "BANK" || a.type === "WALLET";

// The accounts a page adds up: the one picked, or the money you can spend.
const shownOn = (accounts, tab) => accounts.filter((a) => (tab ? a.id === tab : spendable(a)));

const openingPaise = (accounts) => accounts.reduce((sum, a) => sum + Math.round(a.openingBalance * 100), 0);

export const openingOf = (accounts, tab) => openingPaise(shownOn(accounts, tab)) / 100;

// Running balance is added from the oldest entry, then the list is shown newest first. Paise avoid float drift.
export function passbookRows(entries, accounts, tab) {
    const shown = shownOn(accounts, tab);
    const ids = new Set(shown.map((a) => a.id));
    const order = (e) => `${e.date.slice(0, 10)}|${e.createdAt || ""}|${String(e.id).padStart(20, "0")}`;
    const names = new Map(accounts.map((a) => [a.id, a.name]));
    let paise = openingPaise(shown);
    return entries
        .filter((t) => !tab || t.accountId === tab || t.toAccountId === tab)
        .sort((a, b) => (order(a) < order(b) ? -1 : 1))
        .map((t) => {
            paise += Math.round(effect(t, ids) * 100);
            return {
                ...t, key: String(t.id), balance: paise / 100,
                // a transfer has no head: where it went takes that place, and it is money in for the receiving tab
                ...(t.type === "transfer" && {
                    categoryName: `${names.get(t.accountId)} to ${names.get(t.toAccountId)}`,
                    incoming: effect(t, ids) > 0,
                }),
            };
        }).reverse();
}

// What the account, or all of them, held just before the oldest of the rows given.
export function broughtForward(rows, accounts, tab, sortOrder) {
    const oldest = sortOrder === "desc" ? rows.at(-1) : rows[0];
    const ids = new Set(shownOn(accounts, tab).map((a) => a.id));
    return Math.round((oldest.balance - effect(oldest, ids)) * 100) / 100;
}

// Accounts whose balance from the server is not their starting figure plus their entries.
export function unbalanced(entries, accounts) {
    return accounts.filter((a) => {
        const ids = new Set([a.id]);
        const paise = entries.reduce((sum, t) => sum + Math.round(effect(t, ids) * 100), openingPaise([a]));
        return paise !== Math.round(a.balance * 100);
    });
}

// The Statements "All entries" list: the passbook's own rows, so each keeps its true balance,
// narrowed and ordered the way the server does it for one kind of entry. Takes rows newest first.
export function statementRows(rows, { keyword = "", startDate, endDate, sortField = "date", sortOrder = "desc" }) {
    const wanted = keyword.toLowerCase();
    const found = rows.filter((r) => {
        const day = r.date.slice(0, 10);
        return (!startDate || day >= startDate) && (!endDate || day <= endDate) && r.name.toLowerCase().includes(wanted);
    });
    found.reverse(); // oldest first
    if (sortField === "amount") found.sort((a, b) => a.amount - b.amount);
    if (sortField === "name") found.sort((a, b) => a.name.localeCompare(b.name));
    return sortOrder === "desc" ? found.reverse() : found;
}

export const accountLabel = (a) => (a.last4 ? `${a.name} ••${a.last4}` : a.name);

// Where money can be paid from or into: each open account, then its cards and UPI IDs.
// A closed account stays listed only for an entry that is already on it (keep).
export function sources(accounts, keep) {
    return accounts.filter((a) => !a.archived || a.id === keep).flatMap((a) => [
        {value: `${a.id}:0`, accountId: a.id, paymentMethodId: 0, label: accountLabel(a)},
        ...(a.paymentMethods ?? []).map((m) => ({value: `${a.id}:${m.id}`, accountId: a.id, paymentMethodId: m.id,
            label: `${a.name} · ${accountLabel({name: m.label, last4: m.last4})}`})),
    ]);
}

// One key for one thing to save: sending it again after a failure saves it once. Empty the ref once saved.
export function keyFor(ref, body) {
    const json = JSON.stringify(body);
    if (ref.current?.json !== json) ref.current = {json, key: crypto.randomUUID()};
    return ref.current.key;
}

// Adds up money in paise, so that no rounding creeps in.
export const totalOf = (list, field = "amount") => list.reduce((paise, x) => paise + Math.round(x[field] * 100), 0) / 100;
