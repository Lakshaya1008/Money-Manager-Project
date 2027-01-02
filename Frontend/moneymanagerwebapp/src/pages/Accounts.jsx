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
import {accountLabel, keyFor, spendable, totalOf} from "../util/passbook.js";
import {errorText, formatDate, formatMoney, todayInputValue} from "../util/util.js";

const KINDS = {CASH: "Cash", BANK: "Bank", WALLET: "Wallet", CARD: "Credit card", PERSON: "Person"};

const AccountForm = ({account, onSave}) => {
    const [type, setType] = useState(account?.type ?? "BANK");
    const card = type === "CARD";
    const person = type === "PERSON"; // added from Lend or borrow, edited here
    // a card's money is typed as what is owed, and stored as a minus balance
    const shown = account ? String(card ? 0 - account.balance : account.balance) : "";
    const [name, setName] = useState(account?.name ?? "");
    const [last4, setLast4] = useState(account?.last4 ?? "");
    const [balance, setBalance] = useState(shown);
    const [limit, setLimit] = useState(account?.creditLimit ? String(account.creditLimit) : "");
    const [counted, setCounted] = useState(account?.inSafeToSpend ?? true);
    const [due, setDue] = useState(account?.dueDate ?? "");
    // the minimum of an older statement is not shown, and only a changed box is sent
    const opened = [String(account?.statementDay ?? ""), String(account?.dueDay ?? ""), String(account?.bill?.minimumDue ? account.minimumDue : "")];
    const [statementDay, setStatementDay] = useState(opened[0]);
    const [dueDay, setDueDay] = useState(opened[1]);
    const [minimumDue, setMinimumDue] = useState(opened[2]);
    const [saving, submit] = useSubmit(() => onSave({
        name, type,
        ...(type !== "CASH" && !person && {last4}),
        // an unchanged or emptied balance is not sent: an entry added meanwhile must not be undone by it
        ...(balance !== shown && balance !== "" && {balance: card ? 0 - Number(balance) : Number(balance)}),
        ...(card && {creditLimit: Number(limit)}),
        ...(!card && !person && {inSafeToSpend: counted}),
        ...(person && due !== (account.dueDate ?? "") && {dueDate: due}),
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
                        {Object.entries(KINDS).filter(([value]) => value !== "PERSON")
                            .map(([value, label]) => <option key={value} value={value}>{label}</option>)}
                    </select>
                </Field>
            )}
            {type !== "CASH" && !person && (
                <Field label="Last 4 digits (never the full number)">
                    <input value={last4} onChange={(e) => setLast4(e.target.value.replace(/\D/g, ""))} inputMode="numeric"
                           pattern="[0-9]{4}" maxLength={4} className="field w-full"/>
                </Field>
            )}
            <Field label={card ? "Amount you owe today" : person ? "What they owe you (minus if you owe them)" : "Balance today"}>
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
            {person && (
                <Field label="Pay back by (optional)">
                    <input type="date" value={due} onChange={(e) => setDue(e.target.value)} className="field w-full"/>
                </Field>
            )}
            {!card && !person && (
                <label className="flex items-center gap-2 mb-3 text-sm">
                    <input type="checkbox" checked={counted} onChange={(e) => setCounted(e.target.checked)}
                           className="w-5 h-5 accent-[#1D4E89] shrink-0"/>
                    Count this money in safe to spend (untick for savings)
                </label>
            )}
            <Save saving={saving}/>
        </form>
    );
};
AccountForm.propTypes = {account: PropTypes.object, onSave: PropTypes.func.isRequired};

// Money handed to a person or taken from them, saved as a transfer between that account and theirs.
const LendForm = ({people, accounts, onSave}) => {
    const [way, setWay] = useState("lent");
    const [name, setName] = useState("");
    const [amount, setAmount] = useState("");
    const [accountId, setAccountId] = useState(String((accounts.find((a) => a.isDefault) ?? accounts[0])?.id ?? ""));
    const [date, setDate] = useState(todayInputValue());
    const [due, setDue] = useState("");
    const [saving, submit] = useSubmit(() => onSave({way, name: name.trim(), amount: Number(amount), accountId: Number(accountId), date, due}));

    return (
        <form onSubmit={submit}>
            <Field label="What happened">
                <select value={way} onChange={(e) => setWay(e.target.value)} className="field w-full">
                    <option value="lent">I lent money</option>
                    <option value="borrowed">I borrowed money</option>
                </select>
            </Field>
            <Field label={way === "lent" ? "Who to" : "Who from"}>
                <input value={name} onChange={(e) => setName(e.target.value)} required maxLength={100} pattern=".*\S.*"
                       list="people" autoComplete="off" className="field w-full"/>
                <datalist id="people">{people.map((a) => <option key={a.id} value={a.name}/>)}</datalist>
            </Field>
            <Field label="Amount">
                <input type="number" step="0.01" min="0.01" value={amount} onChange={(e) => setAmount(e.target.value)} required
                       className="field w-full"/>
            </Field>
            <Field label={way === "lent" ? "From" : "Into"}>
                <select value={accountId} onChange={(e) => setAccountId(e.target.value)} required className="field w-full">
                    {accounts.map((a) => <option key={a.id} value={a.id}>{accountLabel(a)}</option>)}
                </select>
            </Field>
            <Field label="Date">
                <input type="date" value={date} max={todayInputValue()} onChange={(e) => setDate(e.target.value)} required
                       className="field w-full"/>
            </Field>
            <Field label="Pay back by (optional)">
                <input type="date" value={due} onChange={(e) => setDue(e.target.value)} className="field w-full"/>
            </Field>
            <p className="text-xs text-gray-600 -mt-2 mb-3">One date covers everything between you and this person.</p>
            <Save saving={saving}/>
        </form>
    );
};
LendForm.propTypes = {people: PropTypes.array.isRequired, accounts: PropTypes.array.isRequired, onSave: PropTypes.func.isRequired};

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
    const [open, setOpen] = useState(null); // {kind: "account" | "pay" | "close" | "move" | "lend" | "settle", account}
    const sentKey = useRef(null);
    const personKey = useRef(null);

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

    // Every change goes through here: the passbook kept for the next turn is out of date after it, and so is
    // this page even when the change failed, since a save whose answer was lost still happened.
    const change = async (send, fallback) => {
        try {
            await send();
            setOpen(null);
        } catch (error) {
            toast.error(errorText(error, fallback));
        }
        readAgain();
        await load();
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
    const people = listed.filter((a) => a.type === "PERSON");
    const own = listed.filter((a) => a.type !== "PERSON");
    const money = accounts?.filter((a) => !a.archived && a.type !== "PERSON") ?? [];
    const owed = totalOf(people.filter((a) => a.balance > 0), "balance");
    const totals = [
        ["Net", totalOf(listed, "balance")],
        ["You have", totalOf(listed.filter(spendable), "balance")],
        ...(people.length ? [["Owed to you", owed]] : []),
        ["You owe", 0 - totalOf(listed.filter((a) => a.type === "CARD" || (a.type === "PERSON" && a.balance < 0)), "balance")],
    ];
    const main = (money.find((a) => a.isDefault && spendable(a)) ?? money.find(spendable))?.id;
    const link = "underline text-purple-700 cursor-pointer py-1";

    // A person not there yet gets an account first. Both keys are kept until every step is saved, so that pressing
    // Save again after a failure adds neither twice. The date goes last: money that turns a debt round drops it.
    const lend = ({way, name, amount, accountId, date, due}) => change(async () => {
        let id = people.find((a) => !a.archived && a.name.toLowerCase() === name.toLowerCase())?.id;
        if (!id) {
            const person = {name, type: "PERSON"};
            id = (await axiosConfig.post(API_ENDPOINTS.ACCOUNTS, {...person, requestKey: keyFor(personKey, person)})).data.id;
        }
        const entry = {
            type: "transfer",
            name: way === "lent" ? `Lent to ${name}` : `Borrowed from ${name}`,
            amount,
            ...(way === "lent" ? {accountId, toAccountId: id} : {accountId: id, toAccountId: accountId}),
            ...(date !== todayInputValue() && {date}),
        };
        await axiosConfig.post(API_ENDPOINTS.TRANSACTIONS, {...entry, requestKey: keyFor(sentKey, entry)});
        if (due) await axiosConfig.put(API_ENDPOINTS.ACCOUNT(id), {dueDate: due});
        personKey.current = null;
        sentKey.current = null;
    }, "Could not save it");

    // A transfer filled in with what is left, either way round.
    const settling = (a) => ({
        startAccount: a.balance > 0 ? a.id : main,
        start: {
            to: a.balance > 0 ? main : a.id, amount: String(Math.abs(a.balance)),
            name: a.balance > 0 ? `${a.name} paid back` : `Paid back ${a.name}`,
        },
    });

    return (
        <Dashboard>
            <main className="py-5 pb-10">
                <h1 className="text-2xl font-semibold mb-4">Accounts</h1>
                {!accounts && (failed
                    ? <p>Could not open your accounts. <button onClick={load} className={link}>Try again</button></p>
                    : <p className="text-gray-600">Opening your accounts…</p>)}
                {accounts && (
                    <div className="max-w-3xl flex flex-col gap-4">
                        <dl className={`panel grid tabular-nums ${totals.length > 3 ? "grid-cols-2 sm:grid-cols-4" : "grid-cols-3"}`}>
                            {totals.map(([label, value]) => (
                                <div key={label} className="px-3 py-3 min-w-0">
                                    <dt className="text-sm text-gray-600">{label}</dt>
                                    <dd className="dot text-lg break-words">₹{formatMoney(value)}</dd>
                                </div>
                            ))}
                        </dl>
                        <div className="flex flex-wrap gap-2">
                            <button type="button" className="add-btn" onClick={() => setOpen({kind: "account"})}>Add account</button>
                            <button type="button" onClick={() => setOpen({kind: "lend"})}
                                    className="press border border-purple-600 text-purple-700 rounded px-4 py-2 text-sm font-semibold cursor-pointer">
                                Lend or borrow
                            </button>
                            {accounts.filter((a) => !a.archived).length > 1 && (
                                <button type="button" onClick={() => setOpen({kind: "move"})}
                                        className="press border border-purple-600 text-purple-700 rounded px-4 py-2 text-sm font-semibold cursor-pointer">
                                    Transfer
                                </button>
                            )}
                        </div>
                        <ul className="panel">
                            {own.map((a) => (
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
                        {people.length > 0 && (
                            <section className="panel">
                                <h2 className="panel-head text-sm">Lent and borrowed</h2>
                                <ul className="tabular-nums">
                                    {people.map((a) => (
                                        <li key={a.id} className="px-4 py-3 border-b last:border-b-0 border-[#C9D8E6]">
                                            <p className="font-semibold break-words">
                                                {a.balance > 0 && `${a.name} owes you ₹${formatMoney(a.balance)}`}
                                                {a.balance < 0 && <span className="text-[#8A1C1C]">You owe {a.name} ₹{formatMoney(0 - a.balance)}</span>}
                                                {Number(a.balance) === 0 && <>{a.name} <span className="font-normal text-gray-600">· settled</span></>}
                                            </p>
                                            {a.dueDate && Number(a.balance) !== 0 && (
                                                <p className="text-sm text-gray-600">
                                                    {a.dueDate < todayInputValue() ? "Was due" : "Due"} {formatDate(a.dueDate)}
                                                </p>
                                            )}
                                            {!a.archived && (
                                                <div className="flex flex-wrap gap-x-4 text-sm">
                                                    {Number(a.balance) !== 0 && main && (
                                                        <button type="button" className={link} aria-label={`Settle with ${a.name}`}
                                                                onClick={() => setOpen({kind: "settle", account: a})}>Settle</button>
                                                    )}
                                                    <button type="button" className={link} aria-label={`Edit ${a.name}`}
                                                            onClick={() => setOpen({kind: "account", account: a})}>Edit</button>
                                                    {Number(a.balance) === 0 && (
                                                        <button type="button" className={link} aria-label={`Close ${a.name}`}
                                                                onClick={() => setOpen({kind: "close", account: a})}>Close</button>
                                                    )}
                                                </div>
                                            )}
                                        </li>
                                    ))}
                                </ul>
                            </section>
                        )}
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
                <Modal isOpen={open?.kind === "lend"} onClose={() => setOpen(null)} title="Lend or borrow">
                    {open?.kind === "lend" && <LendForm people={people.filter((a) => !a.archived)} accounts={money} onSave={lend}/>}
                </Modal>
                <Modal isOpen={open?.kind === "settle"} onClose={() => setOpen(null)} title="Settle up">
                    {open?.kind === "settle" && <Slip accounts={accounts} categories={{}} startType="transfer"
                                                      {...settling(open.account)} onSave={move}/>}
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
