import {useState} from "react";
import {Link, useSearchParams} from "react-router";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";

// A button, not an automatic call: mail scanners open links and must not unsubscribe anyone.
const Unsubscribe = () => {
    const [searchParams] = useSearchParams();
    const token = searchParams.get("token");
    const [message, setMessage] = useState("");
    const [busy, setBusy] = useState(false);

    const stop = async () => {
        setBusy(true);
        try {
            const response = await axiosConfig.post(API_ENDPOINTS.UNSUBSCRIBE, {token});
            setMessage(response.data.message);
        } catch (error) {
            setMessage(error.response?.data?.message || "Something went wrong. Please try again.");
        } finally {
            setBusy(false);
        }
    };

    return (
        <div className="min-h-screen flex items-center justify-center bg-gray-50 px-4">
            <div className="bg-white rounded-2xl shadow-lg p-10 max-w-md w-full text-center space-y-5">
                <h2 className="text-xl font-semibold text-gray-800">Reminder and report emails</h2>
                {message ? <p className="text-gray-600 text-sm">{message}</p> : (
                    <button type="button" onClick={stop} disabled={busy || !token} className="add-btn w-full">
                        Stop these emails
                    </button>
                )}
                <Link to="/login" className="block text-sm text-purple-700 underline">Back to the app</Link>
            </div>
        </div>
    );
};

export default Unsubscribe;
