import AuthCover from "../components/AuthCover.jsx";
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
        <AuthCover>
<div className="text-center space-y-5">
                {message ? <p className="text-gray-600 text-sm">{message}</p> : (
                    <button type="button" onClick={stop} disabled={busy || !token} className="add-btn w-full">
                        Stop these emails
                    </button>
                )}
                <Link to="/login" className="block text-sm text-purple-700 underline">Back to the app</Link>
</div>
        </AuthCover>
    );
};

export default Unsubscribe;
