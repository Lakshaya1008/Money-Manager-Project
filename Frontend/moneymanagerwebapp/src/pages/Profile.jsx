import Modal from "../components/Modal.jsx";
import { useContext, useEffect, useState } from "react";
import Dashboard from "../components/Dashboard.jsx";
import { useUser } from "../hooks/useUser.jsx";
import { AppContext } from "../context/AppContext.jsx";
import axiosConfig from "../util/axiosConfig.jsx";
import { API_ENDPOINTS } from "../util/apiEndpoints.js";
import toast from "react-hot-toast";
import { LoaderCircle, User, Lock } from "lucide-react";
import { useNavigate } from "react-router";
import PropTypes from "prop-types";
import Logo from "../components/Logo.jsx";
import PageTurn from "../components/PageTurn.jsx";
import { accountNumber } from "../util/passbook.js";
import ProfilePhotoSelector from "../components/ProfilePhotoSelector.jsx";
import uploadProfileImage from "../util/uploadProfileImage.js";
import { formatDate } from "../util/util.js";
import { EMAIL_CHOICES } from "../util/emailChoices.js";
import { Field, Save, useSubmit } from "../components/Form.jsx";

const PaydayForm = ({ user, onSave }) => {
    // only what was changed is sent, so a box that opened empty before the profile arrived clears nothing
    const [opened] = useState(() => [String(user?.payday || ""), String(user?.monthlySavingsTarget || "")]);
    const [payday, setPayday] = useState(opened[0]);
    const [savings, setSavings] = useState(opened[1]);
    const [saving, submit] = useSubmit(() => onSave({
        ...(payday !== opened[0] && { payday: Number(payday) }),
        ...(savings !== opened[1] && { monthlySavingsTarget: Number(savings) }),
    }));
    return (
        <form onSubmit={submit}>
            <Field label="Payday: the day of the month your pay arrives">
                <input type="number" min="1" max="31" step="1" value={payday} onChange={(e) => setPayday(e.target.value)}
                       placeholder="Not set" className="field w-full" />
            </Field>
            <Field label="Savings to keep aside each month">
                <input type="number" min="0" step="0.01" value={savings} onChange={(e) => setSavings(e.target.value)}
                       placeholder="0.00" className="field w-full" />
            </Field>
            <Save saving={saving} />
        </form>
    );
};
PaydayForm.propTypes = { user: PropTypes.object, onSave: PropTypes.func.isRequired };

const Profile = () => {
    useUser();
    const { user, updateUser, login, clearUser } = useContext(AppContext);
    const navigate = useNavigate();

    const [emailsSaving, setEmailsSaving] = useState(false);
    const handleToggleEmail = async (field, on) => {
        setEmailsSaving(true);
        try {
            const response = await axiosConfig.put(API_ENDPOINTS.UPDATE_PROFILE, {[field]: on});
            updateUser({ ...user, ...response.data });
            toast.success(on ? "Emails turned on" : "Emails turned off");
        } catch (error) {
            toast.error(error.response?.data?.message || "Failed to save");
        } finally {
            setEmailsSaving(false);
        }
    };

    const savePayday = async (body) => {
        try {
            const response = await axiosConfig.put(API_ENDPOINTS.UPDATE_PROFILE, body);
            updateUser({ ...user, ...response.data });
            toast.success("Saved");
            closeModal();
        } catch (error) {
            toast.error(error.response?.data?.message || "Failed to save");
        }
    };

    useEffect(() => {
        axiosConfig.get(API_ENDPOINTS.GET_USER_INFO)
            .then((response) => updateUser(response.data))
            .catch(() => {});
    }, [updateUser]);

    const [modal, setModal] = useState(null); // null | "photo" | "name" | "password" | "payday"
    const closeModal = () => setModal(null);

    // ── Photo ──────────────────────────────────────────────────────────────
    const [profilePhoto, setProfilePhoto] = useState(null);
    const [photoLoading, setPhotoLoading] = useState(false);

    const handleSavePhoto = async (e) => {
        e.preventDefault();
        if (!profilePhoto) return;
        setPhotoLoading(true);
        try {
            const profileImageUrl = typeof profilePhoto === "string"
                ? profilePhoto
                : ((await uploadProfileImage(profilePhoto)) || user?.profileImageUrl || "");
            const response = await axiosConfig.put(API_ENDPOINTS.UPDATE_PROFILE, {
                fullName: user?.fullName,
                profileImageUrl,
            });
            if (response.status === 200) {
                updateUser({ ...user, ...response.data });
                setProfilePhoto(null);
                toast.success("Profile photo updated");
                closeModal();
            }
        } catch (error) {
            toast.error(error.response?.data?.message || error.message || "Failed to update photo");
        } finally {
            setPhotoLoading(false);
        }
    };

    // ── Name — single fullName field ───────────────────────────────────────
    // FIXED: replaced fragile firstName + lastName split with a single fullName field.
    // The split was breaking single-word names ("Madonna" → lastName required but empty)
    // and multi-part names ("Mary Jane Watson" → lost "Watson" on save).
    // from util.js — eliminates the moment.js dependency on this page.
    const [fullName, setFullName] = useState(user?.fullName || "");
    const [nameLoading, setNameLoading] = useState(false);

    const openNameModal = () => {
        setFullName(user?.fullName || "");
        setModal("name");
    };

    const handleSaveName = async (e) => {
        e.preventDefault();
        if (!fullName.trim()) { toast.error("Name cannot be empty"); return; }
        setNameLoading(true);
        try {
            const response = await axiosConfig.put(API_ENDPOINTS.UPDATE_NAME, { fullName: fullName.trim() });
            if (response.status === 200) {
                updateUser({ ...user, fullName: fullName.trim() });
                toast.success("Name updated successfully");
                closeModal();
            }
        } catch (error) {
            toast.error(error.response?.data?.message || "Failed to update name");
        } finally {
            setNameLoading(false);
        }
    };

    // ── Password ───────────────────────────────────────────────────────────
    const [oldPassword, setOldPassword] = useState("");
    const [newPassword, setNewPassword] = useState("");
    const [confirmPassword, setConfirmPassword] = useState("");
    const [passwordLoading, setPasswordLoading] = useState(false);

    const openPasswordModal = () => {
        setOldPassword(""); setNewPassword(""); setConfirmPassword("");
        setModal("password");
    };

    const handleChangePassword = async (e) => {
        e.preventDefault();
        if (!oldPassword.trim())            { toast.error("Please enter your current password"); return; }
        if (newPassword.length < 6)         { toast.error("New password must be at least 6 characters"); return; }
        if (newPassword !== confirmPassword) { toast.error("Passwords do not match"); return; }
        setPasswordLoading(true);
        try {
            await axiosConfig.get(API_ENDPOINTS.GET_USER_INFO); // renews a run-out token now, before the lock
            // Under the renewal lock: a renewal must not cross the change that ends the other sign-ins.
            await navigator.locks.request("renew", async () => {
                const response = await axiosConfig.put(API_ENDPOINTS.CHANGE_PASSWORD, {oldPassword, newPassword}, {inLock: true});
                if (response.status === 200 && JSON.parse(localStorage.getItem("user") || "null")?.id === user.id) {
                    // Other devices are signed out; this one continues with the new token.
                    login(user, response.data.token);
                    toast.success("Password changed successfully");
                    closeModal();
                }
            });
        } catch (error) {
            toast.error(error.response?.data?.message || "Failed to change password");
        } finally {
            setPasswordLoading(false);
        }
    };

    const inputClass = "w-full pl-9 pr-4 py-2.5 border border-gray-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-purple-400 focus:border-transparent";

    return (
        <Dashboard activeMenu="Profile">
            <div className="py-5 pb-10">
                <h1 className="text-2xl font-semibold mb-4">Profile</h1>
                <div className="grid gap-4 xl:grid-cols-2 items-start">
                    {/* The first page of the passbook: whose it is. */}
                    <section className="book">
                        <div className="flex items-center gap-4 px-4 sm:px-6 py-4 border-b-2 border-purple-600 text-purple-800">
                            <Logo className="h-14 w-14" />
                            <p className="font-bold text-2xl leading-tight uppercase">Money Manager
                                <span className="block text-sm font-semibold normal-case">Passbook</span></p>
                        </div>
                        <div className="flex flex-col sm:flex-row-reverse gap-6 px-4 sm:px-6 py-5">
                            <div className="flex flex-col items-center gap-3 shrink-0">
                                <div className="relative">
                                    <img src={user?.profileImageUrl || `https://api.dicebear.com/7.x/initials/svg?backgroundColor=1D4E89&seed=${user?.fullName}`}
                                         alt="Your photo" className="w-32 h-40 object-cover border border-[#7D8FA6]" />
                                    <Logo className="absolute -left-7 -bottom-4 h-16 w-16 text-purple-700 opacity-80 pointer-events-none" />
                                </div>
                                <button onClick={() => setModal("photo")} className="text-sm text-purple-700 underline cursor-pointer py-1">Change photo</button>
                            </div>
                            <dl className="dot grow min-w-0 text-[15px]">
                                {[["Account No.", accountNumber(user?.id)], ["Name", user?.fullName], ["Email", user?.email],
                                    ["Date of issue", formatDate(user?.createdAt) || "—"]].map(([term, value]) => (
                                    <div key={term} className="grid grid-cols-[8.5rem_1ch_minmax(0,1fr)] gap-x-2 py-2.5 border-b border-[#C9D8E6] uppercase">
                                        <dt>{term}</dt>
                                        <span aria-hidden="true">:</span>
                                        <dd className={`break-words ${term === "Email" ? "normal-case break-all" : ""}`}>{value}</dd>
                                    </div>
                                ))}
                            </dl>
                        </div>
                        <PageTurn page="/profile" />
                    </section>

                    <section className="panel">
                        <h2 className="panel-head">Settings</h2>
                        {[["Name", "How it shows in your passbook", "Edit name", openNameModal],
                            ["Password", "Changing it signs out your other devices", "Change password", openPasswordModal],
                            ["Payday and savings", user?.payday ? `Pay arrives on day ${user.payday}` : "Needed for safe to spend", "Set", () => setModal("payday")],
                            ["Sign out", "Of this device", "Sign out", () => { clearUser(); navigate("/login"); }]].map(([title, note, action, run]) => (
                            <div key={title} className="flex flex-wrap items-center justify-between gap-3 px-4 py-4 border-b border-[#C9D8E6]">
                                <div><p className="font-semibold">{title}</p><p className="text-sm text-gray-600">{note}</p></div>
                                <button onClick={run} className="press border border-purple-600 text-purple-700 rounded px-4 py-2 text-sm font-semibold cursor-pointer">{action}</button>
                            </div>
                        ))}
                        {EMAIL_CHOICES.map(([field, title, note]) => (
                            <label key={field} className="flex items-center justify-between gap-3 px-4 py-4 border-b last:border-b-0 border-[#C9D8E6] cursor-pointer">
                                <span><span className="block font-semibold">{title}</span>
                                    <span className="block text-sm text-gray-600">{note}</span></span>
                                <input type="checkbox" className="w-5 h-5 accent-[#1D4E89] shrink-0" checked={user?.[field] === true}
                                       onChange={(e) => handleToggleEmail(field, e.target.checked)} disabled={emailsSaving} />
                            </label>
                        ))}
                        <p className="px-4 py-3 text-sm text-gray-600">Not getting an email you turned on? Turn it off and on again.</p>
                    </section>
                </div>
            </div>

            {modal === "payday" && (
                <Modal isOpen title="Payday and savings" onClose={closeModal}>
                    <PaydayForm user={user} onSave={savePayday} />
                </Modal>
            )}

            {/* Modal: Change photo */}
            {modal === "photo" && (
                <Modal isOpen title="Update profile photo" onClose={closeModal}>
                    <form onSubmit={handleSavePhoto} className="space-y-5">
                        <div className="flex justify-center">
                            <ProfilePhotoSelector image={profilePhoto} setImage={setProfilePhoto} currentImageUrl={user?.profileImageUrl} />
                        </div>
                        <div className="flex justify-end gap-2">
                            <button type="button" onClick={closeModal} className="px-4 py-2 text-sm text-gray-600 border border-gray-200 rounded-lg hover:bg-gray-50 cursor-pointer">Cancel</button>
                            <button type="submit" disabled={!profilePhoto || photoLoading} className={`add-btn px-6 flex items-center gap-2 ${!profilePhoto || photoLoading ? "opacity-50 cursor-not-allowed" : ""}`}>
                                {photoLoading ? <><LoaderCircle size={15} className="animate-spin" /> Saving...</> : "Save photo"}
                            </button>
                        </div>
                    </form>
                </Modal>
            )}

            {/* Modal: Update name — single fullName field */}
            {modal === "name" && (
                <Modal isOpen title="Update name" onClose={closeModal}>
                    <form onSubmit={handleSaveName} className="space-y-4">
                        <div>
                            <label className="block text-sm font-medium text-gray-700 mb-1.5">Full name</label>
                            <div className="relative">
                                <User size={15} className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" />
                                <input type="text" value={fullName} onChange={(e) => setFullName(e.target.value)}
                                       className={inputClass} placeholder="e.g., John Doe" />
                            </div>
                        </div>
                        <div className="flex justify-end gap-2 pt-1">
                            <button type="button" onClick={closeModal} className="px-4 py-2 text-sm text-gray-600 border border-gray-200 rounded-lg hover:bg-gray-50 cursor-pointer">Cancel</button>
                            <button type="submit" disabled={nameLoading} className={`add-btn px-6 flex items-center gap-2 ${nameLoading ? "opacity-60 cursor-not-allowed" : ""}`}>
                                {nameLoading ? <><LoaderCircle size={15} className="animate-spin" /> Saving...</> : "Save name"}
                            </button>
                        </div>
                    </form>
                </Modal>
            )}

            {/* Modal: Change password */}
            {modal === "password" && (
                <Modal isOpen title="Change password" onClose={closeModal}>
                    <form onSubmit={handleChangePassword} className="space-y-4">
                        {[
                            { label: "Current password", value: oldPassword, setter: setOldPassword, placeholder: "Your current password" },
                            { label: "New password",     value: newPassword, setter: setNewPassword, placeholder: "Min. 6 characters" },
                            { label: "Confirm new password", value: confirmPassword, setter: setConfirmPassword, placeholder: "Repeat new password" },
                        ].map(({ label, value, setter, placeholder }) => (
                            <div key={label}>
                                <label className="block text-sm font-medium text-gray-700 mb-1.5">{label}</label>
                                <div className="relative">
                                    <Lock size={15} className="absolute left-3 top-1/2 -translate-y-1/2 text-gray-400" />
                                    <input type="password" value={value} onChange={(e) => setter(e.target.value)} className={inputClass} placeholder={placeholder} />
                                </div>
                            </div>
                        ))}
                        <div className="flex justify-end gap-2 pt-1">
                            <button type="button" onClick={closeModal} className="px-4 py-2 text-sm text-gray-600 border border-gray-200 rounded-lg hover:bg-gray-50 cursor-pointer">Cancel</button>
                            <button type="submit" disabled={passwordLoading} className={`add-btn px-6 flex items-center gap-2 ${passwordLoading ? "opacity-60 cursor-not-allowed" : ""}`}>
                                {passwordLoading ? <><LoaderCircle size={15} className="animate-spin" /> Changing...</> : "Change password"}
                            </button>
                        </div>
                    </form>
                </Modal>
            )}
        </Dashboard>
    );
};

export default Profile;