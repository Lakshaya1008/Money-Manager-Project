import {Pencil, Plus, Tag, Trash2} from "lucide-react";
import PropTypes from "prop-types";

const COLUMNS = [["INCOME", "Money in", "Add income category"], ["EXPENSE", "Spending", "Add expense category"]];

const CategoryList = ({categories = [], onAddCategory, onEditCategory, onDeleteCategory}) => (
    <div className="grid md:grid-cols-2 gap-4 items-start">
        {COLUMNS.map(([type, title, addLabel]) => {
            const list = categories.filter((c) => c.type === type);
            return (
                <section key={type} className="panel">
                    <h2 className="panel-head">{title} ({list.length})</h2>
                    <ul>
                        {list.map((category) => (
                            <li key={category.id} className="flex items-center gap-3 px-4 min-h-14 border-b border-[#C9D8E6]">
                                <span className="w-8 flex justify-center text-2xl shrink-0">
                                    {category.icon?.startsWith("http")
                                        ? <img loading="lazy" src={category.icon} alt="" className="w-7 h-7 object-contain" />
                                        : category.icon || <Tag size={18} strokeWidth={1.5} className="text-gray-500" />}
                                </span>
                                <span className="dot uppercase grow min-w-0 truncate">{category.name}</span>
                                <button onClick={() => onEditCategory(category)} aria-label={`Edit ${category.name}`}
                                        className="press p-3 text-purple-700 cursor-pointer"><Pencil size={16} strokeWidth={1.5} /></button>
                                <button onClick={() => onDeleteCategory(category)} aria-label={`Delete ${category.name}`}
                                        className="press p-3 -mr-3 text-[#8A1C1C] cursor-pointer"><Trash2 size={16} strokeWidth={1.5} /></button>
                            </li>
                        ))}
                    </ul>
                    <button onClick={() => onAddCategory(type)} className="flex items-center gap-2 w-full px-4 min-h-12 text-purple-700 cursor-pointer hover:bg-purple-50">
                        <Plus size={16} /> {addLabel}
                    </button>
                </section>
            );
        })}
    </div>
);

CategoryList.propTypes = {
    categories: PropTypes.arrayOf(PropTypes.shape({
        id: PropTypes.number.isRequired,
        name: PropTypes.string.isRequired,
        type: PropTypes.string.isRequired,
        icon: PropTypes.string,
    })),
    onAddCategory: PropTypes.func.isRequired,
    onEditCategory: PropTypes.func.isRequired,
    onDeleteCategory: PropTypes.func.isRequired,
};

export default CategoryList;
