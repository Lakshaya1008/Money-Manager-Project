import Dashboard from "../components/Dashboard.jsx";
import {useUser} from "../hooks/useUser.jsx";
import CategoryList from "../components/CategoryList.jsx";
import {useEffect, useState} from "react";
import axiosConfig from "../util/axiosConfig.jsx";
import {readAgain} from "../util/passbookStore.js";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import toast from "react-hot-toast";
import Modal from "../components/Modal.jsx";
import AddCategoryForm from "../components/AddCategoryForm.jsx";
import DeleteAlert from "../components/DeleteAlert.jsx";

const Category = () => {
    useUser();
    const [categoryData, setCategoryData] = useState(null); // null until read, so that no list is shown as empty
    const [failed, setFailed] = useState(false);
    const [adding, setAdding] = useState(null); // {type} of the category being added
    const [openEditCategoryModal, setOpenEditCategoryModal] = useState(false);
    const [openDeleteAlert, setOpenDeleteAlert] = useState({
        show: false,
        data: null,
    });
    const [selectedCategory, setSelectedCategory] = useState(null);

    const fetchCategoryDetails = async () => {
        setFailed(false);
        try {
            setCategoryData((await axiosConfig.get(API_ENDPOINTS.GET_ALL_CATEGORIES)).data);
        } catch (error) {
            setFailed(true);
            toast.error(error.response?.data?.message || "Failed to load categories");
        }
    };

    useEffect(() => {
        fetchCategoryDetails();
    }, []);

    const handleAddCategory = async (category) => {
        const {name, type, icon} = category;

        if (!name.trim()) {
            toast.error("Category name is required");
            return;
        }

        const isDuplicate = categoryData.some((cat) => {
            return cat.type === type && cat.name.toLowerCase() === name.trim().toLowerCase();
        });

        if (isDuplicate) {
            toast.error("Category name already exists");
            return;
        }

        try {
            const response = await axiosConfig.post(API_ENDPOINTS.ADD_CATEGORY, {name, type, icon});
            if (response.status === 201) {
                toast.success("Category added successfully");
                readAgain();
                setAdding(null);
                setCategoryData((list) => [...list, response.data]);
            }
        }catch (error) {
            toast.error(error.response?.data?.message || "Failed to add category");
        }
    }

    const handleEditCategory = (categoryToEdit) => {
        setSelectedCategory(categoryToEdit);
        setOpenEditCategoryModal(true);
    }

    const handleUpdateCategory = async (updatedCategory) => {
        const {id, name, icon} = updatedCategory;
        if (!name.trim()) {
            toast.error("Category name is required");
            return;
        }

        if (!id) {
            toast.error("Category ID is missing for update");
            return;
        }

        try {
            const {data} = await axiosConfig.put(API_ENDPOINTS.UPDATE_CATEGORY(id), {name, icon});
            setOpenEditCategoryModal(false);
            setSelectedCategory(null);
            toast.success("Category updated successfully");
            readAgain();
            setCategoryData((list) => list.map((cat) => (cat.id === data.id ? data : cat)));
        }catch(error) {
            toast.error(error.response?.data?.message || "Failed to update category");
        }
    }

    const handleDeleteCategory = (categoryToDelete) => {
        setSelectedCategory(categoryToDelete);
        setOpenDeleteAlert({ show: true, data: categoryToDelete.id });
    }

    const deleteCategory = async (id) => {
        try {
            await axiosConfig.delete(API_ENDPOINTS.DELETE_CATEGORY(id));
            setOpenDeleteAlert({ show: false, data: null });
            setSelectedCategory(null);
            toast.success("Category deleted successfully");
            readAgain();
            setCategoryData((list) => list.filter((cat) => cat.id !== id));
        } catch(error) {
            toast.error(error.response?.data?.message || "Failed to delete category");
        }
    }

    return (
        <Dashboard activeMenu="Category">
            <div className="py-5">
                <h1 className="text-2xl font-semibold">Categories</h1>
                <p className="text-sm text-gray-600 mb-4">The heads your entries are written under</p>

                {!categoryData && (failed
                    ? <p>Could not open your categories.{" "}
                        <button onClick={fetchCategoryDetails} className="underline text-purple-700 cursor-pointer py-1">Try again</button></p>
                    : <p role="status" className="text-gray-600">Opening your categories…</p>)}
                {categoryData && <CategoryList
                    categories={categoryData}
                    onAddCategory={(type) => setAdding({type})}
                    onEditCategory={handleEditCategory}
                    onDeleteCategory={handleDeleteCategory}
                />}

                <Modal isOpen={!!adding} onClose={() => setAdding(null)} title="Add category">
                    <AddCategoryForm onAddCategory={handleAddCategory} initialCategoryData={adding}/>
                </Modal>

                {/* Edit Category Modal */}
                <Modal
                    onClose={() => {
                        setOpenEditCategoryModal(false);
                        setSelectedCategory(null);
                    }}
                    isOpen={openEditCategoryModal}
                    title="Update category"
                >
                    <AddCategoryForm
                        initialCategoryData={selectedCategory}
                        onAddCategory={handleUpdateCategory}
                        isEditing={true}
                    />
                </Modal>

                {/* Delete category Modal */}
                <Modal
                    isOpen={openDeleteAlert.show}
                    onClose={() => {
                        setOpenDeleteAlert({ show: false, data: null });
                        setSelectedCategory(null);
                    }}
                    title="Delete category"
                >
                    <DeleteAlert
                        content={`Are you sure you want to delete "${selectedCategory?.name}"? This action cannot be undone.`}
                        onDelete={() => deleteCategory(openDeleteAlert.data)}
                    />
                </Modal>
            </div>
        </Dashboard>
    )
}

export default Category;