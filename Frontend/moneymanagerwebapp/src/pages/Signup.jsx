import { useState } from "react";
import { Link, useNavigate } from "react-router";
import { assets } from "../assets/assets.js";
import Input from "../components/Input.jsx";
import { validateEmail } from "../util/validation.js";
import axiosConfig from "../util/axiosConfig.jsx";
import { API_ENDPOINTS } from "../util/apiEndpoints.js";
import toast from "react-hot-toast";
import { LoaderCircle } from "lucide-react";
import ProfilePhotoSelector from "../components/ProfilePhotoSelector.jsx";
import uploadProfileImage from "../util/uploadProfileImage.js";
import Header from "../components/Header.jsx";
import Turnstile from "../components/Turnstile.jsx";

const Signup = () => {
    const [fullName, setFullName] = useState("");
    const [email, setEmail] = useState("");
    const [password, setPassword] = useState("");
    const [error, setError] = useState(null);
    const [isLoading, setIsLoading] = useState(false);
    const [profilePhoto, setProfilePhoto] = useState(null);
    const [captcha, setCaptcha] = useState("");
    const [attempt, setAttempt] = useState(0); // a new captcha box for every send
    const navigate = useNavigate();

    const handleSubmit = async (e) => {
        e.preventDefault();
        setIsLoading(true);

        // Read from FormData as fallback for browser autofill.
        // Autofill fills the DOM visually but may not trigger React's onChange,
        // leaving controlled state empty even though the user sees a filled field.
        const formData = new FormData(e.target);
        const submittedFullName = fullName || formData.get("fullName") || "";
        const submittedEmail = email || formData.get("email") || "";
        const submittedPassword = password || formData.get("password") || "";

        if (!submittedFullName.trim()) {
            setError("Please enter your full name");
            setIsLoading(false);
            return;
        }
        if (!validateEmail(submittedEmail)) {
            setError("Please enter a valid email address");
            setIsLoading(false);
            return;
        }
        if (!submittedPassword.trim()) {
            setError("Please enter your password");
            setIsLoading(false);
            return;
        }
        if (submittedPassword.trim().length < 6) {
            setError("Password must be at least 6 characters");
            setIsLoading(false);
            return;
        }
        setError("");

        let profileImageUrl = "";
        try {
            if (profilePhoto) {
                profileImageUrl = typeof profilePhoto === "string"
                    ? profilePhoto
                    : (await uploadProfileImage(profilePhoto)) || "";
            }

            const response = await axiosConfig.post(API_ENDPOINTS.REGISTER, {
                fullName: submittedFullName.trim(),
                email: submittedEmail.toLowerCase(),
                password: submittedPassword,
                profileImageUrl,
            }, captcha ? { headers: { "X-Captcha-Token": captcha } } : undefined);

            if (response.status === 201) {
                toast.success("Check your email to finish signing up.");
                navigate("/login");
            }
        } catch (err) {
            setError(err.response?.data?.message || err.message || "Failed to create account. Please try again.");
        } finally {
            setAttempt((n) => n + 1);
            setIsLoading(false);
        }
    };

    return (
        <div className="h-screen w-full flex flex-col">
            <Header />
            <div className="flex-grow w-full relative flex items-center justify-center overflow-hidden">
                <img
                    src={assets.login_bg}
                    alt="Background"
                    className="absolute inset-0 w-full h-full object-cover filter blur-sm"
                />
                <div className="relative z-10 w-full max-w-lg px-6">
                    <div className="bg-white bg-opacity-95 backdrop-blur-sm rounded-lg shadow-2xl p-8 max-h-[90vh] overflow-y-auto">
                        <h3 className="text-2xl font-semibold text-black text-center mb-2">
                            Create An Account
                        </h3>
                        <p className="text-sm text-slate-700 text-center mb-6">
                            Start tracking your spendings by joining with us.
                        </p>
                        <form onSubmit={handleSubmit} className="space-y-4">
                            <ProfilePhotoSelector image={profilePhoto} setImage={setProfilePhoto} />

                            <div className="flex flex-col gap-4">
                                <Input
                                    name="fullName"
                                    value={fullName}
                                    onChange={(e) => setFullName(e.target.value)}
                                    label="Full Name"
                                    placeholder="e.g., John Doe"
                                    type="text"
                                    autoComplete="name"
                                />
                                <Input
                                    name="email"
                                    value={email}
                                    onChange={(e) => setEmail(e.target.value)}
                                    label="Email Address"
                                    placeholder="name@example.com"
                                    type="text"
                                    autoComplete="email"
                                />
                                <Input
                                    name="password"
                                    value={password}
                                    onChange={(e) => setPassword(e.target.value)}
                                    label="Password"
                                    placeholder="Min. 6 characters"
                                    type="password"
                                    autoComplete="new-password"
                                />
                            </div>

                            {error && (
                                <p className="text-red-800 text-sm text-center bg-red-50 p-2 rounded">
                                    {error}
                                </p>
                            )}

                            <Turnstile key={attempt} onToken={setCaptcha} />

                            <button
                                disabled={isLoading}
                                className={`btn-primary w-full py-3 text-lg font-medium flex items-center justify-center gap-2 ${isLoading ? "opacity-60 cursor-not-allowed" : ""}`}
                                type="submit"
                            >
                                {isLoading
                                    ? <><LoaderCircle className="animate-spin w-5 h-5" /> Creating Account...</>
                                    : "SIGN UP"}
                            </button>

                            <p className="text-sm text-center text-slate-700 mt-3">
                                Already have an account?{" "}
                                <Link to="/login" className="font-medium text-purple-900 underline hover:text-purple-700">
                                    Login
                                </Link>
                            </p>
                        </form>
                    </div>
                </div>
            </div>
        </div>
    );
};

export default Signup;