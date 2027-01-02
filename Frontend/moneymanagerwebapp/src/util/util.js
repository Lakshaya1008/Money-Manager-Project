// REMOVED: moment.js dependency (67KB legacy library, maintenance-only since 2020).
// Replaced with native Intl.DateTimeFormat — zero bundle cost, same output.

export const addThousandsSeparator = (num) => {
    if (num == null || isNaN(num)) return "";

    const isNegative = Number(num) < 0;
    const absNum = Math.abs(Number(num)).toString();
    const parts = absNum.split(".");

    let integerPart = parts[0];
    const fractionalPart = parts[1];

    // Indian numbering: last 3 digits, then groups of 2
    const lastThree = integerPart.substring(integerPart.length - 3);
    const otherNumbers = integerPart.substring(0, integerPart.length - 3);

    if (otherNumbers !== "") {
        integerPart = otherNumbers.replace(/\B(?=(\d{2})+(?!\d))/g, ",") + "," + lastThree;
    } else {
        integerPart = lastThree;
    }

    const formatted = fractionalPart ? `${integerPart}.${fractionalPart}` : integerPart;
    return isNegative ? `-${formatted}` : formatted;
};

// A date with no time is read as local midnight, not UTC, so it never slips a day.
const toDate = (date) => typeof date === "string" ? new Date(date.length === 10 ? `${date}T00:00` : date) : date;
const show = (date, options) => {
    const d = date && toDate(date);
    return d && !isNaN(d.getTime()) ? new Intl.DateTimeFormat("en-GB", options).format(d) : "";
};

// "29 Dec 2026", the one date style in the app
export const formatDate = (date) => show(date, {day: "numeric", month: "short", year: "numeric"});

// "29 Dec" for chart axis labels
export const formatDateShort = (date) => show(date, {day: "numeric", month: "short"});

// "March 2025" — replaces moment().format("MMMM YYYY")
// Today's date as yyyy-mm-dd in the user's own time zone.
export const todayInputValue = () => new Date().toLocaleDateString("en-CA");

export const currentMonthLabel = () =>
    new Intl.DateTimeFormat("en-GB", { month: "long", year: "numeric" }).format(new Date());

export const formatMoney = (n) => {
    const [whole, paise] = Math.abs(n).toFixed(2).split(".");
    return `${n < 0 ? "-" : ""}${addThousandsSeparator(whole)}${paise === "00" ? "" : `.${paise}`}`;
};

export const prepareIncomeLineChartData = (data = []) => {
    const groupedByDate = data.reduce((acc, item) => {
        const dateKey = item.date ? item.date.split("T")[0] : "unknown";
        if (!acc[dateKey]) {
            acc[dateKey] = { date: dateKey, totalAmount: 0, items: [] };
        }
        acc[dateKey].totalAmount += item.amount;
        acc[dateKey].items.push(item);
        return acc;
    }, {});

    let chartData = Object.values(groupedByDate);
    chartData.sort((a, b) => new Date(a.date) - new Date(b.date));
    chartData = chartData.map((dataPoint) => ({
        ...dataPoint,
        month: formatDateShort(dataPoint.date),
    }));

    return chartData;
};

// the server's own words when it says why, else ours
export const errorText = (error, fallback) => error.response?.data?.message || fallback;
