// One typed line -> entry draft. Same limits as the backend: name 1-255, amount 0.01 and up, 12+2 digits.
const WORDS = {
    Food: /\b(?:swiggy|zomato|food|chai|coffee|lunch|dinner|breakfast|grocer(?:y|ies)|milk|snack|biryani|pizza)s?\b/,
    Transport: /\b(?:uber|ola|rapido|metro|bus|auto|cab|petrol|fuel|train|parking)s?\b/,
    Bills: /\b(?:rent|electricity|electric|wifi|internet|recharge|bill|emi|water|gas|phone)s?\b/,
    Shopping: /\b(?:amazon|flipkart|myntra|shoe|shirt|clothes|shopping)s?\b/,
    Salary: /\b(?:salary|stipend|payslip)s?\b/,
};
const INCOME = /salary|stipend|payslip|refund|cashback|received|interest|freelance/;

export function parseLine(line) {
    let text = String(line || "").trim();
    let daysAgo = 0;
    if (/\byesterday\b/i.test(text)) { daysAgo = 1; text = text.replace(/\byesterday\b/i, " "); }
    const m = text.match(/(^|\s)(\+)?₹?(\d[\d,]*(\.\d+)?)(?=\s|$)/);
    if (!m) return { error: "Add an amount, like 250 swiggy" };
    const amount = Math.round(Number(m[3].replace(/,/g, "")) * 100) / 100;
    if (!(amount >= 0.01) || amount >= 1e12) return { error: "Use an amount from 0.01 up to 12 digits" };
    let name = (text.slice(0, m.index) + " " + text.slice(m.index + m[0].length)).replace(/\s+/g, " ").trim();
    if (!name) return { error: "Add a name, like 250 swiggy" };
    if (name.length > 255) return { error: "Keep the name under 255 characters" };
    const type = m[2] || INCOME.test(name.toLowerCase()) ? "income" : "expense";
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

// Made up for the passbook's first page. It is not a bank account number.
export const accountNumber = (id) => `MM ${String(id ?? 0).padStart(8, "0").replace(/(\d{4})$/, " $1")}`;

// month is "2026-12"
export const shiftMonth = (month, by) => {
    const [y, m] = month.split("-").map(Number);
    const total = y * 12 + m - 1 + by;
    return `${Math.floor(total / 12)}-${String(total % 12 + 1).padStart(2, "0")}`;
};

export function monthTotals(rows, month) {
    const paise = { income: 0, expense: 0 };
    for (const r of rows) if (r.date.startsWith(month)) paise[r.type] += Math.round(r.amount * 100);
    return { income: paise.income / 100, expense: paise.expense / 100 };
}

// Running balance is added from the oldest entry, then the list is shown newest first. Paise avoid float drift.
export function passbookRows(incomes, expenses) {
    const key = (e) => `${e.date.slice(0, 10)}|${e.createdAt || ""}|${String(e.id).padStart(20, "0")}`;
    const all = [
        ...incomes.map((e) => ({ ...e, type: "income" })),
        ...expenses.map((e) => ({ ...e, type: "expense" })),
    ].sort((a, b) => (key(a) < key(b) ? -1 : 1));
    let paise = 0;
    return all.map((e) => {
        paise += Math.round(e.amount * 100) * (e.type === "income" ? 1 : -1);
        return { ...e, key: `${e.type}-${e.id}`, balance: paise / 100 };
    }).reverse();
}
