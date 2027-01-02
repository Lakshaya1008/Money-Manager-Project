import Dashboard from "../components/Dashboard.jsx";
import { useUser } from "../hooks/useUser.jsx";
import { Download, Mail, Search } from "lucide-react";
import { useEffect, useMemo, useState, useSyncExternalStore } from "react";
import axiosConfig from "../util/axiosConfig.jsx";
import { API_ENDPOINTS } from "../util/apiEndpoints.js";
import toast from "react-hot-toast";
import { formatDate, formatMoney } from "../util/util.js";
import { passbookRows, statementRows } from "../util/passbook.js";
import { readEntries } from "../util/passbookStore.js";
import { hiddenKeys, watchHidden } from "../util/deletes.js";
import Book from "../components/Book.jsx";
import { saveReport } from "../util/saveReport.js";

const sum = (list) => list.reduce((paise, t) => paise + Math.round(t.amount * 100), 0) / 100;

// The full report's dates as the server reads them: whole days.
const fullReport = ({ startDate, endDate, keyword }) => ({
    ...(startDate && { startDate: `${startDate}T00:00:00` }),
    ...(endDate && { endDate: `${endDate}T23:59:59` }),
    ...(keyword && { keyword }),
});

const Filter = () => {
    useUser();
    const [type, setType] = useState("income");
    const [applied, setApplied] = useState({type: "income"});
    const [hasMore, setHasMore] = useState(false);
    const [startDate, setStartDate] = useState("");
    const [endDate, setEndDate] = useState("");
    const [keyword, setKeyword] = useState("");
    const [sortField, setSortField] = useState("date");
    const [sortOrder, setSortOrder] = useState("desc");
    const [transactions, setTransactions] = useState([]);
    const [book, setBook] = useState(null); // {incomes, expenses}, read for "All entries"
    const hidden = useSyncExternalStore(watchHidden, hiddenKeys); // entries deleted or about to be
    const [loading, setLoading] = useState(true); // the page starts by reading
    const [failed, setFailed] = useState(null); // the search that could not be read
    const [saved, setSaved] = useState({}); // which download button -> what it says
    const [mail, setMail] = useState({}); // report kind -> what its email button says
    const sending = Object.values(mail).includes("Sending…");

    const PAGE_SIZE = 100;

    // All entries are read at once: each row's balance needs everything before it.
    const loadAll = async (filters) => {
        if (filters.startDate && filters.endDate && filters.startDate > filters.endDate) {
            toast.error("Start date cannot be after end date");
            return;
        }
        setLoading(true);
        setFailed(null);
        setApplied(filters);
        setTransactions([]);
        setBook(null);
        setHasMore(false);
        try {
            const [incomes, expenses] = await Promise.all([readEntries("income"), readEntries("expense")]);
            setBook({incomes, expenses});
        } catch (error) {
            setFailed(filters);
            toast.error(error.response?.data?.message || "Failed to fetch transactions");
        } finally {
            setLoading(false);
        }
    };

    // Page 0 starts a new search; later pages repeat the search that is on screen.
    const loadPage = async (filters, page) => {
        setLoading(true);
        setFailed(null);
        if (page === 0) {
            setApplied(filters);
            setTransactions([]);
            setHasMore(false);
        }
        try {
            const response = await axiosConfig.post(API_ENDPOINTS.APPLY_FILTERS, {...filters, page, size: PAGE_SIZE});
            setTransactions((current) => page === 0 ? response.data : [...current, ...response.data]);
            setHasMore(response.data.length === PAGE_SIZE);
        } catch (error) {
            if (page === 0) setFailed(filters); // a later page keeps its rows and the Load more button
            toast.error(error.response?.data?.message || "Failed to fetch transactions");
        } finally {
            setLoading(false);
        }
    };

    // The page opens on the latest income instead of an empty box.
    useEffect(() => {
        loadPage({type: "income", keyword: "", sortField: "date", sortOrder: "desc"}, 0);
    }, []);

    const handleSearch = (e) => {
        e.preventDefault();
        const filters = {type, keyword, sortField, sortOrder};
        if (startDate) filters.startDate = startDate;
        if (endDate) filters.endDate = endDate;
        // the file named beside "Download these" belonged to the last list
        if (!downloading("shown")) setSaved((current) => ({...current, shown: ""}));
        if (type === "all") loadAll(filters);
        else loadPage(filters, 0);
    };

    // Day 0 of a month is the last day of the month before it.
    const ranges = [
        ["This month", (y, m) => [new Date(y, m, 1), new Date(y, m + 1, 0)]],
        ["Last month", (y, m) => [new Date(y, m - 1, 1), new Date(y, m, 0)]],
        ["This year", (y) => [new Date(y, 0, 1), new Date(y, 11, 31)]],
    ];
    // Reads today's date on each click, so a tab left open overnight still fills the right period.
    const setRange = (range) => {
        const now = new Date();
        const [from, to] = range(now.getFullYear(), now.getMonth());
        setStartDate(from.toLocaleDateString("en-CA"));
        setEndDate(to.toLocaleDateString("en-CA"));
    };

    const parseBlobError = async (error) => {
        if (error.response?.data instanceof Blob) {
            try {
                return JSON.parse(await error.response.data.text()).message || "Failed to download report";
            } catch { return "Failed to download report"; }
        }
        return error.response?.data?.message || "Failed to download report";
    };

    const emailReport = async (kind) => {
        const say = (text) => setMail((current) => ({...current, [kind]: text}));
        say("Sending…");
        try {
            if (kind === "full") {
                await axiosConfig.post(API_ENDPOINTS.EMAIL_FULL_EXCEL, null, {params: fullReport({startDate, endDate, keyword})});
            } else {
                await axiosConfig.post(kind === "income" ? API_ENDPOINTS.EMAIL_INCOME_EXCEL : API_ENDPOINTS.EMAIL_EXPENSE_EXCEL);
            }
            say("Sent to your email");
        } catch (error) {
            say("");
            toast.error(error.response?.data?.message || "Failed to send report");
        }
    };

    const downloading = (button) => saved[button] === "Downloading…";

    // Every download button goes through here, so each one shows that it is working and then what it saved.
    const save = async (button, url, name, params) => {
        try {
            await saveReport(async () => (await axiosConfig.get(url, {params, responseType: "blob"})).data, name,
                (text) => setSaved((current) => ({...current, [button]: text})));
        } catch (error) {
            toast.error(await parseBlobError(error));
        }
    };

    const download = (kind) => save(kind,
        kind === "income" ? API_ENDPOINTS.DOWNLOAD_INCOME_EXCEL : API_ENDPOINTS.DOWNLOAD_EXPENSE_EXCEL, `${kind}_report.xlsx`);

    const downloadFull = (button, filters) => save(button, API_ENDPOINTS.DOWNLOAD_FULL_REPORT,
        `full_report_${filters.startDate || "all"}_to_${filters.endDate || "latest"}.xlsx`, fullReport(filters));

    const showAll = applied.type === "all";
    // Deleted entries are taken out before adding up, so each balance matches the passbook.
    const entries = useMemo(() => {
        if (!showAll) return transactions.filter((t) => !hidden.has(`${applied.type}-${t.id}`));
        if (!book) return [];
        const here = (kind) => (e) => !hidden.has(`${kind}-${e.id}`);
        return statementRows(passbookRows(book.incomes.filter(here("income")), book.expenses.filter(here("expense"))), applied);
    }, [showAll, transactions, book, hidden, applied]);
    const total = sum(entries);
    const signed = (amount) => `${applied.type === "income" ? "+" : "-"}₹${formatMoney(amount)}`;
    // The amount column is as wide as its longest figure, so none breaks or spills out. Names give up the room.
    // The print font's characters are all 0.6 of the font size wide.
    const longest = showAll ? 8 : entries.reduce((most, t) => Math.max(most, signed(t.amount).length), 8);
    const field = "field w-full";
    const label = "block text-sm font-medium mb-1";

    const handleDownloadFiltered = () => {
        // "All entries" is the full report, with the dates and search that are on screen.
        if (showAll) return downloadFull("shown", applied);
        const params = {type: applied.type, sortField: applied.sortField, sortOrder: applied.sortOrder};
        if (applied.startDate) params.startDate = `${applied.startDate}T00:00:00`;
        if (applied.endDate) params.endDate = `${applied.endDate}T23:59:59`;
        if (applied.keyword) params.keyword = applied.keyword;
        return save("shown", API_ENDPOINTS.DOWNLOAD_FILTERED_REPORT,
            `${applied.type}_filtered_${applied.startDate || "all"}_to_${applied.endDate || "latest"}.xlsx`, params);
    };

    return (
        <Dashboard activeMenu="Filters">
            <div className="py-5 pb-10">
                <h1 className="text-2xl font-semibold mb-4">Statements</h1>
                <div className="flex flex-col gap-4">
                        <section className="panel">
                            <h2 className="panel-head">Find entries</h2>
                            <form onSubmit={handleSearch} className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-[minmax(0,2fr)_repeat(5,minmax(0,1fr))] gap-3 p-4">
                                <div className="col-span-2 sm:col-span-1">
                                    <label htmlFor="keyword" className={label}>Search</label>
                                    <input value={keyword} id="keyword" placeholder="Name" className={field} onChange={e => setKeyword(e.target.value)} />
                                </div>
                                <div>
                                    <label className={label} htmlFor="type">Type</label>
                                    <select value={type} id="type" className={field} onChange={e => setType(e.target.value)}>
                                        <option value="income">Income</option>
                                        <option value="expense">Expense</option>
                                        <option value="all">All entries</option>
                                    </select>
                                </div>
                                <div>
                                    <label htmlFor="startdate" className={label}>Start date</label>
                                    <input value={startDate} id="startdate" type="date" className={field} onChange={e => setStartDate(e.target.value)} />
                                </div>
                                <div>
                                    <label htmlFor="enddate" className={label}>End date</label>
                                    <input value={endDate} id="enddate" type="date" className={field} onChange={e => setEndDate(e.target.value)} />
                                </div>
                                <div>
                                    <label htmlFor="sortfield" className={label}>Sort by</label>
                                    <select value={sortField} id="sortfield" className={field} onChange={e => setSortField(e.target.value)}>
                                        <option value="date">Date</option>
                                        <option value="amount">Amount</option>
                                        <option value="name">Name</option>
                                    </select>
                                </div>
                                <div>
                                    <label htmlFor="sortorder" className={label}>Order</label>
                                    <select value={sortOrder} id="sortorder" className={field} onChange={e => setSortOrder(e.target.value)}>
                                        <option value="asc">Ascending</option>
                                        <option value="desc">Descending</option>
                                    </select>
                                </div>
                                <div className="col-span-full flex flex-wrap items-center gap-2">
                                    {ranges.map(([name, range]) => (
                                        <button key={name} type="button" onClick={() => setRange(range)}
                                                className="press text-sm border border-[#C9D8E6] rounded px-2 py-1.5 cursor-pointer hover:bg-purple-50">
                                            {name}
                                        </button>
                                    ))}
                                <button disabled={loading} type="submit" className="press ml-auto flex items-center justify-center gap-2 bg-purple-600 text-white rounded px-6 py-2 font-semibold cursor-pointer">
                                    <Search size={16} /> Show entries
                                </button>
                                </div>
                            </form>
                        </section>

                    <section className="panel tabular-nums">
                        <div className="panel-head flex-wrap py-2">
                            <h2>{showAll ? "All entries" : applied.type === "income" ? "Income" : "Expenses"}
                                {entries.length > 0 && ` · ${entries.length} result${entries.length !== 1 ? "s" : ""}`}</h2>
                            {entries.length > 0 && (
                                <span aria-live="polite" className="flex flex-wrap items-center justify-end gap-2 min-w-0">
                                    {saved.shown && !downloading("shown") && <span className="text-sm break-all">{saved.shown}</span>}
                                    <button onClick={handleDownloadFiltered} disabled={downloading("shown")}
                                            className="press flex items-center gap-2 px-3 py-1.5 bg-purple-600 text-white text-sm rounded cursor-pointer disabled:opacity-60">
                                        <Download size={14} /> {downloading("shown") ? "Downloading…" : "Download these"}
                                    </button>
                                </span>
                            )}
                        </div>
                        {!loading && !failed && entries.length === 0 && <p className="p-4 text-gray-600">Nothing matches these filters</p>}
                        {!loading && failed && (
                            <p className="p-4">Could not fetch the entries.{" "}
                                <button type="button" className="underline text-purple-700 cursor-pointer py-1"
                                        onClick={() => (failed.type === "all" ? loadAll(failed) : loadPage(failed, 0))}>Try again</button></p>
                        )}
                        {showAll && entries.length > 0 && <Book rows={entries} className="border-0" />}
                        {!showAll && entries.length > 0 && (
                            <table className="w-full table-fixed">
                                <thead className="text-[13px] text-left">
                                    <tr className="border-b border-[#C9D8E6]">
                                        <th className="px-4 py-2 w-36 hidden sm:table-cell">Date</th>
                                        <th className="px-4 py-2">Particulars</th>
                                        <th className="px-4 py-2 hidden md:table-cell w-1/5">Head</th>
                                        <th className="px-4 py-2 text-right text-base" style={{width: `calc(${longest * .6}em + 2rem)`}}>
                                            <span className="text-[13px]">Amount</span></th>
                                    </tr>
                                </thead>
                                <tbody className="dot uppercase">
                                    {entries.map((t) => (
                                        <tr key={t.id} className="border-b border-[#C9D8E6]">
                                            <td className="px-4 py-3 text-sm whitespace-nowrap hidden sm:table-cell">{formatDate(t.date)}</td>
                                            <td className="px-4 py-3 truncate">{t.name}
                                                <span className="block sm:hidden text-[13px] text-gray-600">{formatDate(t.date)}</span></td>
                                            <td className="px-4 py-3 text-sm truncate text-gray-600 hidden md:table-cell">{t.categoryName}</td>
                                            <td className={`px-4 py-3 text-right whitespace-nowrap ${applied.type === "income" ? "text-[#1F6B3A]" : "text-[#8A1C1C]"}`}>
                                                {signed(t.amount)}</td>
                                        </tr>
                                    ))}
                                </tbody>
                            </table>
                        )}
                        {entries.length > 0 && (showAll
                            ? [["Money in shown", "income"], ["Spent shown", "expense"]]
                            : [["Total shown", null]]).map(([name, kind]) => (
                            <p key={name} className="flex justify-between gap-3 px-4 py-3 bg-purple-50 font-semibold">
                                <span>{name}</span>
                                <span className="dot">₹{formatMoney(kind ? sum(entries.filter((e) => e.type === kind)) : total)}</span>
                            </p>
                        ))}
                        {loading && <p className="p-4 text-gray-600">Loading entries…</p>}
                        {hasMore && !loading && (
                            <button type="button" className="w-full min-h-12 text-purple-700 underline cursor-pointer"
                                    onClick={() => loadPage(applied, Math.round(transactions.length / PAGE_SIZE))}>
                                Load more
                            </button>
                        )}
                    </section>

                        <section className="panel">
                            <h2 className="panel-head">Excel reports</h2>
                            <ul className="text-sm">
                                {[["income", "This month's income", () => download("income")],
                                    ["expense", "This month's expenses", () => download("expense")],
                                    ["full", "Full report, with the dates and search above",
                                        () => downloadFull("full", {startDate, endDate, keyword})]].map(([kind, name, start]) => (
                                    <li key={kind} aria-live="polite" className="flex flex-wrap items-center justify-end gap-x-2 px-4 min-h-12 border-b last:border-b-0 border-[#C9D8E6]">
                                        <span className="grow">{name}</span>
                                        <button onClick={start} disabled={downloading(kind)} aria-label={`Download ${kind} report`}
                                                aria-describedby={saved[kind] ? `saved-${kind}` : undefined} title="Download"
                                                className="press flex items-center gap-2 min-w-0 p-3 text-purple-700 cursor-pointer disabled:opacity-60 disabled:cursor-default">
                                            <Download size={16} className="shrink-0" />
                                            {saved[kind] && <span id={`saved-${kind}`} className="text-left break-all">{saved[kind]}</span>}
                                        </button>
                                        <button onClick={() => emailReport(kind)} disabled={sending} aria-label={`Email ${kind} report`} aria-describedby={mail[kind] ? `mail-${kind}` : undefined} title="Email to me"
                                                className="press flex items-center gap-2 min-w-0 p-3 -mr-3 text-purple-700 cursor-pointer disabled:opacity-60 disabled:cursor-default">
                                            <Mail size={16} className="shrink-0" />
                                            {mail[kind] && <span id={`mail-${kind}`} className="text-left break-all">{mail[kind]}</span>}
                                        </button>
                                    </li>
                                ))}
                            </ul>
                        </section>
                </div>
            </div>
        </Dashboard>
    );
};

export default Filter;