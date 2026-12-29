import AuthCover from "../components/AuthCover.jsx";
import {useState} from "react";
import {Link} from "react-router";
import Input from "../components/Input.jsx";
import {validateEmail} from "../util/validation.js";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {LoaderCircle, MailCheck} from "lucide-react";
import Turnstile from "../components/Turnstile.jsx";

const ForgotPassword = () => {
    const [email, setEmail] = useState("");
    const [error, setError] = useState("");
    const [submitted, setSubmitted] = useState(false);
    const [isLoading, setIsLoading] = useState(false);
    const [captcha, setCaptcha] = useState("");
    const [attempt, setAttempt] = useState(0); // a new captcha box for every send

    const handleSubmit = async (e) => {
        e.preventDefault();
        if (!validateEmail(email)) {
            setError("Please enter a valid email address");
            return;
        }
        setError("");
        setIsLoading(true);
        try {
            await axiosConfig.post(API_ENDPOINTS.FORGOT_PASSWORD, {
                email: email.toLowerCase().trim()
            }, captcha ? { headers: { "X-Captcha-Token": captcha } } : undefined);
            setSubmitted(true);
        } catch (err) {
            // A refused form (400, 429) says nothing about the email. Anything else still shows success.
            if (err.response?.status === 400 || err.response?.status === 429) {
                setError(err.response.data?.message || "Please try again.");
            } else {
                setSubmitted(true);
            }
        } finally {
            setAttempt((n) => n + 1);
            setIsLoading(false);
        }
    };

    return (
        <AuthCover>

                        {submitted ? (
                            /* ── Success state ── */
                            <div className="flex flex-col items-center text-center gap-4">
                                <div className="w-16 h-16 rounded-full bg-green-50 flex items-center justify-center">
                                    <MailCheck size={32} className="text-green-600" />
                                </div>
                                <h3 className="text-2xl font-semibold text-gray-800">Check your email</h3>
                                <p className="text-sm text-slate-600">
                                    If an account with <span className="font-medium">{email}</span> exists,
                                    we've sent a password reset link. Check your inbox (and spam folder).
                                </p>
                                <p className="text-xs text-gray-400">The link expires in 1 hour.</p>
                                <Link
                                    to="/login"
                                    className="mt-2 text-sm font-medium text-purple-700 hover:underline"
                                >
                                    Back to sign in
                                </Link>
                            </div>
                        ) : (
                            /* ── Form state ── */
                            <>
                                <p className="text-sm text-slate-700 text-center mb-8">
                                    Enter your email and we'll send you a reset link
                                </p>

                                <form onSubmit={handleSubmit} className="space-y-4">
                                    <Input
                                        value={email}
                                        onChange={(e) => setEmail(e.target.value)}
                                        label="Email address"
                                        placeholder="name@example.com"
                                        type="text"
                                    />

                                    {error && (
                                        <p className="text-red-800 text-sm text-center bg-red-50 p-2 rounded">
                                            {error}
                                        </p>
                                    )}

                                    <Turnstile key={attempt} onToken={setCaptcha} />

                                    <button
                                        disabled={isLoading}
                                        type="submit"
                                        className={`btn-primary w-full py-3 text-lg font-medium flex items-center justify-center gap-2 ${isLoading ? "opacity-60 cursor-not-allowed" : ""}`}
                                    >
                                        {isLoading ? (
                                            <><LoaderCircle className="animate-spin w-5 h-5" /> Sending...</>
                                        ) : "Send reset link"}
                                    </button>

                                    <p className="text-sm text-slate-800 text-center">
                                        Remembered it?{" "}
                                        <Link to="/login" className="font-medium text-purple-900 underline">
                                            Back to sign in
                                        </Link>
                                    </p>
                                </form>
                            </>
                        )}
        </AuthCover>
    );
};

export default ForgotPassword;