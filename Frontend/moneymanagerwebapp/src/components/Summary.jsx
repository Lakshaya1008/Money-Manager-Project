import {useState} from "react";
import {ChevronLeft, ChevronRight} from "lucide-react";
import CustomPieChart from "./CustomPieChart.jsx";
import CustomLineChart from "./CustomLineChart.jsx";
import {monthTotals, shiftMonth} from "../util/passbook.js";
import {formatMoney, prepareIncomeLineChartData, todayInputValue} from "../util/util.js";

const COLORS = ["#1D4E89", "#8A1C1C", "#1F6B3A", "#b45309", "#4A7AAE", "#be185d", "#0f766e", "#6b7280"];
const sum = (list) => list.reduce((paise, e) => paise + Math.round(e.amount * 100), 0) / 100;

const Panel = ({title, empty, children}) => (
    <div className="panel">
        <h2 className="panel-head text-sm">{title}</h2>
        <div className="p-2">{empty ? <p className="py-8 text-center text-sm text-gray-600">{empty}</p> : children}</div>
    </div>
);

const split = (rows) => [rows.filter((r) => r.type === "income"), rows.filter((r) => r.type === "expense")];

// rows: the passbook entries, newest first. Totals come from them, so they always match the list.
export const Totals = ({rows}) => {
    const thisMonth = todayInputValue().slice(0, 7);
    const [month, setMonth] = useState(thisMonth);
    // entries dated ahead can still be reached
    const last = [thisMonth, rows[0]?.date.slice(0, 7) ?? ""].sort()[1];
    const first = rows.at(-1)?.date.slice(0, 7) ?? thisMonth;
    const {income, expense} = monthTotals(rows, month);
    const arrow = "press p-2.5 cursor-pointer text-purple-700 disabled:opacity-30 disabled:cursor-default";
    return (
        <div className="panel tabular-nums">
            <div className="px-4 py-3 bg-purple-600 text-white">
                <p className="text-[13px]">Balance, all time</p>
                <p className="font-semibold text-3xl break-words">₹{formatMoney(rows[0]?.balance ?? 0)}</p>
            </div>
            <div className="flex items-center justify-between px-1.5 border-b border-[#C9D8E6]">
                <button type="button" onClick={() => setMonth(shiftMonth(month, -1))} disabled={month <= first}
                        aria-label="Earlier month" className={arrow}><ChevronLeft size={18} /></button>
                <h2 className="font-semibold" aria-live="polite">
                    {new Date(`${month}-01T00:00`).toLocaleDateString("en-GB", {month: "long", year: "numeric"})}
                </h2>
                <button type="button" onClick={() => setMonth(shiftMonth(month, 1))} disabled={month >= last}
                        aria-label="Later month" className={arrow}><ChevronRight size={18} /></button>
            </div>
            <dl>
                {[["Income", income, "text-[#1F6B3A]"], ["Spent", expense, "text-[#8A1C1C]"]].map(([label, value, color]) => (
                    <div key={label} className="flex items-baseline justify-between gap-3 px-4 py-2 border-b last:border-b-0 border-[#C9D8E6]">
                        <dt className="text-sm text-gray-600">{label}</dt>
                        <dd className={`font-semibold text-lg break-words min-w-0 ${color}`}>₹{formatMoney(value)}</dd>
                    </div>
                ))}
            </dl>
        </div>
    );
};

export const Charts = ({rows}) => {
    const [income, expense] = split(rows);
    const month = todayInputValue().slice(0, 7);
    // not Object.groupBy: phones below iOS 17.4 don't have it
    const groups = {};
    for (const e of expense) (groups[e.categoryName] ??= []).push(e);
    const byHead = Object.entries(groups)
        .map(([name, list]) => ({name, amount: sum(list)}));

    return (
        <div className="@container">
            <div className="grid @min-[640px]:grid-cols-2 gap-4 items-start">
                <Panel title="Spending by category" empty={!byHead.length && "No expenses yet."}>
                    <CustomPieChart data={byHead} colors={COLORS} label="Total expense"
                                    totalAmount={`₹${formatMoney(sum(expense))}`} showTextAnchor />
                </Panel>
                <div className="grid gap-4">
                    {[["Spending this month", expense, "#8A1C1C"], ["Income this month", income, "#1F6B3A"]].map(([title, list, color]) => {
                        const points = prepareIncomeLineChartData(list.filter((e) => e.date.startsWith(month)));
                        return (
                            <Panel key={title} title={title} empty={!points.length && "Nothing this month yet."}>
                                <CustomLineChart data={points} color={color} gradientId={`fill-${color.slice(1)}`} />
                            </Panel>
                        );
                    })}
                </div>
            </div>
        </div>
    );
};
