import {useEffect, useRef, useState} from "react";
import PropTypes from "prop-types";
import toast from "react-hot-toast";
import Dashboard from "../components/Dashboard.jsx";
import Modal from "../components/Modal.jsx";
import DeleteAlert from "../components/DeleteAlert.jsx";
import {Field, Save, useSubmit} from "../components/Form.jsx";
import {useUser} from "../hooks/useUser.jsx";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {readAgain} from "../util/passbookStore.js";
import {accountLabel, keyFor, totalOf} from "../util/passbook.js";
import {errorText, formatDate, formatMoney, todayInputValue} from "../util/util.js";

// Waiting for the amount to be typed.
const due = (r) => r.askAmount && !r.paused && r.nextDate <= todayInputValue() && (!r.endDate || r.nextDate <= r.endDate);
const ended = (r) => r.endDate && r.nextDate > r.endDate;

const RuleForm = ({rule, accounts, categories, onSave}) => {
    const [name, setName] = useState(rule?.name ?? "");
    const [type, setType] = useState(rule?.type ?? "expense");
    const [amount, setAmount] = useState(rule ? String(rule.amount) : "");
    const [categoryId, setCategoryId] = useState(rule?.categoryId ?? "");
    const [accountId, setAccountId] = useState(rule?.accountId ?? accounts.find((a) => a.isDefault)?.id ?? "");
    const [day, setDay] = useState(rule ? String(rule.dayOfMonth) : "1");
    const [endDate, setEndDate] = useState(rule?.endDate ?? "");
    const [askAmount, setAskAmount] = useState(rule?.askAmount ?? false);
    const heads = categories.filter((c) => c.type.toLowerCase() === type);
    const [saving, submit] = useSubmit(() => onSave({
        name, type, amount: Number(amount), categoryId: Number(categoryId), accountId: Number(accountId),
        dayOfMonth: Number(day), endDate: endDate || null, askAmount,
    }));

    return (
        <form onSubmit={submit}>
            <Field label="Name">
                <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={255}
                       placeholder="Rent" className="field w-full"/>
            </Field>
            <Field label="Money in or out">
                <select value={type} onChange={(e) => { setType(e.target.value); setCategoryId(""); }} className="field w-full">
                    <option value="expense">Money out</option>
                    <option value="income">Money in</option>
                </select>
            </Field>
            <Field label={askAmount ? "Usual amount" : "Amount"}>
                <input type="number" step="0.01" min="0.01" value={amount} onChange={(e) => setAmount(e.target.value)}
                       required className="field w-full"/>
            </Field>
            <Field label="Category">
                <select value={categoryId} onChange={(e) => setCategoryId(e.target.value)} required className="field w-full">
                    <option value="">Select a category</option>
                    {heads.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
                </select>
            </Field>
            <Field label={type === "income" ? "Received in" : "Paid from"}>
                <select value={accountId} onChange={(e) => setAccountId(e.target.value)} required className="field w-full">
                    {accounts.map((a) => <option key={a.id} value={a.id}>{accountLabel(a)}</option>)}
                </select>
            </Field>
            <Field label="Day of the month (a shorter month uses its last day)">
                <input type="number" min="1" max="31" value={day} onChange={(e) => setDay(e.target.value)} required
                       className="field w-full"/>
            </Field>
            <Field label="Last date (leave empty to keep going)">
                <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} className="field w-full"/>
            </Field>
            <label className="flex items-center gap-2 mb-4 text-sm cursor-pointer">
                <input type="checkbox" checked={askAmount} onChange={(e) => setAskAmount(e.target.checked)}
                       className="w-5 h-5 accent-[#1D4E89]"/>
                Ask me the amount each time
            </label>
            <Save saving={saving}/>
        </form>
    );
};
RuleForm.propTypes = {
    rule: PropTypes.object,
    accounts: PropTypes.array.isRequired,
    categories: PropTypes.array.isRequired,
    onSave: PropTypes.func.isRequired,
};

const Waiting = ({rule, onRecord, onSkip}) => {
    const [amount, setAmount] = useState(String(rule.amount));
    const [saving, submit] = useSubmit(() => onRecord(Number(amount)));
    return (
        <form onSubmit={submit} className="flex flex-wrap items-center gap-2 px-4 py-3 border-b last:border-b-0 border-[#C9D8E6]">
            <span className="grow min-w-0">{rule.name}, due {formatDate(rule.nextDate)}</span>
            <input type="number" step="0.01" min="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} required
                   aria-label={`Amount for ${rule.name}`} className="field w-32"/>
            <button type="submit" disabled={saving} className="add-btn disabled:opacity-60">Record</button>
            <button type="button" onClick={onSkip} className="underline text-purple-700 cursor-pointer py-1">Skip this month</button>
        </form>
    );
};
Waiting.propTypes = {rule: PropTypes.object.isRequired, onRecord: PropTypes.func.isRequired, onSkip: PropTypes.func.isRequired};

const Recurring = () => {
    useUser();
    const [data, setData] = useState(null); // {rules, accounts, categories}
    const [failed, setFailed] = useState(false);
    const [open, setOpen] = useState(null); // {kind: "form" | "delete", rule, draft: a suggestion being tracked}
    const [suggested, setSuggested] = useState([]);
    const sentKey = useRef(null);

    const load = async () => {
        setFailed(false);
        try {
            const [rules, accounts, categories] = await Promise.all(
                [API_ENDPOINTS.RECURRING, API_ENDPOINTS.ACCOUNTS, API_ENDPOINTS.GET_ALL_CATEGORIES]
                    .map((url) => axiosConfig.get(url)));
            setData({rules: rules.data, accounts: accounts.data.filter((a) => !a.archived), categories: categories.data});
            // a suggestion is extra: the page works without it
            axiosConfig.get(API_ENDPOINTS.SUBSCRIPTIONS).then((found) => setSuggested(found.data)).catch(() => setSuggested([]));
        } catch (error) {
            setFailed(true);
            toast.error(errorText(error, "Could not open your standing instructions"));
        }
    };
    useEffect(() => {
        load();
    }, []);

    const change = async (send, fallback) => {
        try {
            await send();
            setOpen(null);
            readAgain(); // a recorded bill is a new passbook entry
        } catch (error) {
            toast.error(errorText(error, fallback));
        }
        await load(); // also after a refusal: the page may be behind
    };

    const save = (body) => change(async () => {
        if (open.rule) {
            await axiosConfig.put(API_ENDPOINTS.RECURRING_ONE(open.rule.id), body);
        } else {
            await axiosConfig.post(API_ENDPOINTS.RECURRING, {...body, requestKey: keyFor(sentKey, body)});
            sentKey.current = null;
            // tracked under another name, the suggestion would otherwise stay and be tracked twice
            if (open.draft) await axiosConfig.post(`${API_ENDPOINTS.SUBSCRIPTIONS}/dismiss`, {name: open.draft.name});
        }
    }, "Could not save the instruction");

    const settle = (rule, action, amount) => change(() => axiosConfig.post(
        `${API_ENDPOINTS.RECURRING_ONE(rule.id)}/${action}`, {dueDate: rule.nextDate, amount}), "Could not record it");

    // opens the form filled in; nothing is saved until the person saves it
    const track = (s) => setOpen({kind: "form", draft: {
        name: s.name, type: "expense", amount: s.monthly, categoryId: s.categoryId,
        accountId: data.accounts.some((a) => a.id === s.accountId) ? s.accountId : undefined,
        dayOfMonth: Number(s.next.slice(8, 10)),
    }});

    const dismiss = (s) => change(() => axiosConfig.post(`${API_ENDPOINTS.SUBSCRIPTIONS}/dismiss`, {name: s.name}),
        "Could not hide it");

    const month = todayInputValue().slice(0, 7);
    const left = data?.rules.filter((r) => r.type === "expense" && !r.paused && !ended(r) && r.nextDate.startsWith(month)) ?? [];
    const waiting = data?.rules.filter(due) ?? [];
    const link = "underline text-purple-700 cursor-pointer py-1";

    return (
        <Dashboard>
            <main className="py-5 pb-10">
                <h1 className="text-2xl font-semibold">Standing instructions</h1>
                <p className="text-sm text-gray-600 mb-4">Rent, salary and bills that are written in for you each month</p>
                {!data && (failed
                    ? <p>Could not open your standing instructions. <button onClick={load} className={link}>Try again</button></p>
                    : <p className="text-gray-600">Opening your instructions…</p>)}
                {data && (
                    <div className="max-w-3xl flex flex-col gap-4">
                        {waiting.length > 0 && (
                            <section className="panel">
                                <h2 className="panel-head">Waiting for you</h2>
                                {waiting.map((r) => <Waiting key={`${r.id}-${r.nextDate}`} rule={r}
                                                             onRecord={(amount) => settle(r, "confirm", amount)}
                                                             onSkip={() => settle(r, "skip")}/>)}
                            </section>
                        )}
                        <div className="flex flex-wrap items-center justify-between gap-3">
                            <button type="button" className="add-btn" onClick={() => setOpen({kind: "form"})}>Add instruction</button>
                            {left.length > 0 && <p className="text-sm">Still due this month: <b className="dot">₹{formatMoney(totalOf(left))}</b></p>}
                        </div>
                        <ul className="panel">
                            {!data.rules.length && <li className="p-4 text-gray-600">Nothing yet. Add your rent or salary.</li>}
                            {data.rules.map((r) => (
                                <li key={r.id} className="px-4 py-3 border-b last:border-b-0 border-[#C9D8E6]">
                                    <div className="flex flex-wrap items-baseline justify-between gap-x-3">
                                        <h2 className="font-semibold break-words min-w-0">{r.name}</h2>
                                        <p className={`dot text-lg ${r.type === "income" ? "text-[#1F6B3A]" : "text-[#8A1C1C]"}`}>
                                            {r.type === "income" ? "+" : "-"}₹{formatMoney(r.amount)}
                                        </p>
                                    </div>
                                    <p className="text-sm text-gray-600">
                                        {r.categoryName} · {r.accountName} · day {r.dayOfMonth} ·{" "}
                                        {ended(r) ? "ended" : r.paused ? "paused" : `next ${formatDate(r.nextDate)}`}
                                        {r.askAmount && " · asks the amount"}
                                    </p>
                                    {r.lastError && <p role="alert" className="text-sm text-[#8A1C1C]">{r.lastError}</p>}
                                    <div className="flex flex-wrap gap-x-4 text-sm">
                                        <button type="button" className={link} aria-label={`Edit ${r.name}`}
                                                onClick={() => setOpen({kind: "form", rule: r})}>Edit</button>
                                        <button type="button" className={link} aria-label={`${r.paused ? "Resume" : "Pause"} ${r.name}`}
                                                onClick={() => change(() => axiosConfig.post(`${API_ENDPOINTS.RECURRING_ONE(r.id)}/${r.paused ? "resume" : "pause"}`),
                                                    "Could not change it")}>
                                            {r.paused ? "Resume" : "Pause"}
                                        </button>
                                        <button type="button" className={link} aria-label={`Delete ${r.name}`}
                                                onClick={() => setOpen({kind: "delete", rule: r})}>Delete</button>
                                    </div>
                                </li>
                            ))}
                        </ul>
                        {suggested.length > 0 && (
                            <section className="panel">
                                <h2 className="panel-head">Looks like a subscription</h2>
                                <ul>
                                    {suggested.map((s) => (
                                        <li key={s.name} className="px-4 py-3 border-b last:border-b-0 border-[#C9D8E6]">
                                            <p className="font-semibold break-words">{s.name}</p>
                                            <p className="text-sm text-gray-600">
                                                ₹{formatMoney(s.monthly)} a month, ₹{formatMoney(s.yearly)} a year · next about {formatDate(s.next)}
                                            </p>
                                            <div className="flex flex-wrap gap-x-4 text-sm">
                                                <button type="button" className={link} aria-label={`Track ${s.name}`} onClick={() => track(s)}>Track this</button>
                                                <button type="button" className={link} aria-label={`${s.name} is not a subscription`}
                                                        onClick={() => dismiss(s)}>Not a subscription</button>
                                            </div>
                                        </li>
                                    ))}
                                </ul>
                            </section>
                        )}
                    </div>
                )}

                <Modal isOpen={open?.kind === "form"} onClose={() => setOpen(null)}
                       title={open?.rule ? "Edit instruction" : "Add instruction"}>
                    {open?.kind === "form" && <RuleForm rule={open.rule ?? open.draft} accounts={data.accounts}
                                                        categories={data.categories} onSave={save}/>}
                </Modal>
                <Modal isOpen={open?.kind === "delete"} onClose={() => setOpen(null)} title="Delete instruction">
                    {open?.kind === "delete" && <DeleteAlert
                        content={`Delete ${open.rule.name}? Entries it already added stay in your passbook.`}
                        onDelete={() => change(() => axiosConfig.delete(API_ENDPOINTS.RECURRING_ONE(open.rule.id)), "Could not delete it")}/>}
                </Modal>
            </main>
        </Dashboard>
    );
};

export default Recurring;
