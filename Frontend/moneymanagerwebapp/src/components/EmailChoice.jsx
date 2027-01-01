import {useContext, useState} from "react";
import toast from "react-hot-toast";
import Modal from "./Modal.jsx";
import {AppContext} from "../context/AppContext.jsx";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {EMAIL_CHOICES} from "../util/emailChoices.js";

// Shown once, after the first sign-in. Closing it means no to both.
const EmailChoice = () => {
    const {user, updateUser} = useContext(AppContext);
    const [choice, setChoice] = useState({remindersEnabled: false, reportsEnabled: false});
    const [saving, setSaving] = useState(false);

    const save = async (picked) => {
        setSaving(true);
        try {
            const response = await axiosConfig.put(API_ENDPOINTS.UPDATE_PROFILE, picked);
            updateUser({...user, ...response.data});
        } catch (error) {
            toast.error(error.response?.data?.message || "Failed to save");
        } finally {
            setSaving(false);
        }
    };

    return (
        <Modal isOpen title="Which emails do you want?"
               onClose={() => save({remindersEnabled: false, reportsEnabled: false})}>
            <form onSubmit={(e) => { e.preventDefault(); save(choice); }} className="space-y-4">
                {EMAIL_CHOICES.map(([field, title, note]) => (
                    <label key={field} className="flex items-center justify-between gap-3 cursor-pointer">
                        <span><span className="block font-semibold">{title}</span>
                            <span className="block text-sm text-gray-600">{note}</span></span>
                        <input type="checkbox" className="w-5 h-5 accent-[#1D4E89] shrink-0" checked={choice[field]}
                               onChange={(e) => setChoice((c) => ({...c, [field]: e.target.checked}))}/>
                    </label>
                ))}
                <p className="text-sm text-gray-600">You can change this on your Profile page.</p>
                <div className="flex justify-end">
                    <button type="submit" disabled={saving} className="add-btn px-6">Save</button>
                </div>
            </form>
        </Modal>
    );
};

export default EmailChoice;
