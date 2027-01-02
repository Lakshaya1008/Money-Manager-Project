import {useEffect, useState} from "react";
import {Link} from "react-router";
import PropTypes from "prop-types";
import toast from "react-hot-toast";
import Dashboard from "../components/Dashboard.jsx";
import {Field} from "../components/Form.jsx";
import {useUser} from "../hooks/useUser.jsx";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {readAgain} from "../util/passbookStore.js";
import {accountLabel, isOther} from "../util/passbook.js";
import {chunksOf, headerOf, parseCsv, statementRows} from "../util/csv.js";
import {errorText, formatDate, formatMoney} from "../util/util.js";

const MAX_ROWS = 1000; // what one confirmation can add in good time
const COLUMNS = [["date", "Date"], ["description", "Description"], ["amount", "Amount, or money out"],
    ["credit", "Money in, if it has its own column"], ["mark", "Dr or Cr, if it has its own column"],
    ["reference", "Reference number, if any"]];
const NONE = {date: -1, description: -1, amount: -1, credit: -1, mark: -1, reference: -1, flip: false};
const asSaved = ({date, description, amount, credit, mark, reference, flip}) =>
    [date, description, amount, credit, mark, reference, flip ? 1 : 0].join(",");

const fileHash = async (file) => Array.from(new Uint8Array(await crypto.subtle.digest("SHA-256", await file.arrayBuffer())),
    (byte) => byte.toString(16).padStart(2, "0")).join("");

// the choice made for this account's last statement, if this file has those columns
const remembered = (account, width) => {
    const saved = account?.importColumns?.split(",").map(Number);
    if (saved?.length !== 7 || saved.some((n) => Number.isNaN(n) || n >= width)) return NONE;
    const [date, description, amount, credit, mark, reference, flip] = saved;
    return {date, description, amount, credit, mark, reference, flip: flip === 1};
};

const Rows = ({title, note, rows, picks, heads, onPick}) => rows.length > 0 && (
    <section className="panel">
        <h2 className="panel-head">{title} ({rows.length})</h2>
        {note && <p className="px-4 py-2 text-sm text-gray-600">{note}</p>}
        <ul>
            {rows.map((r) => {
                const options = heads[r.amount < 0 ? "EXPENSE" : "INCOME"];
                const pick = picks[r.id];
                return (
                    <li key={r.id} className="flex flex-wrap items-center gap-2 px-4 py-2 border-b last:border-b-0 border-[#C9D8E6]">
                        <label className="flex items-center gap-2 grow min-w-0">
                            {pick && <input type="checkbox" className="w-5 h-5 shrink-0 accent-[#1D4E89]" checked={pick.on}
                                            disabled={!options.length} onChange={(e) => onPick(r.id, {on: e.target.checked})}/>}
                            <span className="min-w-0">
                                <span className="block truncate">{r.description || "No description"}</span>
                                <span className="block text-sm text-gray-600">{formatDate(r.date)}</span>
                            </span>
                        </label>
                        <span className={`dot ${r.amount < 0 ? "text-[#8A1C1C]" : "text-[#1F6B3A]"}`}>
                            {r.amount < 0 ? "-" : "+"}₹{formatMoney(Math.abs(r.amount))}
                        </span>
                        {pick && (
                            <select aria-label={`Category for ${r.description}`} value={pick.categoryId ?? ""} className="field py-1 max-w-40"
                                    onChange={(e) => onPick(r.id, {categoryId: Number(e.target.value)})}>
                                {!options.length && <option value="">No category yet</option>}
                                {options.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                            </select>
                        )}
                    </li>
                );
            })}
        </ul>
    </section>
);
Rows.propTypes = {
    title: PropTypes.string.isRequired, note: PropTypes.string, rows: PropTypes.array.isRequired,
    picks: PropTypes.object.isRequired, heads: PropTypes.object.isRequired, onPick: PropTypes.func,
};

const Import = () => {
    useUser();
    const [setup, setSetup] = useState(null); // {accounts, heads}
    const [accountId, setAccountId] = useState("");
    const [file, setFile] = useState(null); // {table, hash, header}
    const [columns, setColumns] = useState(NONE);
    const [result, setResult] = useState(null); // {id, rows, picks, skipped}
    const [busy, setBusy] = useState(false);

    const load = async () => {
        try {
            const [accounts, categories] = await Promise.all(
                [API_ENDPOINTS.ACCOUNTS, API_ENDPOINTS.GET_ALL_CATEGORIES].map((url) => axiosConfig.get(url)));
            // a person is not a bank: there is no statement to import into one
            const open = accounts.data.filter((a) => !a.archived && a.type !== "PERSON");
            const heads = Object.fromEntries(["INCOME", "EXPENSE"].map((type) => [type, categories.data.filter((c) => c.type === type)]));
            setSetup({accounts: open, heads});
            setAccountId((current) => current || String(open.find((a) => a.isDefault)?.id ?? open[0]?.id ?? ""));
        } catch (error) {
            toast.error(errorText(error, "Could not open your accounts"));
        }
    };
    useEffect(() => {
        load();
    }, []);

    const account = setup?.accounts.find((a) => String(a.id) === accountId);

    const choose = async (chosen) => {
        setResult(null);
        setFile(null);
        if (!chosen) return;
        if (chosen.size > 1_000_000) return toast.error("Choose a file under 1 MB: one month or a few");
        let table;
        try {
            table = parseCsv(await chosen.text());
        } catch (error) {
            return toast.error(error.message);
        }
        const header = headerOf(table);
        if (header.length < 2 || table.length > 5000) return toast.error("This does not look like a statement saved as CSV, up to 5,000 lines");
        setFile({table, hash: await fileHash(chosen), header});
        setColumns(remembered(account, header.length));
    };

    const check = async (e) => {
        e.preventDefault();
        if (busy) return;
        if (columns.date < 0 || columns.amount < 0 || columns.description < 0) {
            return toast.error("Pick the date, description and amount columns");
        }
        const {rows, skipped, unreadable} = statementRows(file.table, columns);
        if (!rows.length) return toast.error("No rows with a date and an amount were found. Check the columns");
        if (rows.length > MAX_ROWS) return toast.error(`This file has ${rows.length} rows. Split it by month, ${MAX_ROWS} at most`);
        setBusy(true);
        try {
            const {data: {id}} = await axiosConfig.post(API_ENDPOINTS.IMPORTS, {
                accountId: Number(accountId), fileHash: file.hash, columns: asSaved(columns),
            });
            for (const chunk of chunksOf(rows)) {
                await axiosConfig.post(`${API_ENDPOINTS.IMPORTS}/${id}/rows`, {rows: chunk});
            }
            const {data: found} = await axiosConfig.get(`${API_ENDPOINTS.IMPORTS}/${id}`);
            const picks = Object.fromEntries(found.filter((r) => r.status !== "MATCHED").map((r) => {
                const heads = setup.heads[r.amount < 0 ? "EXPENSE" : "INCOME"];
                const categoryId = heads.find((c) => c.id === r.categoryId)?.id ?? (heads.find(isOther) ?? heads[0])?.id;
                return [r.id, {categoryId, on: r.status === "NEW" && Boolean(categoryId)}];
            }));
            setResult({id, rows: found, picks, skipped, unreadable});
        } catch (error) {
            toast.error(errorText(error, "Could not check the file"));
        } finally {
            setBusy(false);
        }
    };

    const onPick = (id, change) => setResult((r) => ({...r, picks: {...r.picks, [id]: {...r.picks[id], ...change}}}));

    const chosen = result ? Object.entries(result.picks).filter(([, p]) => p.on) : [];

    const add = async () => {
        if (busy) return;
        setBusy(true);
        try {
            const {data} = await axiosConfig.post(`${API_ENDPOINTS.IMPORTS}/${result.id}/confirm`,
                {rows: chosen.map(([id, p]) => ({id: Number(id), categoryId: p.categoryId}))});
            readAgain();
            toast.success(`Added ${data.added} ${data.added === 1 ? "entry" : "entries"}`);
            setResult(null);
            setFile(null);
            await load();
        } catch (error) {
            toast.error(errorText(error, "Could not add them"));
        } finally {
            setBusy(false);
        }
    };

    const group = (status) => result.rows.filter((r) => r.status === status);

    return (
        <Dashboard activeMenu="Filters">
            <main className="py-5 pb-10 max-w-3xl flex flex-col gap-4">
                <div>
                    <h1 className="text-2xl font-semibold">Import a bank statement</h1>
                    <p className="text-sm text-gray-600">Save the statement as CSV. The file is read here; only its rows are sent,
                        and they are cleared after 30 days.</p>
                </div>
                {!setup && <p className="text-gray-600">Opening your accounts…</p>}
                {setup && (
                    <section className="panel p-4">
                        <Field label="Account">
                            <select value={accountId} className="field w-full" disabled={busy}
                                    onChange={(e) => { setAccountId(e.target.value); setFile(null); setResult(null); }}>
                                {setup.accounts.map((a) => <option key={a.id} value={a.id}>{accountLabel(a)}</option>)}
                            </select>
                        </Field>
                        <Field label="Statement (CSV)">
                            <input key={accountId} type="file" accept=".csv,text/csv" disabled={busy}
                                   onChange={(e) => choose(e.target.files[0])} className="field w-full"/>
                        </Field>
                        {file && (
                            <form onSubmit={check}>
                                <div className="grid sm:grid-cols-2 gap-x-3">
                                    {COLUMNS.map(([key, label]) => (
                                        <Field key={key} label={label}>
                                            <select value={columns[key]} className="field w-full" disabled={busy}
                                                    onChange={(e) => { setColumns({...columns, [key]: Number(e.target.value)}); setResult(null); }}>
                                                <option value={-1}>None</option>
                                                {file.header.map((name, i) => <option key={i} value={i}>{name.trim() || `Column ${i + 1}`}</option>)}
                                            </select>
                                        </Field>
                                    ))}
                                </div>
                                {columns.credit < 0 && columns.mark < 0 && (
                                    <label className="flex items-center gap-2 mb-3 text-sm">
                                        <input type="checkbox" checked={columns.flip} disabled={busy} className="w-5 h-5 shrink-0 accent-[#1D4E89]"
                                               onChange={(e) => { setColumns({...columns, flip: e.target.checked}); setResult(null); }}/>
                                        Amounts without a minus are money spent (some card statements)
                                    </label>
                                )}
                                <button type="submit" disabled={busy} className="add-btn px-6 disabled:opacity-60">
                                    {busy ? "Working…" : "Check the file"}
                                </button>
                            </form>
                        )}
                    </section>
                )}
                {result && (
                    <>
                        {result.skipped > 0 && <p className="text-sm text-gray-600">{result.skipped} lines without a date and an amount,
                            such as headings and totals, were left out.</p>}
                        {result.unreadable.length > 0 && (
                            <p role="alert" className="text-sm text-[#8A1C1C]">
                                Not read, as they have more columns than the rest (often a comma in the description): lines{" "}
                                {result.unreadable.slice(0, 20).join(", ")}{result.unreadable.length > 20 && " and more"}. Add these yourself.
                            </p>
                        )}
                        <Rows title="New" rows={group("NEW")} picks={result.picks} heads={setup.heads} onPick={onPick}/>
                        <Rows title="Unclear" note="These may already be in your passbook. Tick only the ones that are not."
                              rows={group("UNCLEAR")} picks={result.picks} heads={setup.heads} onPick={onPick}/>
                        <Rows title="Already in your passbook" rows={group("MATCHED")} picks={result.picks} heads={setup.heads}/>
                        <p className="text-sm text-gray-600">Cash withdrawals and card bill payments are transfers, not spending:
                            leave them unticked and add them with Transfer.</p>
                        <div className="flex flex-wrap items-center gap-3">
                            <button type="button" onClick={add} disabled={busy || !chosen.length} className="add-btn px-6 disabled:opacity-60">
                                {busy ? "Working…" : `Add ${chosen.length} ${chosen.length === 1 ? "entry" : "entries"}`}
                            </button>
                            <Link to="/dashboard" className="underline text-purple-700 text-sm">Back to the passbook</Link>
                        </div>
                    </>
                )}
            </main>
        </Dashboard>
    );
};

export default Import;
