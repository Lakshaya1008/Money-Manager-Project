import {Link} from "react-router";
import AuthCover from "../components/AuthCover.jsx";

const NotFound = () => (
    <AuthCover>
        <div className="text-center space-y-5">
            <p className="text-gray-700">There is no page at this address.</p>
            <Link to="/" className="add-btn inline-block px-6">Back to the app</Link>
        </div>
    </AuthCover>
);

export default NotFound;
