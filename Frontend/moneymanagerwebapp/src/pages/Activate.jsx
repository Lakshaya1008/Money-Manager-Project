import { useState } from "react";
import { Link, useNavigate, useSearchParams } from "react-router";
import axiosConfig from "../util/axiosConfig.jsx";
import { API_ENDPOINTS } from "../util/apiEndpoints.js";
import { CheckCircle, XCircle, LoaderCircle } from "lucide-react";

/**
 * Account activation page.
 * User lands here after clicking the email activation link:
 *   https://your-frontend.com/activate?token=<UUID>
 *
 * The page asks for the password chosen at sign-up, then calls POST /activate.
 */
const Activate = () => {
    const [searchParams] = useSearchParams();
    const navigate = useNavigate();
    const token = searchParams.get("token");

    const [status, setStatus] = useState(token ? "form" : "error"); // form | loading | success | error
    const [message, setMessage] = useState(
        token ? "" : "No activation token found in the URL. Please check your email link.");
    const [password, setPassword] = useState("");
    const [formError, setFormError] = useState("");

    const activate = async (e) => {
        e.preventDefault();
        setStatus("loading");
        try {
            const response = await axiosConfig.post(API_ENDPOINTS.ACTIVATE, { token, password });
            setStatus("success");
            setMessage(response.data?.message || "Account activated successfully!");
        } catch (err) {
            const text = err.response?.data?.message
                || "Activation failed. The link may have already been used or expired.";
            // only a dead link ends here; a wrong password, a sleeping server or a lost connection can be retried
            if (err.response?.status === 404) {
                setMessage(text);
                setStatus("error");
            } else {
                setFormError(err.response ? text : "Could not reach the server. Please try again.");
                setStatus("form");
            }
        }
    };

    return (
        <div className="min-h-screen flex items-center justify-center bg-gradient-to-br from-purple-50 to-indigo-50 px-4">
            <div className="bg-white rounded-2xl shadow-lg p-10 max-w-md w-full text-center">

                {status === "form" && (
                    <form onSubmit={activate} className="space-y-4">
                        <h2 className="text-xl font-semibold text-gray-800">Activate your account</h2>
                        <p className="text-gray-500 text-sm">Enter the password you chose when you signed up.</p>
                        <input
                            type="password"
                            aria-label="Password"
                            autoComplete="current-password"
                            required
                            value={password}
                            onChange={(e) => setPassword(e.target.value)}
                            className="w-full px-4 py-2.5 border border-gray-200 rounded-lg text-sm focus:outline-none focus:ring-2 focus:ring-purple-400"
                        />
                        {formError && <p className="text-red-800 text-sm bg-red-50 p-2 rounded">{formError}</p>}
                        <button type="submit" className="add-btn w-full">Activate</button>
                        <Link to="/forgot-password" className="block text-sm text-purple-900 underline">Forgot password?</Link>
                    </form>
                )}

                {/* Loading */}
                {status === "loading" && (
                    <>
                        <LoaderCircle
                            size={56}
                            className="mx-auto text-purple-500 animate-spin mb-4"
                        />
                        <h2 className="text-xl font-semibold text-gray-700">Activating your account…</h2>
                        <p className="text-gray-400 text-sm mt-2">Please wait a moment.</p>
                    </>
                )}

                {/* Success */}
                {status === "success" && (
                    <>
                        <CheckCircle
                            size={56}
                            className="mx-auto text-green-500 mb-4"
                        />
                        <h2 className="text-xl font-semibold text-gray-800">Account Activated!</h2>
                        <p className="text-gray-500 text-sm mt-2 mb-6">{message}</p>
                        <button
                            onClick={() => navigate("/login")}
                            className="add-btn w-full"
                        >
                            Go to Login
                        </button>
                    </>
                )}

                {/* Error */}
                {status === "error" && (
                    <>
                        <XCircle
                            size={56}
                            className="mx-auto text-red-400 mb-4"
                        />
                        <h2 className="text-xl font-semibold text-gray-800">Activation Failed</h2>
                        <p className="text-gray-500 text-sm mt-2 mb-6">{message}</p>
                        <button
                            onClick={() => navigate("/login")}
                            className="add-btn w-full"
                        >
                            Back to Login
                        </button>
                    </>
                )}
            </div>
        </div>
    );
};

export default Activate;