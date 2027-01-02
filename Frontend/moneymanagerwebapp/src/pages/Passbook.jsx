import {useEffect, useMemo, useRef, useState, useSyncExternalStore} from "react";
import {Link} from "react-router";
import toast from "react-hot-toast";
import Dashboard from "../components/Dashboard.jsx";
import Modal from "../components/Modal.jsx";
import Book from "../components/Book.jsx";
import PageTurn from "../components/PageTurn.jsx";
import SaveStamp from "../components/SaveStamp.jsx";
import {Budgets, Charts, Totals, Unusual} from "../components/Summary.jsx";
import SafeToSpend from "../components/SafeToSpend.jsx";
import Slip from "../components/Slip.jsx";
import axiosConfig, {renew} from "../util/axiosConfig.jsx";
import {sessionEnded} from "../util/session.js";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {errorText, formatMoney} from "../util/util.js";
import {NEW_OTHER, chooseHead, isOther, keyFor, openingOf, parseLine, passbookRows, sameEntry, sources} from "../util/passbook.js";
import {hiddenKeys, hide, sendDelete, unhide, watchHidden} from "../util/deletes.js";
import {keep, readPassbook, recall, signedInId} from "../util/passbookStore.js";
import {useUser} from "../hooks/useUser.jsx";

const same = (a, b) => JSON.stringify(a) === JSON.stringify(b);
const deleteUrl = (e) => API_ENDPOINTS.TRANSACTION(e.id);
// the account with this id is still the one signed in
const signedInAs = (id) => signedInId() === id && !!localStorage.getItem("token");

const Passbook = () => {
    useUser();
    const [data, setData] = useState(recall); // {entries, accounts, unbalanced, categories: {income, expense}}
    const opened = useRef(data); // the page as it opened, before any change made on it
    const [readBy] = useState(signedInId);
    const [failed, setFailed] = useState(false);
    const [line, setLine] = useState("");
    const [picks, setPicks] = useState({}); // {kind, head, source} when the user overrules a guess
    const [saving, setSaving] = useState(false);
    const hidden = useSyncExternalStore(watchHidden, hiddenKeys); // entries deleted or about to be
    const [printed, setPrinted] = useState("");
    const [undo, setUndo] = useState(null); // {text, run}
    const [slip, setSlip] = useState(null); // {entry} while the slip is open; no entry for a new one
    const [tab, setTab] = useState(0); // the account shown, 0 for all
    const sentKey = useRef(null);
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
        // another tab may have renewed the token since the delete was asked for
        const token = signedInAs(p.by) ? localStorage.getItem("token") : p.token;
        sendDelete(p.entry.key,
            () => fetch(deleteUrl(p.entry), {method: "DELETE", keepalive: true, headers: {Authorization: `Bearer ${token}`}}),
            () => toast.error(`Could not delete ${p.entry.name}. It is back in your passbook.`));
    };

    useEffect(() => {
        load();
        window.addEventListener("pagehide", sendPending);
        return () => {
            window.removeEventListener("pagehide", sendPending);
            // turning to another page of the app can still renew the token, closing the tab cannot
            if (signedInAs(pending.current?.by)) commitDelete();
            else sendPending();
            clearTimeout(undoTimer.current);
        };
    }, []);

    // Kept for the next turn to this page. Deleted rows are left out where they are shown.
    useEffect(() => {
        if (data) keep(data, readBy);
    }, [data, readBy]);

    // Hidden entries are taken out before adding up, so the balance matches the list.
    const live = useMemo(() => (data ? data.entries.filter((t) => !hidden.has(String(t.id))) : []), [data, hidden]);
    const all = useMemo(() => (data ? passbookRows(live, data.accounts) : []), [data, live]);
    const shown = useMemo(() => (data && tab ? passbookRows(live, data.accounts, tab) : all), [data, live, all, tab]);
    const open = data?.accounts.filter((a) => !a.archived) ?? [];
    const from = data ? sources(data.accounts) : [];
    const source = from.find((s) => s.value === (picks.source
        ?? `${tab || open.find((a) => a.isDefault)?.id}:0`));

    const parsed = line.trim() ? parseLine(line) : null;
    const draft = parsed && !parsed.error && picks.kind ? {...parsed, type: picks.kind} : parsed;
    const heads = draft && !draft.error && data ? data.categories[draft.type] : [];
    const hasOther = heads.some(isOther);
    const headId = draft && !draft.error
        ? chooseHead(picks.head, draft.name, heads, all.filter((r) => r.type === draft.type)) : "";
    const pick = (key, value) => setPicks((p) => ({...p, [key]: value}));

    const offerUndo = (text, run) => {
        clearTimeout(undoTimer.current);
        setUndo({text, run});
        undoTimer.current = setTimeout(() => setUndo(null), 5000);
    };

    const commitDelete = () => {
        const p = pending.current;
        if (!p) return;
        pending.current = null;
        clearTimeout(p.timer);
        sendDelete(p.entry.key, () => axiosConfig.delete(deleteUrl(p.entry)),
            (error) => toast.error(errorText(error, `Could not delete ${p.entry.name}`)));
    };

    const remove = (entry) => {
        commitDelete();
        if (entry.key === printed) setPrinted("");
        hide(entry.key);
        const token = localStorage.getItem("token");
        const waiting = {entry, token, by: signedInId(), timer: setTimeout(commitDelete, 5000)};
        pending.current = waiting;
        // The delete sent as the page closes cannot renew, so a token about to run out is renewed now.
        if (sessionEnded(token, Date.now() + 60000)) renew(token).then((fresh) => { waiting.token = fresh; }).catch(() => {});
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

    // Both the entry line and the slip save through here.
    const save = async (body) => {
        const {data: saved} = await axiosConfig.post(API_ENDPOINTS.TRANSACTIONS,
            {...body, requestKey: keyFor(sentKey, body)});
        sentKey.current = null; // the next one is a new entry, however alike
        const entry = {...saved, key: String(saved.id)};
        setPrinted(entry.key);
        // a repeat of a save that got through answers with the entry already there
        setData((d) => ({...d, entries: [...d.entries.filter((x) => x.id !== saved.id), saved]}));
        offerUndo(`Saved ${formatMoney(saved.amount)} ${saved.name}`, () => sendDelete(entry.key,
            () => axiosConfig.delete(deleteUrl(entry)),
            (error) => toast.error(errorText(error, "Could not undo"))));
    };

    const add = async (e) => {
        e.preventDefault();
        if (saving || !data) return;
        if (!draft || draft.error) { toast.error(draft?.error || "Type an amount and a name"); return; }
        const sent = line;
        setSaving(true);
        try {
            await save({
                type: draft.type,
                name: draft.name,
                amount: draft.amount,
                categoryId: headId === NEW_OTHER ? await otherHead(draft.type) : headId,
                ...(source && {accountId: source.accountId, paymentMethodId: source.paymentMethodId}),
                // no date means "now" on the server
                ...(draft.daysAgo && {date: new Date(Date.now() - 864e5).toLocaleDateString("en-CA")}),
            });
            // anything typed while this was saving stays
            setLine((current) => (current === sent ? "" : current));
            setPicks((p) => (p === picks ? {} : p));
        } catch (error) {
            toast.error(errorText(error, "Could not save"));
        } finally {
            setSaving(false);
        }
    };

    const saveSlip = async (body) => {
        try {
            if (slip.entry) {
                // Only the edited row is replaced: reading everything again could overwrite an entry added meanwhile.
                const {data: saved} = await axiosConfig.put(API_ENDPOINTS.TRANSACTION(slip.entry.id), body);
                setData((d) => ({...d, entries: d.entries.map((x) => (x.id === saved.id ? saved : x))}));
            } else {
                await save(body);
            }
            setSlip(null);
        } catch (error) {
            toast.error(errorText(error, "Could not save"));
        }
    };

    return (
        <Dashboard>
            <main className="py-5 pb-36 lg:pb-24">
                <h1 className="text-2xl font-semibold mb-4">Passbook</h1>
                <div className="grid gap-4 min-[1400px]:grid-cols-[minmax(0,1fr)_360px] min-[1400px]:grid-rows-[auto_1fr] items-start">
                {data && <div className="grid gap-4 min-[1400px]:col-start-2 min-[1400px]:row-start-1">
                    <SafeToSpend entries={data.entries} deleted={hidden} />
                    <Totals rows={shown} balance={shown[0]?.balance ?? openingOf(data.accounts, tab)} />
                    <Budgets rows={all} heads={data.categories.expense} />
                    <Unusual rows={all} />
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
                    <button type="button" onClick={() => setSlip({})} disabled={!data}
                            className="press border border-purple-600 text-purple-700 rounded px-3 font-semibold cursor-pointer disabled:opacity-60">
                        Slip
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
                            {from.length > 1 && (
                                <select value={source?.value} onChange={(e) => pick("source", e.target.value)}
                                        aria-label={draft.type === "income" ? "Received in" : "Paid from"} className="field py-1 max-w-48">
                                    {from.map((s) => <option key={s.value} value={s.value}>{s.label}</option>)}
                                </select>
                            )}
                        </div>
                    )}
                </div>
                </div>

                {data?.unbalanced?.length > 0 && (
                    <p role="alert" className="mt-2 border border-[#8A1C1C] text-[#8A1C1C] bg-white rounded px-3 py-2 text-sm">
                        The balance of {data.unbalanced.join(", ")} does not match its entries. Reload the page.
                    </p>
                )}
                {open.length > 1 && (
                    <div role="group" aria-label="Account shown" className="flex gap-1 overflow-x-auto mt-2 -mb-1">
                        {[{id: 0, name: "All"}, ...open].map((a) => (
                            <button key={a.id} type="button" aria-pressed={tab === a.id}
                                    onClick={() => { setTab(a.id); setPicks((p) => ({...p, source: undefined})); }}
                                    className="press shrink-0 border border-[#1D4E89] rounded-t px-3 py-1.5 text-sm cursor-pointer aria-pressed:bg-purple-600 aria-pressed:text-white">
                                {a.name}
                            </button>
                        ))}
                    </div>
                )}
                <Book className="lg:mt-2" rows={shown} printed={printed} onEdit={(entry) => setSlip({entry})} onRemove={remove}
                      top={<p className="px-3 py-2 text-[13px] text-gray-600">Newest entry first</p>}
                      message={<>
                          {!data && (failed
                              ? <p className="p-4">Could not open your passbook. <button onClick={load} className="underline cursor-pointer">Try again</button></p>
                              : <p className="p-4 text-gray-600">Opening your passbook…</p>)}
                          {data && !shown.length && <p className="p-4 text-gray-600">No entries yet. Your first one prints here.</p>}
                      </>}
                      bottom={<PageTurn page="/dashboard" />} />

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

                <Modal isOpen={!!slip} onClose={() => setSlip(null)} title={slip?.entry ? "Edit entry" : "New entry"}>
                    {slip && data && <Slip accounts={data.accounts} categories={data.categories} entry={slip.entry}
                                           startAccount={tab || undefined} onSave={saveSlip} />}
                </Modal>
            </main>
        </Dashboard>
    );
};

export default Passbook;
