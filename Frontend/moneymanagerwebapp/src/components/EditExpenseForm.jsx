import {todayInputValue} from "../util/util.js";
import { useState, useEffect } from "react";
import PropTypes from "prop-types";
import EmojiPickerPopup from "./EmojiPickerPopup.jsx";
import { Link } from "react-router";

const EditExpenseForm = ({ expense, onSave, categories = [] }) => {
    const [saving, setSaving] = useState(false);
    const [name, setName] = useState("");
    const [amount, setAmount] = useState("");
    const [categoryId, setCategoryId] = useState("");
    const [date, setDate] = useState("");
    const [icon, setIcon] = useState("");

    // Pre-fill form fields when the modal opens with an existing expense record
    useEffect(() => {
        if (expense) {
            setName(expense.name || "");
            setAmount(expense.amount?.toString() || "");
            setCategoryId(expense.categoryId?.toString() || "");
            // ISO datetime → date-only string for the date input (yyyy-MM-dd)
            setDate(expense.date ? expense.date.split("T")[0] : "");
            setIcon(expense.icon || "");
        }
    }, [expense]);

    const handleSubmit = async (e) => {
        e.preventDefault();
        // Send the date only if it was changed, and keep the time the entry already had.
        const oldDay = expense.date?.split("T")[0];
        const newDate = date && date !== oldDay ? `${date}T${expense.date?.split("T")[1] || "00:00:00"}` : undefined;
        setSaving(true);
        await onSave({
            name: name.trim(),
            amount: parseFloat(amount),
            categoryId: parseInt(categoryId),
            date: newDate,
            icon: icon || undefined,
        });
        setSaving(false);
    };

    return (
        <form onSubmit={handleSubmit}>
            <EmojiPickerPopup icon={icon} onSelect={setIcon} />

            <div className="mb-4">
                <label htmlFor="editExpenseName" className="block text-sm font-medium text-gray-700 mb-2">
                    Expense Name *
                </label>
                <input
                    type="text"
                    id="editExpenseName"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="e.g., Groceries"
                    className="w-full px-4 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent"
                    required
                />
            </div>

            <div className="mb-4">
                <label htmlFor="editExpenseAmount" className="block text-sm font-medium text-gray-700 mb-2">
                    Amount *
                </label>
                <input
                    type="number"
                    id="editExpenseAmount"
                    value={amount}
                    onChange={(e) => setAmount(e.target.value)}
                    placeholder="0.00"
                    min="0.01"
                    step="0.01"
                    className="w-full px-4 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent"
                    required
                />
            </div>

            <div className="mb-4">
                <label htmlFor="editExpenseCategory" className="block text-sm font-medium text-gray-700 mb-2">
                    Category *
                </label>
                {categories.length === 0 ? (
                    <p className="text-sm text-amber-600 bg-amber-50 p-3 rounded-lg">
                        No expense categories yet.{" "}
                        <Link to="/category" className="underline font-medium">Create one first →</Link>
                    </p>
                ) : (
                    <select
                        id="editExpenseCategory"
                        value={categoryId}
                        onChange={(e) => setCategoryId(e.target.value)}
                        className="w-full px-4 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent"
                        required
                    >
                        <option value="">Select a category</option>
                        {categories.map((cat) => (
                            <option key={cat.id} value={cat.id}>{cat.name}</option>
                        ))}
                    </select>
                )}
            </div>

            <div className="mb-6">
                <label htmlFor="editExpenseDate" className="block text-sm font-medium text-gray-700 mb-2">
                    Date
                </label>
                <input
                    type="date"
                    id="editExpenseDate"
                    max={[todayInputValue(), expense.date?.split("T")[0] || ""].sort().pop()}
                    value={date}
                    onChange={(e) => setDate(e.target.value)}
                    className="w-full px-4 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent"
                />
            </div>

            <div className="flex justify-end">
                <button
                    type="submit"
                    disabled={saving || categories.length === 0}
                    className="px-6 py-2 bg-purple-600 text-white rounded-lg hover:bg-purple-700 transition-colors disabled:opacity-50 disabled:cursor-not-allowed"
                >
                    Save Changes
                </button>
            </div>
        </form>
    );
};

EditExpenseForm.propTypes = {
    expense: PropTypes.shape({
        id: PropTypes.number,
        name: PropTypes.string,
        amount: PropTypes.oneOfType([PropTypes.number, PropTypes.string]),
        categoryId: PropTypes.number,
        date: PropTypes.string,
        icon: PropTypes.string,
    }),
    onSave: PropTypes.func.isRequired,
    categories: PropTypes.array,
};

export default EditExpenseForm;