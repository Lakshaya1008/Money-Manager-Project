import {useEffect, useState} from "react";
import {Link} from "react-router";
import PropTypes from "prop-types";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {deletesSettled} from "../util/deletes.js";
import {formatDate, formatMoney, todayInputValue} from "../util/util.js";

// The working of the sum, as the server sent it.
export const SafeToSpendStamp = ({result}) => {
    const {payday, days, money, spentToday, bills, keep, perDay, leftToday, shortBy, expected, due} = result;
    if (!payday) {
        return (
            <p className="panel px-4 py-3 text-sm">
                <Link to="/profile" className="underline text-purple-700">Set your payday</Link> to see what is safe to spend today.
            </p>
        );
    }
    return (
        <section className="bg-white border-4 border-double border-[#1D4E89] rounded px-4 py-3 tabular-nums" aria-labelledby="safe">
            <h2 id="safe" className="text-sm text-gray-600">Safe to spend today</h2>
            <p className={`dot text-3xl break-words ${leftToday < 0 ? "text-[#8A1C1C]" : ""}`}>₹{formatMoney(Math.max(leftToday, 0))}</p>
            {leftToday < 0 && !shortBy && <p className="font-semibold text-[#8A1C1C]">₹{formatMoney(-leftToday)} over today’s share</p>}
            {shortBy > 0 && <p className="font-semibold text-[#8A1C1C]">You are ₹{formatMoney(shortBy)} short until payday</p>}
            <p className="text-sm text-gray-600">
                ₹{formatMoney(money + spentToday)} this morning, less ₹{formatMoney(bills)} of bills and ₹{formatMoney(keep)} to keep,
                over {days} {days === 1 ? "day" : "days"} to {formatDate(payday)}: ₹{formatMoney(perDay)} a day.
                {spentToday > 0 && ` Spent today: ₹${formatMoney(spentToday)}.`}
            </p>
            {due.length > 0 && (
                <ul className="flex flex-wrap gap-1 mt-2" aria-label="Bills before payday">
                    {due.map((bill) => (
                        <li key={`${bill.name}-${bill.date}`} className="border border-[#C9D8E6] rounded px-2 py-0.5 text-sm">
                            {bill.name} ₹{formatMoney(bill.amount)} · {formatDate(bill.date)}
                            {bill.date < todayInputValue() && <span className="text-[#8A1C1C] font-semibold"> overdue</span>}
                        </li>
                    ))}
                </ul>
            )}
            {expected > 0 && <p className="text-sm text-gray-600 mt-1">₹{formatMoney(expected)} expected before payday, not counted.</p>}
        </section>
    );
};
SafeToSpendStamp.propTypes = {result: PropTypes.object.isRequired};

// Asked again whenever the passbook's entries change, once any delete on its way has arrived.
const SafeToSpend = ({entries, deleted}) => {
    const [result, setResult] = useState(null);
    useEffect(() => {
        let current = true;
        deletesSettled()
            .then(() => axiosConfig.get(API_ENDPOINTS.SAFE_TO_SPEND))
            .then(({data}) => current && setResult(data))
            .catch(() => current && setResult(null)); // better no figure than an old one
        return () => {
            current = false;
        };
    }, [entries, deleted]);
    return result && <SafeToSpendStamp result={result}/>;
};
SafeToSpend.propTypes = {entries: PropTypes.array.isRequired, deleted: PropTypes.instanceOf(Set).isRequired};

export default SafeToSpend;
