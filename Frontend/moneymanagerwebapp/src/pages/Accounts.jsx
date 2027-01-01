import {useEffect, useRef, useState} from "react";
import PropTypes from "prop-types";
import toast from "react-hot-toast";
import Dashboard from "../components/Dashboard.jsx";
import Modal from "../components/Modal.jsx";
import DeleteAlert from "../components/DeleteAlert.jsx";
import Slip from "../components/Slip.jsx";
import Forecast from "../components/Forecast.jsx";
import {Field, Save, useSubmit} from "../components/Form.jsx";
import {useUser} from "../hooks/useUser.jsx";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {readAgain} from "../util/passbookStore.js";
import {accountLabel, keyFor, totalOf} from "../util/passbook.js";
import {errorText, formatDate, formatMoney, todayInputValue} from "../util/util.js";

const KINDS = {CASH: "Cash", BANK: "Bank", WALLET: "Wallet", CARD: "Credit card"};

const AccountForm = ({account, onSave}) => {
    const [type, setType] = useState(account?.type ?? "BANK");
    const card = type === "CARD";
    // a card's money is typed as what is owed, and stored as a minus balance
    const shown = account ? String(card ? 0 - account.balance : account.balance) : "";
    const [name, setName] = useState(account?.name ?? "");
    const [last4, setLast4] = useState(account?.last4 ?? "");
    const [balance, setBalance] = useState(shown);
    const [limit, setLimit] = useState(account?.creditLimit ? String(account.creditLimit) : "");
    const [spendable, setSpendable] = useState(account?.inSafeToSpend ?? true);
    // the minimum of an older statement is not shown, and only a changed box is sent
    const opened = [String(account?.statementDay ?? ""), String(account?.dueDay ?? ""), String(account?.bill?.minimumDue ? account.minimumDue : "")];
    const [statementDay, setStatementDay] = useState(opened[0]);
    const [dueDay, setDueDay] = useState(opened[1]);
    const [minimumDue, setMinimumDue] = useState(opened[2]);
    const [saving, submit] = useSubmit(() => onSave({
        name, type,
        ...(type !== "CASH" && {last4}),
        // an unchanged or emptied balance is not sent: an entry added meanwhile must not be undone by it
        ...(balance !== shown && balance !== "" && {balance: card ? 0 - Number(balance) : Number(balance)}),
        ...(card ? {creditLimit: Number(limit)} : {inSafeToSpend: spendable}),
        ...(card && statementDay !== opened[0] && {statementDay: Number(statementDay)}),
        ...(card && dueDay !== opened[1] && {dueDay: Number(dueDay)}),
        ...(card && minimumDue !== opened[2] && {minimumDue: Number(minimumDue)}),
    }));

    return (
        <form onSubmit={submit}>
            <Field label="Name">
                <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={100} className="field w-full"/>
            </Field>
            {!account && (
                <Field label="Kind">
                    <select value={type} onChange={(e) => setType(e.target.value)} className="field w-full">
                        {Object.entries(KINDS).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                    </select>
                </Field>
            )}
            {type !== "CASH" && (
                <Field label="Last 4 digits (never the full number)">
                    <input value={last4} onChange={(e) => setLast4(e.target.value.replace(/\D/g, ""))} inputMode="numeric"
                           pattern="[0-9]{4}" maxLength={4} className="field w-full"/>
                </Field>
            )}
            <Field label={card ? "Amount you owe today" : "Balance today"}>
                <input type="number" step="0.01" value={balance} onChange={(e) => setBalance(e.target.value)}
                       placeholder="0.00" className="field w-full"/>
            </Field>
            {card && (
                <Field label="Credit limit">
                    <input type="number" step="0.01" min="0" value={limit} onChange={(e) => setLimit(e.target.value)}
                           className="field w-full"/>
                </Field>
            )}
            {card && (
                <>
                    <div className="grid grid-cols-2 gap-3">
                        {[["Statement day", statementDay, setStatementDay], ["Due day", dueDay, setDueDay]].map(([label, value, set]) => (
                            <Field key={label} label={label}>
                                <input type="number" min="1" max="31" step="1" value={value} onChange={(e) => set(e.target.value)}
                                       placeholder="1 to 31" className="field w-full"/>
                            </Field>
                        ))}
                    </div>
                    <p className="text-xs text-gray-600 -mt-2 mb-3">What you owe today counts as the last bill. Add newer purchases as entries.</p>
                    <Field label="Minimum due on the last statement (optional)">
                        <input type="number" step="0.01" min="0" value={minimumDue} onChange={(e) => setMinimumDue(e.target.value)}
                               className="field w-full"/>
                    </Field>
                </>
            )}
            {!card && (
                <label className="flex items-center gap-2 mb-3 text-sm">
                    <input type="checkbox" checked={spendable} onChange={(e) => setSpendable(e.target.checked)}
                           className="w-5 h-5 accent-[#1D4E89] shrink-0"/>
                    Count this money in safe to spend (untick for savings)
                </label>
            )}
            <Save saving={saving}/>
        </form>
    );
};
AccountForm.propTypes = {account: PropTypes.object, onSave: PropTypes.func.isRequired};

const PaymentForm = ({account, onSave}) => {
    const [type, setType] = useState(account.type === "BANK" ? "DEBIT_CARD" : "UPI");
    const [label, setLabel] = useState("");
    const [last4, setLast4] = useState("");
    const [saving, submit] = useSubmit(() => onSave({type, label, ...(type === "DEBIT_CARD" && {last4})}));

    return (
        <form onSubmit={submit}>
            {account.type === "BANK" && (
                <Field label="Kind">
                    <select value={type} onChange={(e) => setType(e.target.value)} className="field w-full">
                        <option value="DEBIT_CARD">Debit card</option>
                        <option value="UPI">UPI</option>
                    </select>
                </Field>
            )}
            <Field label={type === "UPI" ? "Name, such as GPay" : "Name, such as Debit card"}>
                <input value={label} onChange={(e) => setLabel(e.target.value)} required maxLength={100} className="field w-full"/>
            </Field>
            {type === "DEBIT_CARD" && (
                <Field label="Last 4 digits (never the full number)">
                    <input value={last4} onChange={(e) => setLast4(e.target.value.replace(/\D/g, ""))} inputMode="numeric"
                           pattern="[0-9]{4}" maxLength={4} className="field w-full"/>
                </Field>
            )}
            <Save saving={saving}/>
        </form>
    );
};
PaymentForm.propTypes = {account: PropTypes.object.isRequired, onSave: PropTypes.func.isRequired};

const Accounts = () => {
    useUser();
    const [accounts, setAccounts] = useState(null);
    const [failed, setFailed] = useState(false);
    const [open, setOpen] = useState(null); // {kind: "account" | "pay" | "close" | "move", account}
    const sentKey = useRef(null);

    const load = async () => {
        setFailed(false);
        try {
            setAccounts((await axiosConfig.get(API_ENDPOINTS.ACCOUNTS)).data);
        } catch (error) {
            setFailed(true);
            toast.error(errorText(error, "Could not open your accounts"));
        }
    };
    useEffect(() => {
        load();
    }, []);

    // Every change goes through here: the passbook kept for the next turn is out of date after it.
    const change = async (send, fallback) => {
        try {
            await send();
            setOpen(null);
            readAgain();
            await load();
        } catch (error) {
            toast.error(errorText(error, fallback));
        }
    };

    // A new thing carries a key, so that saving it again after a lost answer adds it once.
    const addOnce = async (url, body) => {
        await axiosConfig.post(url, {...body, requestKey: keyFor(sentKey, [url, body])});
        sentKey.current = null;
    };

    const saveAccount = (body) => change(() => (open.account
        ? axiosConfig.put(API_ENDPOINTS.ACCOUNT(open.account.id), body)
        : addOnce(API_ENDPOINTS.ACCOUNTS, body)), "Could not save the account");

    const move = (body) => change(() => addOnce(API_ENDPOINTS.TRANSACTIONS, body), "Could not move the money");

    const listed = accounts?.filter((a) => !a.archived || Number(a.balance) !== 0) ?? [];
    const have = totalOf(listed.filter((a) => a.type !== "CARD"), "balance");
    const owe = 0 - totalOf(listed.filter((a) => a.type === "CARD"), "balance");
    const link = "underline text-purple-700 cursor-pointer py-1";

    return (
        <Dashboard>
            <main className="py-5 pb-10">
                <h1 className="text-2xl font-semibold mb-4">Accounts</h1>
                {!accounts && (failed
                    ? <p>Could not open your accounts. <button onClick={load} className={link}>Try again</button></p>
                    : <p className="text-gray-600">Opening your accounts…</p>)}
                {accounts && (
                    <div className="max-w-3xl flex flex-col gap-4">
                        <dl className="panel grid grid-cols-3 tabular-nums">
                            {[["Net", have - owe], ["You have", have], ["You owe", owe]].map(([label, value]) => (
                                <div key={label} className="px-3 py-3 min-w-0">
                                    <dt className="text-sm text-gray-600">{label}</dt>
                                    <dd className="dot text-lg break-words">₹{formatMoney(value)}</dd>
                                </div>
                            ))}
                        </dl>
                        <div className="flex flex-wrap gap-2">
                            <button type="button" className="add-btn" onClick={() => setOpen({kind: "account"})}>Add account</button>
                            {accounts.filter((a) => !a.archived).length > 1 && (
                                <button type="button" onClick={() => setOpen({kind: "move"})}
                                        className="press border border-purple-600 text-purple-700 rounded px-4 py-2 text-sm font-semibold cursor-pointer">
                                    Transfer
                                </button>
                            )}
                        </div>
                        <ul className="panel">
                            {listed.map((a) => (
                                <li key={a.id} className="px-4 py-3 border-b last:border-b-0 border-[#C9D8E6]">
                                    <div className="flex flex-wrap items-baseline justify-between gap-x-3">
                                        <h2 className="font-semibold break-words min-w-0">
                                            {accountLabel(a)}
                                            <span className="ml-2 text-sm font-normal text-gray-600">
                                                {KINDS[a.type]}{a.isDefault && " · default"}{a.archived && " · closed"}
                                            </span>
                                        </h2>
                                        <p className={`dot text-lg ${a.balance < 0 ? "text-[#8A1C1C]" : ""}`}>
                                            {a.type === "CARD" && a.balance < 0
                                                ? `₹${formatMoney(0 - a.balance)} owed`
                                                : `${a.balance < 0 ? "-" : ""}₹${formatMoney(Math.abs(a.balance))}`}
                                        </p>
                                    </div>
                                    {a.creditLimit > 0 && <p className="text-sm text-gray-600">Limit ₹{formatMoney(a.creditLimit)}</p>}
                                    {!a.archived && a.bill?.unpaid > 0 && (
                                        <p className="text-sm text-[#8A1C1C]">
                                            Bill ₹{formatMoney(a.bill.unpaid)} {a.bill.dueDate < todayInputValue() ? "was due" : "due"} {formatDate(a.bill.dueDate)}
                                            {a.bill.minimumDue > 0 && ` · minimum ₹${formatMoney(a.bill.minimumDue)}`}
                                        </p>
                                    )}
                                    {a.paymentMethods?.length > 0 && (
                                        <ul className="text-sm text-gray-700">
                                            {a.paymentMethods.map((m) => (
                                                <li key={m.id} className="flex items-center justify-between gap-2">
                                                    <span>{accountLabel({name: m.label, last4: m.last4})}</span>
                                                    <button type="button" aria-label={`Remove ${m.label}`} className="press px-2 text-[#8A1C1C] text-xl cursor-pointer"
                                                            onClick={() => setOpen({kind: "remove", method: m})}>×</button>
                                                </li>
                                            ))}
                                        </ul>
                                    )}
                                    {!a.archived && (
                                        <div className="flex flex-wrap gap-x-4 text-sm">
                                            <button type="button" className={link} aria-label={`Edit ${a.name}`}
                                                    onClick={() => setOpen({kind: "account", account: a})}>Edit</button>
                                            {(a.type === "BANK" || a.type === "WALLET") && (
                                                <button type="button" className={link} onClick={() => setOpen({kind: "pay", account: a})}
                                                        aria-label={`${a.type === "BANK" ? "Add card or UPI" : "Add UPI"} to ${a.name}`}>
                                                    {a.type === "BANK" ? "Add card or UPI" : "Add UPI"}
                                                </button>
                                            )}
                                            {!a.isDefault && <>
                                                <button type="button" className={link} aria-label={`Make ${a.name} default`}
                                                        onClick={() => change(() => axiosConfig.post(API_ENDPOINTS.ACCOUNT_DEFAULT(a.id)), "Could not change the default")}>
                                                    Make default
                                                </button>
                                                <button type="button" className={link} aria-label={`Close ${a.name}`}
                                                        onClick={() => setOpen({kind: "close", account: a})}>Close</button>
                                            </>}
                                        </div>
                                    )}
                                </li>
                            ))}
                        </ul>
                        <Forecast changed={accounts}/>
                    </div>
                )}

                <Modal isOpen={open?.kind === "account"} onClose={() => setOpen(null)} title={open?.account ? "Edit account" : "Add account"}>
                    {open?.kind === "account" && <AccountForm account={open.account} onSave={saveAccount}/>}
                </Modal>
                <Modal isOpen={open?.kind === "pay"} onClose={() => setOpen(null)} title="Add card or UPI">
                    {open?.kind === "pay" && <PaymentForm account={open.account} onSave={(body) => change(
                        () => addOnce(API_ENDPOINTS.PAYMENT_METHODS(open.account.id), body), "Could not add it")}/>}
                </Modal>
                <Modal isOpen={open?.kind === "move"} onClose={() => setOpen(null)} title="Transfer">
                    {open?.kind === "move" && <Slip accounts={accounts} categories={{}} startType="transfer" onSave={move}/>}
                </Modal>
                <Modal isOpen={open?.kind === "close"} onClose={() => setOpen(null)} title="Close account">
                    {open?.kind === "close" && <DeleteAlert action="Close" working="Closing…"
                        content={`Close ${open.account.name}? Its entries stay. An account with no entries is removed.`}
                        onDelete={() => change(() => axiosConfig.delete(API_ENDPOINTS.ACCOUNT(open.account.id)), "Could not close it")}/>}
                </Modal>
                <Modal isOpen={open?.kind === "remove"} onClose={() => setOpen(null)} title="Remove card or UPI">
                    {open?.kind === "remove" && <DeleteAlert action="Remove" working="Removing…"
                        content={`Remove ${open.method.label}? Entries made with it stay on the account.`}
                        onDelete={() => change(() => axiosConfig.delete(API_ENDPOINTS.PAYMENT_METHOD(open.method.id)), "Could not remove it")}/>}
                </Modal>
            </main>
        </Dashboard>
    );
};

export default Accounts;
