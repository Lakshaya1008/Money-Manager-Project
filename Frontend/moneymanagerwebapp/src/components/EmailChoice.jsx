import {useContext, useEffect, useState} from "react";
import toast from "react-hot-toast";
import Modal from "./Modal.jsx";
import {AppContext} from "../context/AppContext.jsx";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {EMAIL_CHOICES} from "../util/emailChoices.js";

const NONE = {remindersEnabled: false, reportsEnabled: false};

// Shown once, after the first sign-in. Closing it means no to both.
const EmailChoice = () => {
    const {user, updateUser} = useContext(AppContext);
    const [choice, setChoice] = useState(NONE);
    const [saving, setSaving] = useState(false);
    const [ask, setAsk] = useState(false);
    const [failed, setFailed] = useState(false);

    // The saved copy can be old: ask the server, as another device may have answered already.
    useEffect(() => {
        axiosConfig.get(API_ENDPOINTS.GET_USER_INFO)
            .then(({data}) => { updateUser(data); setAsk(data.emailsAsked === false); })
            .catch(() => {}); // asked again on the next visit
    }, [updateUser]);

    const save = async (picked) => {
        if (saving) return;
        setSaving(true);
        try {
            const response = await axiosConfig.put(API_ENDPOINTS.UPDATE_PROFILE, picked);
            updateUser({...user, ...response.data});
            setAsk(false);
        } catch (error) {
            setFailed(true);
            toast.error(error.response?.data?.message || "Failed to save");
        } finally {
            setSaving(false);
        }
    };

    if (!ask) return null;

    return (
        <Modal isOpen title="Which emails do you want?"
               onClose={() => (failed ? setAsk(false) : save(NONE))}>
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
