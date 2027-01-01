import {useContext, useEffect, useState} from "react";
import {NavLink, useNavigate} from "react-router";
import {BookOpen, FileSpreadsheet, LogOut, Menu, Repeat, Stamp, Tags, User, Wallet} from "lucide-react";
import Logo from "./Logo.jsx";
import {AppContext} from "../context/AppContext.jsx";

// In passbook order: the account page first, the issuer's page last.
const LINKS = [["/profile", "Profile", User], ["/dashboard", "Passbook", BookOpen], ["/accounts", "Accounts", Wallet],
    ["/recurring", "Standing instructions", Repeat],
    ["/category", "Categories", Tags],
    ["/filter", "Statements", FileSpreadsheet], ["/about", "About", Stamp]];

// A top bar with a menu button on small screens, a sidebar on wide ones.
const Menubar = () => {
    const {user, clearUser} = useContext(AppContext);
    const navigate = useNavigate();
    const [showNav, setShowNav] = useState(false);
    const [imgError, setImgError] = useState(false);

    useEffect(() => { setImgError(false); }, [user?.profileImageUrl]);

    const handleLogout = () => {
        clearUser();
        navigate("/login");
    };

    return (
        <header className="relative z-40 bg-purple-900 text-white lg:sticky lg:top-0 lg:h-screen lg:flex lg:flex-col">
            <div className="flex items-center justify-between gap-3 px-3 sm:px-5 py-2 lg:px-4 lg:py-5">
                <NavLink to="/dashboard" className="flex items-center gap-2 text-lg font-semibold">
                    <Logo />
                    <span>Money Manager</span>
                </NavLink>
                <button onClick={() => setShowNav((v) => !v)} aria-label="Open navigation" aria-expanded={showNav}
                        className="lg:hidden p-2.5 cursor-pointer">
                    <Menu size={22} />
                </button>
            </div>
            <div className={`${showNav ? "pop flex" : "hidden"} absolute left-0 top-full w-full flex-col bg-purple-900
                             lg:static lg:flex lg:flex-1`}>
                <nav className="flex flex-col lg:gap-1 lg:px-2">
                    {LINKS.map(([to, label, Icon]) => (
                        <NavLink key={to} to={to} onClick={() => setShowNav(false)}
                                 className={({isActive}) => `flex items-center gap-3 px-4 py-3 lg:py-2 lg:px-3 rounded ${isActive ? "bg-white/15 font-semibold" : "hover:bg-white/10"}`}>
                            <Icon size={18} strokeWidth={1.5} />
                            {label}
                        </NavLink>
                    ))}
                </nav>
                <div className="lg:mt-auto border-t border-white/15 p-4">
                    <div className="flex items-center gap-3 mb-3">
                        <div className="w-9 h-9 rounded-full overflow-hidden bg-white/15 flex items-center justify-center shrink-0">
                            {user?.profileImageUrl && !imgError
                                ? <img src={user.profileImageUrl} alt="" className="w-full h-full object-cover" onError={() => setImgError(true)} />
                                : <User size={18} />}
                        </div>
                        <div className="min-w-0 text-sm">
                            <p className="dot uppercase truncate">{user?.fullName || "User"}</p>
                            <p className="truncate text-white/70">{user?.email}</p>
                        </div>
                    </div>
                    <button onClick={handleLogout} className="flex items-center gap-2 text-sm py-2 cursor-pointer hover:underline">
                        <LogOut size={16} strokeWidth={1.5} /> Sign out
                    </button>
                </div>
            </div>
        </header>
    );
};

export default Menubar;
