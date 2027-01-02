import {useLayoutEffect, useMemo, useRef, useState} from "react";
import PropTypes from "prop-types";
import {formatDate, formatMoney} from "../util/util.js";
import {columnsFit, moneyColumns} from "../util/passbook.js";

// Marks an entry a standing instruction wrote.
const stamp = (r) => r.recurringId && <span className="stamp">Monthly</span>;

// A line of the page that is not an entry: a balance carried over, or a total.
export const Line = ({label, balance, moneyIn, spent}) => (
    <div className="row">
        <span className="c-what uppercase">{label}</span>
        {spent !== undefined && <span className="c-wd text-[#8A1C1C]">{formatMoney(spent)}</span>}
        {moneyIn !== undefined && <span className="c-dp text-[#1F6B3A]">{formatMoney(moneyIn)}</span>}
        {balance !== undefined && <span className="c-bal">{formatMoney(balance)}</span>}
    </div>
);
Line.propTypes = {label: PropTypes.string.isRequired, balance: PropTypes.number, moneyIn: PropTypes.number, spent: PropTypes.number};

// A ruled passbook page of entries. Without onEdit and onRemove it is only read, as in Statements.
// noBalance: for rows that do not follow one another, such as one kind of entry. figures: the amounts and
// balances written on its other lines, so that the columns hold them too.
const Book = ({rows, printed, onEdit, onRemove, className = "", top, message, bottom, noBalance, figures = []}) => {
    const book = useRef(null);
    const [width, setWidth] = useState(0);
    const measured = useMemo(() => moneyColumns([...rows, ...figures]), [rows, figures]);
    const columns = noBalance ? {...measured, balance: 0} : measured;

    // Measured before the first paint, so a page turns in already laid out.
    useLayoutEffect(() => {
        const page = book.current;
        setWidth(page.clientWidth - parseFloat(getComputedStyle(page).paddingLeft || 0));
        const watcher = new ResizeObserver(([entry]) => setWidth(entry.contentRect.width));
        watcher.observe(page);
        return () => watcher.disconnect();
    }, []);

    const tight = width > 0 && !columnsFit(width, columns, !!onRemove);

    return (
        <section ref={book} className={`book ${tight ? "book-tight" : ""} ${onRemove ? "" : "book-read"} ${className}`}
                 style={{"--money-col": `${columns.amount}px`, "--balance-col": `${columns.balance}px`}}>
            {top}
            <div className="row row-head" aria-hidden="true">
                <span className="c-date">Date</span><span className="c-what">Particulars</span><span className="c-head">Head</span>
                <span className="c-wd">Withdrawals</span><span className="c-dp">Deposits</span>{!noBalance && <span className="c-bal">Balance</span>}
            </div>
            {message}
            {/* shortcut: every entry is drawn at once; page the list if passbooks reach a few thousand rows */}
            {rows.map((r) => (
                <div key={r.key} className={`row ${r.key === printed ? "print" : ""}`}>
                    <span className="c-date">{formatDate(r.date.slice(0, 10))}</span>
                    {onEdit
                        ? <button onClick={() => onEdit(r)} className="c-what uppercase text-left truncate cursor-pointer"
                                  aria-label={`Edit ${r.name}`}>{stamp(r)}{r.name}</button>
                        : <span className="c-what uppercase truncate">{stamp(r)}{r.name}</span>}
                    <span className="c-head truncate text-gray-700">{r.categoryName}</span>
                    <span className="c-wd text-[#8A1C1C]">{r.type === "expense" && <><i className="not-italic sm-only">-</i>{formatMoney(r.amount)}</>}
                        {r.type === "transfer" && !r.incoming && <i className="not-italic text-gray-600">{formatMoney(r.amount)}</i>}</span>
                    <span className="c-dp text-[#1F6B3A]">{r.type === "income" && <><i className="not-italic sm-only">+</i>{formatMoney(r.amount)}</>}
                        {r.type === "transfer" && r.incoming && <i className="not-italic text-gray-600">{formatMoney(r.amount)}</i>}</span>
                    {!noBalance && <span className="c-bal">{formatMoney(r.balance)}</span>}
                    {onRemove && <button onClick={() => onRemove(r)} className="c-del press text-[#8A1C1C] text-xl cursor-pointer"
                                         aria-label={`Delete ${r.name}`}>×</button>}
                </div>
            ))}
            {bottom}
        </section>
    );
};

Book.propTypes = {
    rows: PropTypes.array.isRequired,
    printed: PropTypes.string,
    onEdit: PropTypes.func,
    onRemove: PropTypes.func,
    className: PropTypes.string,
    top: PropTypes.node,
    message: PropTypes.node,
    bottom: PropTypes.node,
    noBalance: PropTypes.bool,
    figures: PropTypes.array,
};

export default Book;
