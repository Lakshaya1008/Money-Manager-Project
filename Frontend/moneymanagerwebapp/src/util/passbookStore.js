import axiosConfig from "./axiosConfig.jsx";
import {API_ENDPOINTS} from "./apiEndpoints.js";
import {allEntries} from "./passbook.js";

// The passbook as last read, kept while the app is open, so its entries are on the page before the page turns to it.
let kept = null; // {token, data}
let age = 0; // goes up when what is kept stops being true
let reading = false;

const token = () => localStorage.getItem("token");

export const recall = () => (kept && kept.token === token() ? kept.data : null);

// `by` is the sign in the data was read with: another account in this browser never sees it.
export const keep = (data, by) => {
    kept = {token: by, data};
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
    const read = {age, token: token()};
    try {
        const data = await readPassbook();
        if (read.age === age && read.token === token() && !recall()) keep(data, read.token);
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
