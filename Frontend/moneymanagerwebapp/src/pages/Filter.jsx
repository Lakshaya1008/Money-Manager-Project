import Dashboard from "../components/Dashboard.jsx";
import { useUser } from "../hooks/useUser.jsx";
import { Download, Mail, Search } from "lucide-react";
import { useEffect, useMemo, useState, useSyncExternalStore } from "react";
import { Link } from "react-router";
import axiosConfig from "../util/axiosConfig.jsx";
import { API_ENDPOINTS } from "../util/apiEndpoints.js";
import toast from "react-hot-toast";
import { broughtForward, passbookRows, statementRows, totalOf as sum, spendable} from "../util/passbook.js";
import { readEntries } from "../util/passbookStore.js";
import { hiddenKeys, watchHidden } from "../util/deletes.js";
import Book, { Line } from "../components/Book.jsx";
import Calendar from "../components/Calendar.jsx";
import { saveReport } from "../util/saveReport.js";

// The full report's dates as the server reads them: whole days.
const fullReport = ({ startDate, endDate, keyword, account }) => ({
    ...(account && { accountId: account }),
    ...(startDate && { startDate: `${startDate}T00:00:00` }),
    ...(endDate && { endDate: `${endDate}T23:59:59` }),
    ...(keyword && { keyword }),
});

// what the page opens on
const FIRST = {type: "income", keyword: "", sortField: "date", sortOrder: "desc"};
const PAGE_SIZE = 100;
const financialYear = (start) => [new Date(start, 3, 1), new Date(start + 1, 2, 31)];

const Filter = () => {
    useUser();
    const [type, setType] = useState("income");
    const [account, setAccount] = useState(0); // 0 for all
    const [applied, setApplied] = useState(FIRST);
    const [limit, setLimit] = useState(PAGE_SIZE); // how many of the results are on screen
    const [startDate, setStartDate] = useState("");
    const [endDate, setEndDate] = useState("");
    const [keyword, setKeyword] = useState("");
    const [sortField, setSortField] = useState("date");
    const [sortOrder, setSortOrder] = useState("desc");
    const [book, setBook] = useState(null); // {entries, accounts}
    const hidden = useSyncExternalStore(watchHidden, hiddenKeys); // entries deleted or about to be
    const [loading, setLoading] = useState(false);
    const [saved, setSaved] = useState({}); // which download button -> what it says
    const [mail, setMail] = useState({}); // report kind -> what its email button says
    const sending = Object.values(mail).includes("Sending…");

    // Everything is read at once: each row's balance needs all that came before it.
    const show = async (filters) => {
        if (filters.startDate && filters.endDate && filters.startDate > filters.endDate) {
            toast.error("Start date cannot be after end date");
            return;
        }
        setLoading(true);
        try {
            setBook(await readEntries());
            setApplied(filters);
            setLimit(PAGE_SIZE);
        } catch (error) {
            toast.error(error.response?.data?.message || "Failed to fetch transactions");
        } finally {
            setLoading(false);
        }
    };

    // The page opens on the latest income instead of an empty box.
    useEffect(() => {
        show(FIRST);
    }, []);

    const handleSearch = (e) => {
        e.preventDefault();
        const filters = {type, keyword, sortField, sortOrder, ...(account && {account})};
        if (startDate) filters.startDate = startDate;
        if (endDate) filters.endDate = endDate;
        // the file named beside "Download these" belonged to the last list
        if (!downloading("shown")) setSaved((current) => ({...current, shown: ""}));
        show(filters);
    };

    // Day 0 of a month is the last day of the month before it.
    const ranges = [
        ["This month", (y, m) => [new Date(y, m, 1), new Date(y, m + 1, 0)]],
        ["Last month", (y, m) => [new Date(y, m - 1, 1), new Date(y, m, 0)]],
        ["This year", (y) => [new Date(y, 0, 1), new Date(y, 11, 31)]],
        // April to March
        ["This financial year", (y, m) => financialYear(m < 3 ? y - 1 : y)],
        ["Last financial year", (y, m) => financialYear(m < 3 ? y - 2 : y - 1)],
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
    const rows = useMemo(() => (book
        ? passbookRows(book.entries.filter((t) => !hidden.has(String(t.id))), book.accounts, applied.account)
        : []), [book, hidden, applied.account]);
    const entries = useMemo(() => {
        const found = statementRows(rows, applied);
        return applied.type === "all" ? found : found.filter((t) => t.type === applied.type);
    }, [rows, applied]);
    const onScreen = useMemo(() => entries.slice(0, limit), [entries, limit]);
    const all = entries.length <= limit;
    // A running balance means something only where the rows follow one another: every kind, by date.
    const ruled = showAll && applied.sortField === "date";
    // brought and carried forward also go while a name is searched: the rows then skip entries
    const ends = useMemo(() => (ruled && !applied.keyword && entries.length ? {
        brought: broughtForward(entries, book.accounts, applied.account, applied.sortOrder),
        carried: (applied.sortOrder === "desc" ? entries[0] : entries.at(-1)).balance,
    } : null), [ruled, entries, book, applied]);
    // Each total adds up the column it stands under.
    const totals = useMemo(() => {
        const of = (type) => sum(entries.filter((e) => e.type === type));
        const transfers = entries.filter((e) => e.type === "transfer");
        // on one account a transfer comes in or goes out; across all of them it only moves
        const moved = applied.account
            ? [{label: "Moved in", moneyIn: sum(transfers.filter((e) => e.incoming)), moved: true},
                {label: "Moved out", spent: sum(transfers.filter((e) => !e.incoming)), moved: true}]
                .filter((t) => (t.moneyIn ?? t.spent) > 0)
            : [];
        if (showAll) return [{label: "Money in shown", moneyIn: of("income")}, {label: "Spent shown", spent: of("expense")}, ...moved];
        if (applied.type !== "transfer") return [{label: "Total shown", [applied.type === "income" ? "moneyIn" : "spent"]: sum(entries)}];
        return applied.account ? moved : [{label: "Total moved", spent: sum(entries), moved: true}];
    }, [entries, showAll, applied]);
    // cards and people are not in the all-accounts balance, so what goes through them does not add up with it
    const aside = ends && !applied.account && entries.some((e) =>
        book.accounts.some((a) => !spendable(a) && (a.id === e.accountId || a.id === e.toAccountId)));
    const figures = useMemo(() => [
        ...totals.map((t) => ({amount: t.moneyIn ?? t.spent, balance: 0})),
        ...(ends ? [{amount: 0, balance: ends.brought}, {amount: 0, balance: ends.carried}] : []),
    ], [totals, ends]);
    const end = (top) => {
        if (!ends) return null;
        return (applied.sortOrder === "desc") === top
            ? <Line label="Carried forward" balance={ends.carried}/>
            : <Line label="Brought forward" balance={ends.brought}/>;
    };
    const field = "field w-full";
    const label = "block text-sm font-medium mb-1";

    const handleDownloadFiltered = () => {
        // "All entries" is the full report, with the dates and search that are on screen.
        if (showAll) return downloadFull("shown", applied);
        const params = {type: applied.type, sortField: applied.sortField, sortOrder: applied.sortOrder,
            ...(applied.account && {accountId: applied.account})};
        if (applied.startDate) params.startDate = `${applied.startDate}T00:00:00`;
        if (applied.endDate) params.endDate = `${applied.endDate}T23:59:59`;
        if (applied.keyword) params.keyword = applied.keyword;
        return save("shown", API_ENDPOINTS.DOWNLOAD_FILTERED_REPORT,
            `${applied.type}_filtered_${applied.startDate || "all"}_to_${applied.endDate || "latest"}.xlsx`, params);
    };

    return (
        <Dashboard activeMenu="Filters">
            <div className="py-5 pb-10">
                <h1 className="text-2xl font-semibold">Statements</h1>
                <p className="mb-4 text-sm"><Link to="/import" className="underline text-purple-700">Import a bank statement</Link></p>
                <div className="flex flex-col gap-4">
                        <section className="panel">
                            <h2 className="panel-head">Find entries</h2>
                            <form onSubmit={handleSearch} className="grid grid-cols-2 sm:grid-cols-3 xl:grid-cols-[minmax(0,2fr)_repeat(6,minmax(0,1fr))] gap-3 p-4">
                                <div className="col-span-2 sm:col-span-1">
                                    <label htmlFor="keyword" className={label}>Search</label>
                                    <input value={keyword} id="keyword" placeholder="Name" className={field} onChange={e => setKeyword(e.target.value)} />
                                </div>
                                <div>
                                    <label className={label} htmlFor="type">Type</label>
                                    <select value={type} id="type" className={field} onChange={e => setType(e.target.value)}>
                                        <option value="income">Income</option>
                                        <option value="expense">Expense</option>
                                        <option value="transfer">Transfers</option>
                                        <option value="all">All entries</option>
                                    </select>
                                </div>
                                <div>
                                    <label className={label} htmlFor="account">Account</label>
                                    <select value={account} id="account" className={field} onChange={e => setAccount(Number(e.target.value))}>
                                        <option value={0}>All accounts</option>
                                        {book?.accounts.map((a) => <option key={a.id} value={a.id}>{a.name}</option>)}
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
                            <h2>{{income: "Income", expense: "Expenses", transfer: "Transfers", all: "All entries"}[applied.type]}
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
                        {!loading && entries.length === 0 && <p className="p-4 text-gray-600">Nothing matches these filters</p>}
                        {loading && <p className="p-4 text-gray-600">Loading entries…</p>}
                        {entries.length > 0 && (
                            <Book rows={onScreen} noBalance={!ruled} figures={figures} className="border-0!" message={end(true)}
                                  bottom={<>
                                      {!all && (
                                          <button type="button" className="w-full min-h-12 text-purple-700 underline cursor-pointer border-t border-[#C9D8E6]"
                                                  onClick={() => setLimit((n) => n + PAGE_SIZE)}>
                                              Show more
                                          </button>
                                      )}
                                      {all && end(false)}
                                      {totals.map((t) => <Line key={t.label} {...t}/>)}
                                      {aside && <p className="px-3 py-2 text-sm text-gray-600 border-t border-[#C9D8E6]">
                                          The balance leaves out cards and money lent or borrowed, so their entries do not add up with it.</p>}
                                  </>}/>
                        )}
                    </section>

                        {book && <Calendar rows={rows}/>}

                        <section className="panel">
                            <h2 className="panel-head">Excel reports</h2>
                            <ul className="text-sm">
                                {[["income", "This month's income", () => download("income")],
                                    ["expense", "This month's expenses", () => download("expense")],
                                    ["full", "Full report of all accounts, with the dates and search above",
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