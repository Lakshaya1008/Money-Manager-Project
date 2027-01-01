import axiosConfig from "./axiosConfig.jsx";
import {API_ENDPOINTS} from "./apiEndpoints.js";
import {allEntries} from "./passbook.js";

// The passbook as last read, kept while the app is open, so its entries are on the page before the page turns to it.
let kept = null; // {by, data}
let age = 0; // goes up when what is kept stops being true
let reading = false;

// The account signed in here. Not the token, which changes every few minutes.
export const signedInId = () => JSON.parse(localStorage.getItem("user") || "null")?.id ?? null;

export const recall = () => (kept && kept.by === signedInId() ? kept.data : null);

// `by` is the account the data was read for: another account in this browser never sees it.
export const keep = (data, by) => {
    kept = {by, data};
};

// Every entry of one type, however many and however old.
export const readEntries = (type) => allEntries((filter) => axiosConfig.post(API_ENDPOINTS.APPLY_FILTERS, filter), type);

export async function readPassbook() {
    const [incomes, expenses, incomeCats, expenseCats] = await Promise.all([
        readEntries("income"),
        readEntries("expense"),
        axiosConfig.get(API_ENDPOINTS.GET_CATEGORY_BY_TYPE("INCOME")),
        axiosConfig.get(API_ENDPOINTS.GET_CATEGORY_BY_TYPE("EXPENSE")),
    ]);
    return {incomes, expenses, categories: {income: incomeCats.data, expense: expenseCats.data}};
}

// Reads before the passbook is opened, for a first turn to it from another page.
export async function readAhead() {
    if (recall() || reading) return;
    reading = true;
    const read = {age, by: signedInId()};
    try {
        const data = await readPassbook();
        if (read.age === age && read.by === signedInId() && !recall()) keep(data, read.by);
    } catch {
        return; // the passbook asks again when opened, and says so if that fails
    } finally {
        reading = false;
    }
    if (read.age !== age) await readAhead(); // changed while being read
}

// For a change made away from the passbook: what is kept is out of date.
export function readAgain() {
    kept = null;
    age++;
    return readAhead();
}
