import {lazy, Suspense} from "react";
import {Link} from "react-router";
import {passbookRows} from "../util/passbook.js";
import {todayInputValue} from "../util/util.js";
import {useSignedIn} from "../hooks/useSignedIn.js";
import {loadPage} from "../util/pageLoad.js";

const Charts = lazy(() => loadPage(() => import("./Summary.jsx")).then((m) => ({default: m.Charts})));

// Made-up entries dated in the current month, so the real charts have something to draw.
const month = todayInputValue().slice(0, 7);
const entry = (id, day, categoryName, amount, type = "expense") =>
    ({id, type, categoryName, amount, date: `${month}-${day}`, accountId: 1});
const SAMPLE = passbookRows(
    [entry(1, "01", "Salary", 44000, "income"), entry(2, "09", "Freelance", 6500, "income"),
        entry(3, "02", "Rent", 12000), entry(4, "05", "Food", 1450), entry(5, "08", "Bills", 1840),
        entry(6, "11", "Transport", 620), entry(7, "14", "Food", 980), entry(8, "18", "Shopping", 2300)],
    [{id: 1, openingBalance: 0}]);

// What the app does, one ruled line each: the feature, how it works, and what it looks like.
const FEATURES = [
    ["One line is one entry", "No form to fill in. Start with + for money coming in, or add the word yesterday.",
        ["250 swiggy", "+45000 salary", "80 auto yesterday"]],
    ["Your own categories", "Name your heads and give each an icon. The entry line picks one, and you can change it.",
        ["Food", "Rent", "Transport", "Salary"]],
    ["Statements you can search", "Filter by type, dates and name, sort by date or amount, then download it as Excel.",
        ["This month", "Last month", "This year"]],
    ["It comes to your email", "Have a report sent to you. A daily reminder is there too, and you can switch it off.",
        ["Income report", "Expense report", "Daily reminder"]],
    ["Mistakes are easy to fix", "Undo a new entry or a delete within five seconds. Tap any name later to edit it.",
        ["Saved 250 Swiggy. Undo"]],
];

const ProductShowcase = () => {
    const signedIn = useSignedIn();
    return (
        <>
            <section className="max-w-5xl mx-auto px-4">
                <div className="bg-white border-t-4 border-purple-600">
                    {FEATURES.map(([title, text, examples]) => (
                        <div key={title} className="grid md:grid-cols-[minmax(0,3fr)_minmax(0,4fr)_minmax(0,3fr)] gap-x-6 gap-y-2 px-4 sm:px-6 py-6 border-b border-[#C9D8E6]">
                            <h2 className="text-lg font-semibold">{title}</h2>
                            <p className="text-gray-600">{text}</p>
                            <ul className="dot text-[15px] leading-7">
                                {examples.map((e) => <li key={e}>{e}</li>)}
                            </ul>
                        </div>
                    ))}
                </div>
            </section>
            <section className="max-w-5xl mx-auto px-4 py-12">
                <h2 className="text-2xl sm:text-3xl font-semibold">See where it went</h2>
                <p className="mt-2 mb-5 text-gray-600">Charts are drawn from your entries. These use made-up ones</p>
                <Suspense fallback={<div className="min-h-[500px]" />}><Charts rows={SAMPLE} /></Suspense>
            </section>
            <section className="bg-purple-900 text-white">
                <div className="max-w-5xl mx-auto px-4 py-12 flex flex-wrap items-center justify-between gap-6">
                    <div>
                        <h2 className="text-2xl sm:text-3xl font-semibold">{signedIn ? "Back to your pages" : "Start your first page"}</h2>
                        <p className="mt-2 text-white/80">Free to use, on your phone or computer</p>
                    </div>
                    <Link to={signedIn ? "/dashboard" : "/signup"} className="press bg-white text-purple-900 px-6 py-3 rounded font-semibold">Open your passbook</Link>
                </div>
            </section>
        </>
    );
};

export default ProductShowcase;
