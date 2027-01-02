import Dashboard from "../components/Dashboard.jsx";
import PageTurn from "../components/PageTurn.jsx";
import {useUser} from "../hooks/useUser.jsx";
import {Link} from "react-router";

// The issuer's rubber stamp: the maker's name set around the rupee.
const IssuerStamp = () => (
    <svg viewBox="0 0 200 200" className="w-48 h-48 -rotate-12 text-purple-700" fill="none" stroke="currentColor" role="img"
         aria-label="Stamp: issued by Lakshaya Jain">
        <circle cx="100" cy="100" r="96" strokeWidth="4" />
        <circle cx="100" cy="100" r="62" strokeWidth="2" strokeDasharray="7 5" />
        <path id="stamp-ring" d="M100 22a78 78 0 1 1 -0.1 0" stroke="none" />
        <text fill="currentColor" stroke="none" fontSize="17" fontWeight="800" letterSpacing="2">
            <textPath href="#stamp-ring" textLength="480">ISSUED BY LAKSHAYA JAIN ★ MONEY MANAGER ★</textPath>
        </text>
        <text x="100" y="124" textAnchor="middle" fontSize="70" fontWeight="800" fill="currentColor" stroke="none">₹</text>
    </svg>
);

const About = () => {
    useUser();
    return (
        <Dashboard>
            <div className="py-5 pb-10">
                <h1 className="text-2xl font-semibold mb-4">About</h1>
                <section className="book max-w-2xl">
                    <div className="flex flex-col items-center gap-6 px-4 sm:px-6 py-10 text-center">
                        <h2 className="dot text-2xl uppercase">Issued by Lakshaya Jain</h2>
                        <IssuerStamp />
                        <p className="max-w-sm">Money Manager records what you earn and spend, and keeps the balance like a bank passbook.</p>
                        <a href="https://github.com/Lakshaya1008" target="_blank" rel="noopener noreferrer"
                           className="dot inline-block py-3 text-lg underline text-purple-700">GitHub: Lakshaya1008</a>
                        <p className="flex gap-6">
                            <Link to="/privacy" className="py-2 underline text-purple-700">Privacy</Link>
                            <Link to="/terms" className="py-2 underline text-purple-700">Terms</Link>
                            <Link to="/contact" className="py-2 underline text-purple-700">Contact</Link>
                        </p>
                    </div>
                    <PageTurn page="/about" />
                </section>
            </div>
        </Dashboard>
    );
};

export default About;
