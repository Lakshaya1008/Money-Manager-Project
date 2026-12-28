import toast from "react-hot-toast";
import {useContext, useState} from "react";
import {Link, useNavigate} from "react-router";
import {assets} from "../assets/assets.js";
import Input from "../components/Input.jsx";
import {validateEmail} from "../util/validation.js";
import axiosConfig from "../util/axiosConfig.jsx";
import {API_ENDPOINTS} from "../util/apiEndpoints.js";
import {AppContext} from "../context/AppContext.jsx";
import {LoaderCircle} from "lucide-react";
import Header from "../components/Header.jsx";
import Turnstile from "../components/Turnstile.jsx";

const Login = () => {
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [error, setError] = useState(null);
    const [isLoading, setIsLoading] = useState(false);
    const [needsActivation, setNeedsActivation] = useState(false);
    const [captcha, setCaptcha] = useState("");
    const [attempt, setAttempt] = useState(0); // a new captcha box for every send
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
        <div className="h-screen w-full flex flex-col">
            <Header />
            <div className="flex-grow w-full relative flex items-center justify-center overflow-hidden">
                <img src={assets.login_bg} alt="Background"
                     className="absolute inset-0 w-full h-full object-cover filter blur-sm" />

                <div className="relative z-10 w-full max-w-md px-6">
                    <div className="bg-white bg-opacity-95 backdrop-blur-sm rounded-lg shadow-2xl p-8">
                        <h3 className="text-2xl font-semibold text-black text-center mb-2">
                            Welcome Back
                        </h3>
                        <p className="text-sm text-slate-700 text-center mb-8">
                            Please enter your details to login
                        </p>

                        <form onSubmit={handleSubmit} className="space-y-4">
                            <Input
                                name="email"
                                value={email}
                                onChange={(e) => setEmail(e.target.value)}
                                label="Email Address"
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
                                    <><LoaderCircle className="animate-spin w-5 h-5" /> Logging in...</>
                                ) : "LOGIN"}
                            </button>

                            <p className="text-sm text-slate-800 text-center mt-6">
                                Don't have an account?{" "}
                                <Link to="/signup" className="font-medium text-primary underline hover:text-primary-dark">
                                    Signup
                                </Link>
                            </p>
                        </form>
                    </div>
                </div>
            </div>
        </div>
    );
};

export default Login;