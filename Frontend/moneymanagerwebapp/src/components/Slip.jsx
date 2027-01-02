import {useState} from "react";
import {Link} from "react-router";
import PropTypes from "prop-types";
import toast from "react-hot-toast";
import {accountLabel, sources} from "../util/passbook.js";
import {errorText, todayInputValue} from "../util/util.js";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {amountInWords} from "../util/words.js";

const KINDS = [["expense", "Out"], ["income", "In"], ["transfer", "Transfer"]];
const AMOUNT = /^\d{1,12}(\.\d{1,2})?$/;

// Real radio buttons drawn as chips, so the keyboard and screen readers work as usual.
const Chips = ({legend, name, options, value, onChange}) => (
    <fieldset className="mb-4">
        <legend className="text-sm font-medium mb-1">{legend}</legend>
        <div className="flex flex-wrap gap-2">
            {options.map(([option, label]) => (
                <label key={option} className="cursor-pointer">
                    <input type="radio" name={name} checked={value === option} onChange={() => onChange(option)}
                           className="sr-only peer"/>
                    <span className="block border border-[#7D8FA6] rounded-full px-3 py-1.5 text-sm peer-checked:bg-purple-600 peer-checked:border-purple-600 peer-checked:text-white peer-focus-visible:ring-2 peer-focus-visible:ring-purple-400">
                        {label}
                    </span>
                </label>
            ))}
        </div>
    </fieldset>
);

Chips.propTypes = {
    legend: PropTypes.string.isRequired,
    name: PropTypes.string.isRequired,
    options: PropTypes.array.isRequired,
    value: PropTypes.oneOfType([PropTypes.string, PropTypes.number]),
    onChange: PropTypes.func.isRequired,
};

// One slip for adding and editing: money out, money in, or moved between accounts.
// start: {amount, name, to} fills in a new slip, as when settling up with a person
const Slip = ({accounts, categories, entry, startType = "expense", startAccount, start, onSave}) => {
    const fallback = accounts.find((a) => a.isDefault)?.id ?? accounts[0]?.id;
    const day = entry?.date.split("T")[0] ?? todayInputValue();
    const [type, setType] = useState(entry?.type ?? startType);
    const [amount, setAmount] = useState(entry ? String(entry.amount) : start?.amount ?? "");
    const [name, setName] = useState(entry?.name ?? start?.name ?? "");
    const [source, setSource] = useState(entry
        ? `${entry.accountId}:${entry.paymentMethodId ?? 0}` : `${startAccount || fallback}:0`);
    const [to, setTo] = useState(entry?.toAccountId ?? start?.to);
    const [categoryId, setCategoryId] = useState(entry?.categoryId);
    const [date, setDate] = useState(day);
    const [saving, setSaving] = useState(false);
    const [message, setMessage] = useState("");
    const [pasted, setPasted] = useState(null); // {amount, referenceNo, merchant} of the message the fields came from

    // Fills the fields for the person to check. Nothing is saved until Save.
    const read = async () => {
        if (!message.trim()) return;
        try {
            const {data} = await axiosConfig.post(API_ENDPOINTS.PARSE_MESSAGE, {text: message});
            const kind = data.type.toLowerCase();
            setType(kind);
            // what this message does not say is emptied, not left over from the last one
            setAmount(data.amount ? String(data.amount) : "");
            setName(data.merchant ?? "");
            setDate(data.date ?? day);
            if (data.accountId) setSource(`${data.accountId}:${data.paymentMethodId ?? 0}`);
            setCategoryId(data.categoryId ?? undefined);
            setPasted({amount: data.amount, referenceNo: data.referenceNo, merchant: data.merchant});
            setMessage("");
            if (data.alreadySaved) toast.error("An entry with this reference number is already in your passbook");
            else if (!data.amount) toast.error("No amount found. Fill it in yourself");
        } catch (error) {
            toast.error(errorText(error, "Could not read the message"));
        }
    };

    const moving = type === "transfer";
    // a transfer leaves an account, not one of its cards
    const from = sources(accounts, entry?.accountId).filter((s) => !moving || !s.paymentMethodId);
    const picked = from.find((s) => s.value === source);
    const heads = moving ? [] : categories[type];
    const plain = amount.replaceAll(",", "").trim();
    const valid = AMOUNT.test(plain) && Number(plain) > 0;

    const submit = async (e) => {
        e.preventDefault();
        if (!valid) return toast.error("Enter an amount above zero, with up to 2 decimal places");
        if (!name.trim()) return toast.error("Give the entry a name");
        if (date > [todayInputValue(), day].sort()[1]) return toast.error("The date cannot be in the future");
        if (!picked) return toast.error("Pick an account");
        if (moving && (!to || to === picked.accountId)) return toast.error("Pick two different accounts");
        if (!moving && !heads.some((c) => c.id === categoryId)) return toast.error("Pick a category");
        setSaving(true);
        // another amount is another payment: it does not get the message's number or shop
        const own = pasted && (!pasted.amount || Number(plain) === pasted.amount) ? pasted : null;
        // The date is sent only when it says something: a new entry of today is "now", and an old one keeps its time.
        const changed = date && date !== day;
        await onSave({
            type,
            name: name.trim(),
            amount: Number(plain),
            accountId: picked.accountId,
            paymentMethodId: picked.paymentMethodId,
            ...(moving ? {toAccountId: to} : {categoryId}),
            ...(changed && {date: entry ? `${date}T${entry.date.split("T")[1] || "00:00:00"}` : date}),
            ...(own?.referenceNo && {referenceNo: own.referenceNo}),
            ...(own?.merchant && !moving && {merchant: own.merchant}),
        });
        setSaving(false);
    };

    const pickable = (keep) => accounts.filter((a) => !a.archived || a.id === keep)
        .map((a) => [a.id, accountLabel(a)]);

    return (
        <form onSubmit={submit} noValidate>
            {!entry && categories.expense && (
                <div className="border border-dashed border-[#7D8FA6] rounded p-2 mb-4">
                    <label htmlFor="slip-message" className="block text-sm font-medium mb-1">Paste a bank or UPI message (optional)</label>
                    <textarea id="slip-message" value={message} onChange={(e) => setMessage(e.target.value)} maxLength={1000}
                              rows={2} className="field w-full text-sm"/>
                    <button type="button" onClick={read} disabled={!message.trim()}
                            className="underline text-purple-700 text-sm cursor-pointer py-1 disabled:opacity-50">
                        Fill the slip from it
                    </button>
                    {pasted && (
                        <p className="text-sm text-gray-600" aria-live="polite">
                            Filled from a message{pasted.referenceNo && `, reference ${pasted.referenceNo}`}.{" "}
                            <button type="button" className="underline text-purple-700 cursor-pointer" onClick={() => setPasted(null)}>
                                Forget it
                            </button>
                        </p>
                    )}
                </div>
            )}
            {/* without categories, as on the Accounts page, only a transfer can be written */}
            {!entry && categories.expense && <Chips legend="Kind" name="kind" options={KINDS} value={type} onChange={(kind) => {
                setType(kind);
                if (kind === "transfer") setSource((s) => `${s.split(":")[0]}:0`);
            }}/>}
            <label htmlFor="slip-amount" className="block text-sm font-medium mb-1">Amount</label>
            <input id="slip-amount" value={amount} onChange={(e) => setAmount(e.target.value)} inputMode="decimal"
                   autoComplete="off" placeholder="0.00" className="field w-full text-xl"/>
            <p className="min-h-5 mb-3 text-sm text-gray-600" aria-live="polite">{valid && amountInWords(Number(plain))}</p>
            <label htmlFor="slip-name" className="block text-sm font-medium mb-1">Name</label>
            <input id="slip-name" value={name} onChange={(e) => setName(e.target.value)} maxLength={255}
                   className="field w-full mb-4"/>
            <Chips legend={moving ? "From" : type === "income" ? "Received in" : "Paid from"} name="source"
                   options={from.map((s) => [s.value, s.label])}
                   value={source} onChange={setSource}/>
            {moving
                ? <Chips legend="To" name="to" options={pickable(entry?.toAccountId)} value={to} onChange={setTo}/>
                : heads.length
                    ? <Chips legend="Category" name="head" options={heads.map((c) => [c.id, c.name])}
                             value={categoryId} onChange={setCategoryId}/>
                    : <p className="mb-4 text-sm"><Link to="/category" className="underline text-purple-700">Add a category first</Link></p>}
            <label htmlFor="slip-date" className="block text-sm font-medium mb-1">Date</label>
            <input id="slip-date" type="date" value={date} max={[todayInputValue(), day].sort()[1]}
                   onChange={(e) => setDate(e.target.value)} className="field w-full mb-4"/>
            <div className="flex justify-end">
                <button type="submit" disabled={saving} className="add-btn px-6 disabled:opacity-60">
                    {saving ? "Saving…" : "Save"}
                </button>
            </div>
        </form>
    );
};

Slip.propTypes = {
    accounts: PropTypes.array.isRequired,
    categories: PropTypes.object.isRequired,
    entry: PropTypes.object,
    startType: PropTypes.string,
    startAccount: PropTypes.number,
    start: PropTypes.object,
    onSave: PropTypes.func.isRequired,
};

export default Slip;
