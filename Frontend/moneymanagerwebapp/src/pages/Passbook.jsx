import {useEffect, useMemo, useRef, useState} from "react";
import {Link} from "react-router";
import toast from "react-hot-toast";
import Dashboard from "../components/Dashboard.jsx";
import Modal from "../components/Modal.jsx";
import PageTurn from "../components/PageTurn.jsx";
import SaveStamp from "../components/SaveStamp.jsx";
import {Charts, Totals} from "../components/Summary.jsx";
import EditExpenseForm from "../components/EditExpenseForm.jsx";
import EditIncomeForm from "../components/EditIncomeForm.jsx";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {formatDate, formatMoney} from "../util/util.js";
import {NEW_OTHER, chooseHead, isOther, moneyColumns, parseLine, passbookRows, sameEntry} from "../util/passbook.js";
import {deleteOnLeave} from "../util/leaveDelete.js";
import {keep, readPassbook, recall} from "../util/passbookStore.js";
import {useUser} from "../hooks/useUser.jsx";

const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);
const deleteUrl = (e) => (e.type === "income" ? API_ENDPOINTS.DELETE_INCOME : API_ENDPOINTS.DELETE_EXPENSE)(e.id);
const errorText = (error, fallback) => error.response?.data?.message || fallback;

const Passbook = () => {
    useUser();
    const [data, setData] = useState(recall); // {incomes, expenses, categories: {income, expense}}
    const opened = useRef(data); // the page as it opened, before any change made on it
    const [readBy] = useState(() => localStorage.getItem("token"));
    const [failed, setFailed] = useState(false);
    const [line, setLine] = useState("");
    const [picks, setPicks] = useState({}); // {kind, head} when the user overrules a guess
    const [saving, setSaving] = useState(false);
    const [hidden, setHidden] = useState(() => new Set());
    const [printed, setPrinted] = useState("");
    const [undo, setUndo] = useState(null); // {text, run}
    const [editing, setEditing] = useState(null);
    const undoTimer = useRef(null);
    const pending = useRef(null); // a delete waiting out its 5 seconds

    const load = async () => {
        setFailed(false);
        try {
            const fresh = await readPassbook();
            // A change made on the page meanwhile is newer than what was read. An equal reading redraws nothing.
            setData((shown) => (shown !== opened.current || same(shown, fresh) ? shown : fresh));
        } catch (error) {
            setFailed(true);
            toast.error(errorText(error, "Could not open your passbook"));
        }
    };

    // Sends a waiting delete when the page closes; keepalive lets it finish, and the token survives a logout.
    const sendPending = () => {
        const p = pending.current;
        if (!p) return;
        pending.current = null;
        clearTimeout(p.timer);
        deleteOnLeave(
            () => fetch(deleteUrl(p.entry), {method: "DELETE", keepalive: true, headers: {Authorization: `Bearer ${p.token}`}}),
            () => toast.error(`Could not delete ${p.entry.name}. It is still in your passbook.`));
    };

    useEffect(() => {
        load();
        window.addEventListener("pagehide", sendPending);
        return () => {
            window.removeEventListener("pagehide", sendPending);
            sendPending();
            clearTimeout(undoTimer.current);
        };
    }, []);

    // Kept for the next turn to this page, without the rows that are deleted or about to be.
    useEffect(() => {
        if (!data) return;
        const here = (type) => (e) => !hidden.has(`${type}-${e.id}`);
        keep({...data, incomes: data.incomes.filter(here("income")), expenses: data.expenses.filter(here("expense"))}, readBy);
    }, [data, hidden, readBy]);

    const rows = useMemo(
        () => (data ? passbookRows(data.incomes, data.expenses).filter((r) => !hidden.has(r.key)) : []),
        [data, hidden]);
    // Hidden rows are taken out before adding up, so the balance matches the list.
    const shown = useMemo(() => passbookRows(
        rows.filter((r) => r.type === "income"), rows.filter((r) => r.type === "expense")), [rows]);

    const parsed = line.trim() ? parseLine(line) : null;
    const draft = parsed && !parsed.error && picks.kind ? {...parsed, type: picks.kind} : parsed;
    const heads = draft && !draft.error && data ? data.categories[draft.type] : [];
    const hasOther = heads.some(isOther);
    const headId = draft && !draft.error
        ? chooseHead(picks.head, draft.name, heads, shown.filter((r) => r.type === draft.type)) : "";
    const columns = useMemo(() => moneyColumns(shown), [shown]);
    const pick = (key, value) => setPicks((p) => ({...p, [key]: value}));

    const offerUndo = (text, run) => {
        clearTimeout(undoTimer.current);
        setUndo({text, run});
        undoTimer.current = setTimeout(() => setUndo(null), 5000);
    };

    const unhide = (key) => setHidden((h) => new Set([...h].filter((k) => k !== key)));

    const commitDelete = async () => {
        const p = pending.current;
        if (!p) return;
        pending.current = null;
        clearTimeout(p.timer);
        try {
            await axiosConfig.delete(deleteUrl(p.entry));
        } catch (error) {
            unhide(p.entry.key);
            toast.error(errorText(error, `Could not delete ${p.entry.name}`));
        }
    };

    const remove = (entry) => {
        commitDelete();
        if (entry.key === printed) setPrinted("");
        setHidden((h) => new Set(h).add(entry.key));
        pending.current = {entry, token: localStorage.getItem("token"), timer: setTimeout(commitDelete, 5000)};
        offerUndo(`Deleted ${entry.name}`, () => {
            clearTimeout(pending.current?.timer);
            pending.current = null;
            unhide(entry.key);
        });
    };

    // Asks the server first, in case "Other" was made on another device since the page opened.
    const otherHead = async (type) => {
        const {data: list} = await axiosConfig.get(API_ENDPOINTS.GET_CATEGORY_BY_TYPE(type.toUpperCase()));
        const other = list.find(isOther)
            ?? (await axiosConfig.post(API_ENDPOINTS.ADD_CATEGORY, {name: "Other", type: type.toUpperCase()})).data;
        setData((d) => ({...d, categories: {...d.categories, [type]: [...list.filter((c) => c.id !== other.id), other]}}));
        return other.id;
    };

    const add = async (e) => {
        e.preventDefault();
        if (saving || !data) return;
        if (!draft || draft.error) { toast.error(draft?.error || "Type an amount and a name"); return; }
        const sent = line;
        setSaving(true);
        try {
            const url = draft.type === "income" ? API_ENDPOINTS.ADD_INCOME : API_ENDPOINTS.ADD_EXPENSE;
            const {data: saved} = await axiosConfig.post(url, {
                name: draft.name,
                amount: draft.amount,
                categoryId: headId === NEW_OTHER ? await otherHead(draft.type) : headId,
                // no date means "now" on the server
                ...(draft.daysAgo && {date: new Date(Date.now() - 864e5).toLocaleDateString("en-CA")}),
            });
            const entry = {...saved, type: draft.type, key: `${draft.type}-${saved.id}`};
            // anything typed while this was saving stays
            setLine((current) => (current === sent ? "" : current));
            setPicks((p) => (p === picks ? {} : p));
            setPrinted(entry.key);
            const list = draft.type === "income" ? "incomes" : "expenses";
            setData((d) => ({...d, [list]: [...d[list], saved]}));
            offerUndo(`Saved ${formatMoney(draft.amount)} ${draft.name}`, async () => {
                try {
                    await axiosConfig.delete(deleteUrl(entry));
                    setData((d) => ({...d, [list]: d[list].filter((x) => x.id !== saved.id)}));
                } catch (error) {
                    toast.error(errorText(error, "Could not undo"));
                }
            });
        } catch (error) {
            toast.error(errorText(error, "Could not save"));
        } finally {
            setSaving(false);
        }
    };

    const saveEdit = async (changes) => {
        const url = editing.type === "income" ? API_ENDPOINTS.UPDATE_INCOME : API_ENDPOINTS.UPDATE_EXPENSE;
        const list = editing.type === "income" ? "incomes" : "expenses";
        try {
            // Only the edited row is replaced: reading everything again could overwrite an entry added meanwhile.
            const {data: saved} = await axiosConfig.put(url(editing.id), changes);
            setData((d) => ({...d, [list]: d[list].map((x) => (x.id === saved.id ? saved : x))}));
            setEditing(null);
        } catch (error) {
            toast.error(errorText(error, "Could not save the change"));
        }
    };

    const EditForm = editing?.type === "income" ? EditIncomeForm : EditExpenseForm;

    return (
        <Dashboard>
            <main className="py-5 pb-36 lg:pb-24">
                <h1 className="text-2xl font-semibold mb-4">Passbook</h1>
                <div className="grid gap-4 min-[1400px]:grid-cols-[minmax(0,1fr)_360px] min-[1400px]:grid-rows-[auto_1fr] items-start">
                {data && <div className="min-[1400px]:col-start-2 min-[1400px]:row-start-1">
                    <Totals rows={shown} />
                    <a href="#charts" className="inline-block py-2 text-sm underline text-purple-700 min-[1400px]:hidden">Charts</a>
                </div>}
                <div className="min-w-0 min-[1400px]:col-start-1 min-[1400px]:row-start-1 min-[1400px]:row-span-2">
                {/* On small screens the entry line stays at the bottom, so you can add from anywhere. */}
                <div className="fixed inset-x-0 bottom-0 z-30 flex flex-col-reverse gap-2 bg-white border-t border-[#1D4E89] p-3 lg:static lg:flex-col lg:bg-transparent lg:border-0 lg:p-0">
                <form onSubmit={add} className="flex gap-2">
                    <input value={line} onChange={(e) => { if (!sameEntry(line, e.target.value)) setPicks({}); setLine(e.target.value); }} placeholder="250 swiggy"
                           aria-label="New entry" className="field grow min-w-0 text-xl" autoComplete="off" />
                    <button disabled={saving} className="press bg-purple-700 text-white rounded px-5 font-semibold cursor-pointer disabled:opacity-60">
                        {saving ? "Saving…" : "Add"}
                    </button>
                </form>
                <div className="text-sm text-gray-600 lg:min-h-12" aria-live="polite">
                    {!draft && (
                        <div className="hidden lg:flex flex-wrap items-center gap-2">
                            <span>Type an amount and a name. Try</span>
                            {["250 swiggy", "+45000 salary", "80 auto yesterday"].map((example) => (
                                <button key={example} type="button" onClick={() => setLine(example)}
                                        className="press bg-white border border-[#C9D8E6] rounded px-2 py-1 cursor-pointer">{example}</button>
                            ))}
                        </div>
                    )}
                    {draft?.error}
                    {draft && !draft.error && data && (
                        <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
                            <span><b>{draft.name}</b> · ₹{formatMoney(draft.amount)}
                                {draft.daysAgo ? " · yesterday" : ""}</span>
                            <select value={draft.type} onChange={(e) => pick("kind", e.target.value)} aria-label="Money in or spending" className="field py-1">
                                <option value="expense">Spending</option>
                                <option value="income">Money in</option>
                            </select>
                            <select value={headId} onChange={(e) => pick("head", Number(e.target.value))} aria-label="Head" className="field py-1">
                                {heads.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                                {!hasOther && <option value={NEW_OTHER}>Other</option>}
                            </select>
                        </div>
                    )}
                </div>
                </div>

                <section className="book lg:mt-2" style={{"--money-col": `${columns.amount}px`, "--balance-col": `${columns.balance}px`}}>
                    <p className="px-3 py-2 text-[13px] text-gray-600">Newest entry first</p>
                    <div className="row row-head" aria-hidden="true">
                        <span className="c-date">Date</span><span className="c-what">Particulars</span><span className="c-head">Head</span>
                        <span className="c-wd">Withdrawals</span><span className="c-dp">Deposits</span><span className="c-bal">Balance</span>
                    </div>
                    {!data && (failed
                        ? <p className="p-4">Could not open your passbook. <button onClick={load} className="underline cursor-pointer">Try again</button></p>
                        : <p className="p-4 text-gray-600">Opening your passbook…</p>)}
                    {data && !shown.length && <p className="p-4 text-gray-600">No entries yet. Your first one prints here.</p>}
                    {/* shortcut: every entry is drawn at once; page the list if passbooks reach a few thousand rows */}
                    {shown.map((r) => (
                        <div key={r.key} className={`row ${r.key === printed ? "print" : ""}`}>
                            <span className="c-date">{formatDate(r.date.slice(0, 10))}</span>
                            <button onClick={() => setEditing(r)} className="c-what uppercase text-left truncate cursor-pointer"
                                    aria-label={`Edit ${r.name}`}>{r.name}</button>
                            <span className="c-head truncate text-gray-700">{r.categoryName}</span>
                            <span className="c-wd text-[#8A1C1C]">{r.type === "expense" && <><i className="not-italic sm-only">-</i>{formatMoney(r.amount)}</>}</span>
                            <span className="c-dp text-[#1F6B3A]">{r.type === "income" && <><i className="not-italic sm-only">+</i>{formatMoney(r.amount)}</>}</span>
                            <span className="c-bal">{formatMoney(r.balance)}</span>
                            <button onClick={() => remove(r)} className="c-del press text-[#8A1C1C] text-xl cursor-pointer"
                                    aria-label={`Delete ${r.name}`}>×</button>
                        </div>
                    ))}
                    <PageTurn page="/dashboard" />
                </section>

                <p className="mt-3 text-sm">
                    <Link to="/filter" className="underline text-purple-700">Search statements and get Excel reports</Link>
                </p>
                </div>
                {data && <div id="charts" className="min-w-0 scroll-mt-4 min-[1400px]:col-start-2 min-[1400px]:row-start-2"><Charts rows={shown} /></div>}
                </div>

                {/* A new key each save, so it lands again. */}
                {shown.some((r) => r.key === printed) && <SaveStamp key={printed} />}

                {undo && (
                    <div role="status" className="pop fixed bottom-24 lg:bottom-4 inset-x-4 sm:left-auto sm:w-96 z-40 flex items-center justify-between gap-3 bg-gray-900 text-white rounded px-4 py-3">
                        <span className="truncate">{undo.text}</span>
                        <button onClick={() => { setUndo(null); undo.run(); }} className="font-semibold underline cursor-pointer">Undo</button>
                    </div>
                )}

                <Modal isOpen={!!editing} onClose={() => setEditing(null)} title={editing?.type === "income" ? "Edit income" : "Edit expense"}>
                    {editing && (
                        <EditForm onSave={saveEdit} categories={data?.categories[editing.type] ?? []}
                                  {...{[editing.type]: editing}} />
                    )}
                </Modal>
            </main>
        </Dashboard>
    );
};

export default Passbook;
