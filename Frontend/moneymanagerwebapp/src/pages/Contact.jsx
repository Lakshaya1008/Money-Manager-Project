import AuthCover from "../components/AuthCover.jsx";

const Contact = () => (
    <AuthCover>
        <div className="space-y-4 text-center">
            <p className="text-gray-700">Found a problem, or want to ask something? Open an issue on GitHub.</p>
            <a href="https://github.com/Lakshaya1008/Money-Manager-Project/issues" target="_blank" rel="noopener noreferrer"
               className="add-btn inline-block px-6">Open an issue</a>
        </div>
    </AuthCover>
);

export default Contact;
