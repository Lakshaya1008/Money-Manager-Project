import {useEffect, useState} from "react";
import PropTypes from "prop-types";
import CustomLineChart from "./CustomLineChart.jsx";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {formatDate, formatDateShort, formatMoney} from "../util/util.js";

const lowestOf = (days) => days.reduce((low, d) => (d.balance < low.balance ? d : low));

// What the money may be over the coming days. `changed` asks again after a change to the accounts.
const Forecast = ({changed}) => {
    const [length, setLength] = useState(30);
    const [result, setResult] = useState(null);
    const [failed, setFailed] = useState(false);

    useEffect(() => {
        let current = true;
        setFailed(false);
        axiosConfig.get(API_ENDPOINTS.CASH_FLOW, {params: {days: length}})
            .then(({data}) => current && setResult({...data, length}))
            .catch(() => current && (setResult(null), setFailed(true)));
        return () => {
            current = false;
        };
    }, [length, changed]);

    // figures for another length are not shown under the button just pressed
    const lowest = result?.length === length && lowestOf(result.days);
    return (
        <section className="panel tabular-nums">
            <div className="panel-head py-1">
                <h2>Forecast (estimate)</h2>
                <span role="group" aria-label="Days ahead" className="flex gap-1">
                    {[7, 30, 90].map((n) => (
                        <button key={n} type="button" aria-pressed={length === n} onClick={() => setLength(n)}
                                className="press border border-[#1D4E89] rounded px-2 py-1 text-sm cursor-pointer aria-pressed:bg-purple-600 aria-pressed:text-white">
                            {n} days
                        </button>
                    ))}
                </span>
            </div>
            {failed && <p className="px-4 py-3 text-sm">Could not work out the forecast.</p>}
            {lowest && (
                <>
                    <p className="px-4 py-2 text-sm">
                        Lowest: <b className={lowest.balance < 0 ? "text-[#8A1C1C]" : ""}>₹{formatMoney(lowest.balance)}</b> on {formatDate(lowest.date)}.
                        <span className="block text-gray-600">From today’s ₹{formatMoney(result.today)}, your standing instructions, card bills and money to pay back.
                            Everyday spending is not guessed.</span>
                    </p>
                    <div className="p-2">
                        <CustomLineChart color="#1D4E89" gradientId="forecast"
                                         data={result.days.map((d) => ({month: formatDateShort(d.date), totalAmount: d.balance, items: []}))}/>
                    </div>
                </>
            )}
        </section>
    );
};
Forecast.propTypes = {changed: PropTypes.array};

export default Forecast;
