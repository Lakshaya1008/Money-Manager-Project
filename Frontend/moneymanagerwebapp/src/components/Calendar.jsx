import {useState} from "react";
import PropTypes from "prop-types";
import {ChevronLeft, ChevronRight} from "lucide-react";
import {shiftMonth, totalOf} from "../util/passbook.js";
import {formatMoney, todayInputValue} from "../util/util.js";

// a cell on a phone is narrow: 12.5K rather than 12,500
const short = new Intl.NumberFormat("en-GB", {notation: "compact", maximumFractionDigits: 1});
const DAYS = ["Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun"];

// rows: passbook entries. Each day shows what came in and what was spent; transfers are neither.
const Calendar = ({rows}) => {
    const [month, setMonth] = useState(todayInputValue().slice(0, 7));
    const [year, m] = month.split("-").map(Number);
    const blanks = (new Date(year, m - 1, 1).getDay() + 6) % 7; // Monday first
    const days = new Date(year, m, 0).getDate();
    const inMonth = rows.filter((r) => r.date.startsWith(month));
    const arrow = "press p-2.5 cursor-pointer text-purple-700";
    return (
        <section className="panel tabular-nums">
            <div className="panel-head py-1">
                <h2>Calendar</h2>
                <span className="flex items-center gap-1">
                    <button type="button" aria-label="Earlier month" className={arrow} onClick={() => setMonth(shiftMonth(month, -1))}><ChevronLeft size={18}/></button>
                    <span aria-live="polite">{new Date(year, m - 1, 1).toLocaleDateString("en-GB", {month: "long", year: "numeric"})}</span>
                    <button type="button" aria-label="Later month" className={arrow} onClick={() => setMonth(shiftMonth(month, 1))}><ChevronRight size={18}/></button>
                </span>
            </div>
            <ol className="grid grid-cols-7 gap-px bg-[#C9D8E6] text-center text-xs">
                {DAYS.map((d) => <li key={d} aria-hidden="true" className="bg-purple-50 py-1 font-semibold">{d}</li>)}
                {Array.from({length: blanks}, (_, i) => <li key={`blank${i}`} aria-hidden="true" className="bg-white"/>)}
                {Array.from({length: days}, (_, i) => {
                    const date = `${month}-${String(i + 1).padStart(2, "0")}`;
                    const on = inMonth.filter((r) => r.date.startsWith(date));
                    const income = totalOf(on.filter((r) => r.type === "income"));
                    const spent = totalOf(on.filter((r) => r.type === "expense"));
                    return (
                        <li key={date} className="bg-white min-h-14 py-1 min-w-0">
                            <span className="sr-only">{`${i + 1}: in ₹${formatMoney(income)}, spent ₹${formatMoney(spent)}`}</span>
                            <span aria-hidden="true" title={`In ₹${formatMoney(income)}, spent ₹${formatMoney(spent)}`}>
                                <span className={`block ${date === todayInputValue() ? "font-bold underline" : "text-gray-600"}`}>{i + 1}</span>
                                {income > 0 && <span className="block text-[#1F6B3A] truncate">+{short.format(income)}</span>}
                                {spent > 0 && <span className="block text-[#8A1C1C] truncate">-{short.format(spent)}</span>}
                            </span>
                        </li>
                    );
                })}
            </ol>
        </section>
    );
};
Calendar.propTypes = {rows: PropTypes.array.isRequired};

export default Calendar;
