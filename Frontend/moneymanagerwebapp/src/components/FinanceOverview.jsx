import PropTypes from "prop-types";
import CustomPieChart from "./CustomPieChart.jsx";
import {addThousandsSeparator} from "../util/util.js";

const COLORS = ["#59168B", "#a0090e", "#016630", "#b45309", "#1d4ed8", "#be185d", "#0f766e", "#6b7280"];

const FinanceOverview = ({expenseByCategory = [], totalExpense}) => (
    <div className="card">
        <h5 className="text-lg">Spending by Category</h5>
        {expenseByCategory.length === 0 ? (
            <p className="text-sm text-gray-400 text-center py-16">No expenses yet.</p>
        ) : (
            <CustomPieChart
                data={expenseByCategory}
                label="Total Expenses"
                totalAmount={`₹${addThousandsSeparator(totalExpense)}`}
                colors={COLORS}
                showTextAnchor
            />
        )}
    </div>
);

FinanceOverview.propTypes = {
    expenseByCategory: PropTypes.array,
    totalExpense: PropTypes.number,
};

export default FinanceOverview;
