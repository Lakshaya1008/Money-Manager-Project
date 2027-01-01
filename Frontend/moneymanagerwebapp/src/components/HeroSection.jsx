import {useState} from "react";
import {Link} from "react-router";
import {formatDate, formatMoney} from "../util/util.js";
import {parseLine, passbookRows} from "../util/passbook.js";
import {useSignedIn} from "../hooks/useSignedIn.js";

const START = [
    {id: 1, type: "income", name: "Salary", categoryName: "Salary", amount: 44000, date: "2026-03-01", accountId: 1},
    {id: 2, type: "expense", name: "Electricity bill", categoryName: "Bills", amount: 1840, date: "2026-03-10", accountId: 1},
    {id: 3, type: "expense", name: "Swiggy", categoryName: "Food", amount: 250, date: "2026-03-12", accountId: 1},
];
const ACCOUNTS = [{id: 1, openingBalance: 0}];

// The visitor tries the real entry line. Nothing is saved or sent.
const HeroSection = () => {
    const [line, setLine] = useState("");
    const [entries, setEntries] = useState(START);
    const [error, setError] = useState("");
    const signedIn = useSignedIn();
    const rows = passbookRows(entries, ACCOUNTS);

    const add = (e) => {
        e.preventDefault();
        const draft = parseLine(line || "120 chai and samosa");
        if (draft.error) return setError(draft.error);
        setError("");
        setLine("");
        setEntries((list) => [...list, {...draft, accountId: 1, id: list.length + 1, date: `2026-03-${draft.daysAgo ? 13 : 14}`}]);
    };

    return (
        <section className="max-w-5xl mx-auto px-4 pt-6 pb-12">
            <div className="flex flex-wrap items-end justify-between gap-4 mb-5">
                <h1 className="text-3xl sm:text-4xl font-semibold tracking-tight leading-tight max-w-2xl break-words">
                    Your money, written down like a bank passbook
                </h1>
                <div className="max-w-xs">
                    <p className="text-gray-600 mb-4">
                        Type “250 swiggy” and it goes in, with the balance worked out. See where it went, and take it all to Excel.
                    </p>
                    <Link to={signedIn ? "/dashboard" : "/signup"} className="press inline-block bg-purple-600 text-white px-6 py-3 rounded font-semibold hover:bg-purple-800">
                        Open your passbook
                    </Link>
                </div>
            </div>

            {/* The open passbook: blue cover around a ruled page. */}
            <div className="bg-purple-900 p-2 sm:p-4 rounded">
                <form onSubmit={add} className="flex gap-2">
                    <input value={line} onChange={(e) => setLine(e.target.value)} placeholder="120 chai and samosa"
                           aria-label="Try an entry" className="field grow min-w-0 text-xl" autoComplete="off" />
                    <button className="press shrink-0 whitespace-nowrap bg-white text-purple-900 rounded px-4 font-semibold cursor-pointer">Try it</button>
                </form>
                <p className="py-2 text-sm text-white/80" aria-live="polite">
                    {error || "An example page. Type a line and press Try it, nothing is saved"}
                </p>
                <div className="book">
                    <div className="row row-head" aria-hidden="true">
                        <span className="c-date">Date</span><span className="c-what">Particulars</span><span className="c-head">Head</span>
                        <span className="c-wd">Withdrawals</span><span className="c-dp">Deposits</span><span className="c-bal">Balance</span>
                    </div>
                    {rows.slice(0, 6).map((r) => (
                        <div key={r.key} className={`row ${r.id > START.length ? "print" : ""}`}>
                            <span className="c-date dot">{formatDate(r.date)}</span>
                            <span className="c-what uppercase truncate">{r.name}</span>
                            <span className="c-head">{r.categoryName}</span>
                            <span className="c-wd text-[#8A1C1C]">{r.type === "expense" && <><span className="sm-only">-</span>{formatMoney(r.amount)}</>}</span>
                            <span className="c-dp text-[#1F6B3A]">{r.type === "income" && <><span className="sm-only">+</span>{formatMoney(r.amount)}</>}</span>
                            <span className="c-bal">{formatMoney(r.balance)}</span>
                        </div>
                    ))}
                </div>
            </div>
        </section>
    );
};

export default HeroSection;
