import ErrorBoundary from "./components/ErrorBoundary.jsx";
import {lazy, Suspense} from "react";
import {BrowserRouter, Navigate, Route, Routes} from "react-router";
import {useAppContext} from "./context/AppContext.jsx";
import {Toaster} from "react-hot-toast";

const Login = lazy(() => import("./pages/Login.jsx"));
const Signup = lazy(() => import("./pages/Signup.jsx"));
const Passbook = lazy(() => import("./pages/Passbook.jsx"));
const Profile = lazy(() => import("./pages/Profile.jsx"));
const About = lazy(() => import("./pages/About.jsx"));
const Activate = lazy(() => import("./pages/Activate.jsx"));
const Category = lazy(() => import("./pages/Category.jsx"));
const Filter = lazy(() => import("./pages/Filter.jsx"));
const ForgotPassword = lazy(() => import("./pages/ForgotPassword.jsx"));
const ResetPassword = lazy(() => import("./pages/ResetPassword.jsx"));
const LandingPage = lazy(() => import("./pages/LandingPage.jsx"));
const Unsubscribe = lazy(() => import("./pages/Unsubscribe.jsx"));

// Root: if logged in → dashboard, else → landing page (matches original behaviour)
const Root = () => {
    const {token} = useAppContext();
    return token ? <Navigate to="/dashboard" replace /> : <Navigate to="/home" replace />;
};

const ProtectedRoute = ({children}) => {
    const {token} = useAppContext();
    if (!token) return <Navigate to="/login" replace />;
    return children;
};

const PublicRoute = ({children}) => {
    const {token} = useAppContext();
    if (token) return <Navigate to="/dashboard" replace />;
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
            <ErrorBoundary>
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
            </ErrorBoundary>
        </BrowserRouter>
    );
};

export default App;