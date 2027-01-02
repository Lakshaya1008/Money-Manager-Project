import AuthCover from "../components/AuthCover.jsx";
import toast from "react-hot-toast";
import {useContext, useState} from "react";
import {Link, useNavigate} from "react-router";
import Input from "../components/Input.jsx";
import {validateEmail} from "../util/validation.js";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {AppContext} from "../context/AppContext.jsx";
import {LoaderCircle} from "lucide-react";
import Turnstile from "../components/Turnstile.jsx";
import {sessionRanOut} from "../util/session.js";

const Login = () => {
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [error, setError] = useState(null);
    const [isLoading, setIsLoading] = useState(false);
    const [needsActivation, setNeedsActivation] = useState(false);
    const [captcha, setCaptcha] = useState("");
    const [attempt, setAttempt] = useState(0); // a new captcha box for every send
    const [ranOut] = useState(sessionRanOut);
    const {login} = useContext(AppContext);
    const navigate = useNavigate();

    const handleSubmit = async (e) => {
        e.preventDefault();
        setIsLoading(true);

        // FormData fallback handles browser autofill not triggering React onChange.
        // Autofill fills the DOM visually but controlled state stays empty.
        const formData = new FormData(e.target);
        const submittedEmail    = email    || formData.get("email")    || "";
        const submittedPassword = password || formData.get("password") || "";

        if (!validateEmail(submittedEmail)) {
            setError("Please enter valid email address");
            setIsLoading(false);
            return;
        }
        if (!submittedPassword.trim()) {
            setError("Please enter your password");
            setIsLoading(false);
            return;
        }
        setError("");
        setEmail(submittedEmail); // the resend button needs it even when the browser autofilled the box

        try {
            // Under the renewal lock: an earlier sign-out still on its way must not end this sign-in's cookie.
            await navigator.locks.request("renew", async () => {
                const response = await axiosConfig.post(API_ENDPOINTS.LOGIN, {
                    email: submittedEmail.toLowerCase().trim(),
                    password: submittedPassword,
                });
                // Backend returns flat object: {token, id, fullName, email, profileImageUrl, ...}
                const {token, ...userData} = response.data;
                if (token) {
                    login(userData, token);
                    navigate("/dashboard");
                }
            });
        } catch (error) {
            // the server does not say whether the account is just not activated yet, so offer the link either way
            setNeedsActivation(error.response?.status === 401);
            setError(error.response?.data?.message || "Something went wrong. Please try again.");
        } finally {
            setIsLoading(false);
        }
    };

    const resendActivation = async () => {
        try {
            const response = await axiosConfig.post(API_ENDPOINTS.RESEND_ACTIVATION, {email: email.toLowerCase().trim()},
                captcha ? {headers: {"X-Captcha-Token": captcha}} : undefined);
            toast.success(response.data.message);
            setNeedsActivation(false);
        } catch (err) {
            toast.error(err.response?.data?.message || "Could not send the link");
        } finally {
            setAttempt((n) => n + 1);
        }
    };

    return (
        <AuthCover>
                        <p className="text-sm text-slate-700 text-center mb-8">
                            Open your passbook
                        </p>

                        {ranOut && (
                            <p role="status" className="text-sm text-center bg-purple-50 p-2 rounded mb-4">
                                Your sign-in has ended. Please sign in again.
                            </p>
                        )}

                        <form onSubmit={handleSubmit} className="space-y-4">
                            <Input
                                name="email"
                                value={email}
                                onChange={(e) => setEmail(e.target.value)}
                                label="Email address"
                                placeholder="name@example.com"
                                type="text"
                                autoComplete="email"
                            />
                            <div>
                                <Input
                                    name="password"
                                    value={password}
                                    onChange={(e) => setPassword(e.target.value)}
                                    label="Password"
                                    placeholder="*********"
                                    type="password"
                                    autoComplete="current-password"
                                />
                                <div className="flex justify-end mt-1">
                                    <Link
                                        to="/forgot-password"
                                        className="text-xs text-purple-700 hover:text-purple-900 hover:underline"
                                    >
                                        Forgot password?
                                    </Link>
                                </div>
                            </div>

                            {error && (
                                <p className="text-red-800 text-sm text-center bg-red-50 p-2 rounded">
                                    {error}
                                </p>
                            )}

                            {needsActivation && <Turnstile key={attempt} onToken={setCaptcha} />}

                            {needsActivation && (
                                <button type="button" onClick={resendActivation} className="w-full text-sm text-purple-700 underline cursor-pointer">
                                    Not activated yet? Send a new activation link
                                </button>
                            )}
                            <button
                                disabled={isLoading}
                                className={`btn-primary w-full py-3 text-lg font-medium flex items-center justify-center gap-2 ${isLoading ? "opacity-60 cursor-not-allowed" : ""}`}
                                type="submit"
                            >
                                {isLoading ? (
                                    <><LoaderCircle className="animate-spin w-5 h-5" /> Signing in...</>
                                ) : "Sign in"}
                            </button>

                            <p className="text-sm text-slate-800 text-center mt-6">
                                Don't have an account?{" "}
                                <Link to="/signup" className="font-medium text-primary underline hover:text-primary-dark">
                                    Sign up
                                </Link>
                            </p>
                        </form>
        </AuthCover>
    );
};

export default Login;