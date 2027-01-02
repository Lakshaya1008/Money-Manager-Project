import {Link} from "react-router";
import AuthCover from "../components/AuthCover.jsx";

const PARTS = [
    ["What this is", "Money Manager is a free web app, made by Lakshaya Jain, for writing down what you earn and spend."],
    ["Not a bank", "It is not connected to your bank and does not move money. It is not financial advice."],
    ["Your entries", "Balances, charts and reports are worked out from what you type, so check them before you rely on them."],
    ["Your account", "Sign up with your own email address and keep your password to yourself. Do not try to reach anyone else's account or to disrupt the app."],
    ["No promises", "The app is offered as it is. It can be slow to answer after a quiet spell, and it may change, have mistakes or be unavailable. Download your statements to keep your own copy."],
];

const Terms = () => (
    <AuthCover>
        <dl className="space-y-4">
            {PARTS.map(([term, text]) => (
                <div key={term}>
                    <dt className="font-semibold">{term}</dt>
                    <dd className="text-sm text-gray-700">{text}</dd>
                </div>
            ))}
        </dl>
        <p className="text-sm text-gray-700 mt-4">
            What is stored about you is on the <Link to="/privacy" className="text-purple-700 underline">Privacy page</Link>.
        </p>
    </AuthCover>
);

export default Terms;
