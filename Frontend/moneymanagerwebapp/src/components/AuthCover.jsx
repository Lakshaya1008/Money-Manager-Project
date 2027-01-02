import {Link, useLocation} from "react-router";
import Logo from "./Logo.jsx";
import {pagePath} from "../util/pagePath.js";

const POINTS = [
    "Type 250 swiggy and it is written in, with the balance",
    "See spending by category and month by month",
    "Take any statement to Excel, or have it emailed",
];

const TITLES = {
    "/login": "Sign in",
    "/signup": "Create an account",
    "/forgot-password": "Forgot password",
    "/reset-password": "Reset password",
    "/activate": "Activate your account",
    "/unsubscribe": "Reminder and report emails",
    "/privacy": "Privacy",
    "/terms": "Terms",
    "/contact": "Contact",
};

// Sign-in and account pages: the passbook cover on one side, the form on the other.
const AuthCover = ({children}) => {
    const pathname = pagePath(useLocation().pathname);
    const [to, label] = pathname === "/login" ? ["/signup", "Get started"] : ["/login", "Sign in"];

    return (
        <div className="min-h-screen w-full grid grid-rows-[auto_1fr] lg:grid-rows-1 lg:grid-cols-[minmax(0,5fr)_minmax(0,6fr)]">
            <aside className="bg-purple-900 text-white px-5 py-3 lg:p-12 lg:flex lg:flex-col lg:justify-between gap-8">
                <Link to="/home" className="flex items-center gap-3 font-semibold text-lg">
                    <Logo className="h-10 w-10" /> Money Manager
                </Link>
                <div className="hidden lg:block">
                    <Logo className="h-40 w-40 mb-8" />
                    <p className="text-3xl font-semibold leading-tight mb-6">Your money, written down like a bank passbook</p>
                    <ul className="max-w-md">
                        {POINTS.map((p) => <li key={p} className="py-3 border-t border-white/20">{p}</li>)}
                    </ul>
                </div>
                <p className="hidden lg:block text-sm text-white/70">Free to use</p>
            </aside>
            <div className="flex flex-col px-4 py-4">
                <nav className="flex items-center justify-between gap-3">
                    <Link to="/home" className="press border border-purple-600 text-purple-700 rounded font-semibold py-2 px-4">‹ Home</Link>
                    <Link to={to} className="text-purple-700 font-semibold py-2 px-2">{label}</Link>
                </nav>
                <main className="flex-grow flex items-start sm:items-center justify-center py-4">
                    <div className="panel w-full max-w-md">
                        <h1 className="panel-head">{TITLES[pathname] ?? "Page not found"}</h1>
                        <div className="p-6 sm:p-8">{children}</div>
                    </div>
                </main>
                <footer className="flex justify-center gap-6 text-sm">
                    <Link to="/privacy" className="text-purple-700 underline py-2">Privacy</Link>
                    <Link to="/terms" className="text-purple-700 underline py-2">Terms</Link>
                    <Link to="/contact" className="text-purple-700 underline py-2">Contact</Link>
                </footer>
            </div>
        </div>
    );
};

export default AuthCover;
