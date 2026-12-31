import {useState} from "react";
import Logo from "./Logo.jsx";
import {Link} from "react-router";
import {Menu, X} from "lucide-react";
import {useSignedIn} from "../hooks/useSignedIn.js";

const Header = () => {
    const [isMenuOpen, setIsMenuOpen] = useState(false);
    const signedIn = useSignedIn();

    const navLinks = [
        { name: 'Home', to: '/home' }
    ];

    const closeMenu = () => setIsMenuOpen(false);

    return (
        <header className="border-b border-gray-200">
            <div className="container mx-auto px-4">
                <div className="flex items-center justify-between h-20">
                    {/* Logo */}
                    <div className="flex items-center gap-2">
                        <Logo className="h-10 w-10 text-purple-700" />
                        <span className="text-lg font-semibold text-black truncate">Money Manager</span>
                    </div>

                    {/* Desktop Navigation */}
                    <nav className="hidden lg:flex items-center space-x-8">
                        {navLinks.map((link) => (
                            <Link to={link.to} key={link.name} className="text-gray-600 hover:text-purple-600 transition-colors">
                                {link.name}
                            </Link>
                        ))}
                    </nav>

                    {/* Action Buttons & Hamburger Menu */}
                    <div className="flex items-center space-x-4">
                        <div className="hidden sm:flex items-center space-x-4">
                            {!signedIn && <Link to="/login" className="text-gray-600 hover:text-purple-600 transition-colors">
                                Sign in
                            </Link>}
                            <Link
                                to={signedIn ? "/dashboard" : "/signup"}
                                className="bg-purple-600 text-white px-4 py-2 rounded font-semibold hover:bg-purple-700 transition-colors"
                            >
                                {signedIn ? "Open your passbook" : "Get started"}
                            </Link>
                        </div>
                        <button
                            onClick={() => setIsMenuOpen(!isMenuOpen)}
                            className="lg:hidden p-2 rounded-md text-gray-600 hover:bg-gray-100"
                            aria-label="Toggle menu"
                        >
                            {isMenuOpen ? <X className="h-6 w-6" /> : <Menu className="h-6 w-6" />}
                        </button>
                    </div>
                </div>
            </div>

            {/* Mobile Navigation */}
            {/* Fixed: replaced all <a href> with React Router <Link to> so navigation works without full reload */}
            {isMenuOpen && (
                <div className="lg:hidden bg-white border-t border-gray-200">
                    <div className="container mx-auto px-4 py-4">
                        <nav className="flex flex-col space-y-4">
                            {navLinks.map((link) => (
                                <Link key={link.name} to={link.to} onClick={closeMenu} className="text-gray-600 hover:text-purple-600 transition-colors">
                                    {link.name}
                                </Link>
                            ))}
                            <div className="flex flex-col space-y-3 pt-4 border-t border-gray-100">
                                {!signedIn && <Link to="/login" onClick={closeMenu} className="text-gray-600 hover:text-purple-600 transition-colors w-full text-left">
                                    Sign in
                                </Link>}
                                <Link
                                    to={signedIn ? "/dashboard" : "/signup"}
                                    onClick={closeMenu}
                                    className="bg-purple-600 text-white px-4 py-2 rounded font-semibold hover:bg-purple-700 transition-colors text-center"
                                >
                                    {signedIn ? "Open your passbook" : "Get started"}
                                </Link>
                            </div>
                        </nav>
                    </div>
                </div>
            )}
        </header>
    );
};

export default Header;