import PageErrorBoundary from "./components/PageErrorBoundary.jsx";
import SessionWatch from "./components/SessionWatch.jsx";
import {lazy, Suspense} from "react";
import {BrowserRouter, Navigate, Route, Routes} from "react-router";
import {useSignedIn} from "./hooks/useSignedIn.js";
import {loadPage} from "./util/pageLoad.js";
// Part of the app itself: signing out, or a sign-in running out, must not depend on a download.
import Login from "./pages/Login.jsx";
import {Toaster} from "react-hot-toast";

const lazyPage = (load) => lazy(() => loadPage(load));

const Signup = lazyPage(() => import("./pages/Signup.jsx"));
const Passbook = lazyPage(() => import("./pages/Passbook.jsx"));
const Profile = lazyPage(() => import("./pages/Profile.jsx"));
const About = lazyPage(() => import("./pages/About.jsx"));
const Activate = lazyPage(() => import("./pages/Activate.jsx"));
const Category = lazyPage(() => import("./pages/Category.jsx"));
const Filter = lazyPage(() => import("./pages/Filter.jsx"));
const ForgotPassword = lazyPage(() => import("./pages/ForgotPassword.jsx"));
const ResetPassword = lazyPage(() => import("./pages/ResetPassword.jsx"));
const LandingPage = lazyPage(() => import("./pages/LandingPage.jsx"));
const Unsubscribe = lazyPage(() => import("./pages/Unsubscribe.jsx"));

// Root: if logged in → dashboard, else → landing page (matches original behaviour)
const Root = () => {
    const signedIn = useSignedIn();
    return signedIn ? <Navigate to="/dashboard" replace /> : <Navigate to="/home" replace />;
};

const ProtectedRoute = ({children}) => {
    const signedIn = useSignedIn();
    if (!signedIn) return <Navigate to="/login" replace />;
    return children;
};

const PublicRoute = ({children}) => {
    const signedIn = useSignedIn();
    if (signedIn) return <Navigate to="/dashboard" replace />;
    return children;
};

const App = () => {
    return (
        <BrowserRouter>
            <Toaster
                position="top-right"
                toastOptions={{
                    duration: 3000,
                    style: {fontSize: "14px"},
                }}
            />
            <SessionWatch />
            <PageErrorBoundary>
            <Suspense fallback={<div className="p-10 text-center text-gray-400">Loading…</div>}>
            <Routes>
                {/* Root — smart redirect */}
                <Route path="/" element={<Root />} />

                {/* Landing page (public) */}
                <Route path="/home" element={<LandingPage />} />

                {/* Auth pages */}
                <Route
                    path="/login"
                    element={
                        <PublicRoute>
                            <Login />
                        </PublicRoute>
                    }
                />
                <Route
                    path="/signup"
                    element={
                        <PublicRoute>
                            <Signup />
                        </PublicRoute>
                    }
                />

                {/* Email activation & password reset — no auth required */}
                <Route path="/activate" element={<Activate />} />
                <Route path="/forgot-password" element={<ForgotPassword />} />
                <Route path="/reset-password" element={<ResetPassword />} />
                <Route path="/unsubscribe" element={<Unsubscribe />} />

                {/* Protected routes */}
                <Route
                    path="/dashboard"
                    element={
                        <ProtectedRoute>
                            <Passbook />
                        </ProtectedRoute>
                    }
                />
                {/* Old links: both lists now live in the passbook */}
                <Route path="/income" element={<Navigate to="/dashboard" replace />} />
                <Route path="/expense" element={<Navigate to="/dashboard" replace />} />
                <Route
                    path="/category"
                    element={
                        <ProtectedRoute>
                            <Category />
                        </ProtectedRoute>
                    }
                />
                <Route
                    path="/filter"
                    element={
                        <ProtectedRoute>
                            <Filter />
                        </ProtectedRoute>
                    }
                />
                <Route
                    path="/profile"
                    element={
                        <ProtectedRoute>
                            <Profile />
                        </ProtectedRoute>
                    }
                />

                <Route
                    path="/about"
                    element={
                        <ProtectedRoute>
                            <About />
                        </ProtectedRoute>
                    }
                />

                {/* Catch-all */}
                <Route path="*" element={<Navigate to="/dashboard" replace />} />
            </Routes>
            </Suspense>
            </PageErrorBoundary>
        </BrowserRouter>
    );
};

export default App;