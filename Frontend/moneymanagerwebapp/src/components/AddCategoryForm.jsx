import {useState, useEffect} from "react";
import PropTypes from "prop-types";
import EmojiPickerPopup from "./EmojiPickerPopup.jsx";

const AddCategoryForm = ({onAddCategory, initialCategoryData, isEditing = false}) => {
    const [name, setName] = useState("");
    const [type, setType] = useState("INCOME");
    const [icon, setIcon] = useState("");
    const [limit, setLimit] = useState("");
    const [saving, setSaving] = useState(false);

    useEffect(() => {
        if (initialCategoryData) {
            setName(initialCategoryData.name || "");
            setType(initialCategoryData.type || "INCOME");
            setIcon(initialCategoryData.icon || "");
            setLimit(initialCategoryData.monthlyLimit ? String(initialCategoryData.monthlyLimit) : "");
        }
    }, [initialCategoryData]);

    const handleSubmit = async (e) => {
        e.preventDefault();
        const categoryData = { name: name.trim(), type, icon,
            ...(type === "EXPENSE" && { monthlyLimit: Number(limit) }) };
        if (isEditing && initialCategoryData?.id) {
            categoryData.id = initialCategoryData.id;
        }
        setSaving(true);
        await onAddCategory(categoryData);
        setSaving(false);
    };

    return (
        <form onSubmit={handleSubmit}>
            <EmojiPickerPopup icon={icon} onSelect={setIcon} />

            {/* Category name */}
            <div className="mb-4">
                <label htmlFor="categoryName" className="block text-sm font-medium text-gray-700 mb-2">
                    Category name *
                </label>
                <input
                    type="text"
                    id="categoryName"
                    value={name}
                    onChange={(e) => setName(e.target.value)}
                    placeholder="e.g., Salary, Groceries"
                    className="w-full px-4 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent"
                    required
                />
            </div>

            {/* Category type */}
            {isEditing ? (
                // Fix: in edit mode, type is immutable — show a read-only badge
                // instead of hiding it entirely. Previously the user had no idea
                // whether they were editing an INCOME or EXPENSE category.
                <div className="mb-6">
                    <label className="block text-sm font-medium text-gray-700 mb-2">
                        Category type
                    </label>
                    <div className="flex items-center gap-2">
                        <span className={`inline-flex items-center px-3 py-1.5 rounded-lg text-sm font-medium border ${
                            type === "INCOME"
                                ? "bg-green-50 text-green-700 border-green-200"
                                : "bg-red-50 text-red-700 border-red-200"
                        }`}>
                            {type === "INCOME" ? "Income" : "Expense"}
                        </span>
                        <p className="text-xs text-gray-400">Cannot be changed after creation</p>
                    </div>
                </div>
            ) : (
                <div className="mb-6">
                    <label htmlFor="categoryType" className="block text-sm font-medium text-gray-700 mb-2">
                        Category type *
                    </label>
                    <select
                        id="categoryType"
                        value={type}
                        onChange={(e) => setType(e.target.value)}
                        className="w-full px-4 py-2 border border-gray-300 rounded-lg focus:ring-2 focus:ring-purple-500 focus:border-transparent"
                        required
                    >
                        <option value="INCOME">Income</option>
                        <option value="EXPENSE">Expense</option>
                    </select>
                    <p className="text-xs text-gray-500 mt-1">
                        Category type cannot be changed after creation
                    </p>
                </div>
            )}

            {type === "EXPENSE" && (
                <div className="mb-6">
                    <label htmlFor="categoryLimit" className="block text-sm font-medium text-gray-700 mb-2">
                        Monthly limit (optional)
                    </label>
                    <input type="number" step="0.01" min="0" id="categoryLimit" value={limit}
                           onChange={(e) => setLimit(e.target.value)} placeholder="No limit" className="field w-full"/>
                </div>
            )}

            <div className="flex justify-end gap-3 mt-6">
                <button
                    type="submit"
                    disabled={saving}
                    className="px-6 py-2 bg-purple-600 text-white rounded-lg hover:bg-purple-700 transition-colors"
                >
                    {isEditing ? "Update category" : "Add category"}
                </button>
            </div>
        </form>
    );
};

AddCategoryForm.propTypes = {
    onAddCategory: PropTypes.func.isRequired,
    initialCategoryData: PropTypes.shape({
        id: PropTypes.number,
        name: PropTypes.string,
        type: PropTypes.string,
        icon: PropTypes.string,
        monthlyLimit: PropTypes.number,
    }),
    isEditing: PropTypes.bool,
};

export default AddCategoryForm;