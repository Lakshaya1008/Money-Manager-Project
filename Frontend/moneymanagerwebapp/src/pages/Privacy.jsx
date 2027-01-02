import AuthCover from "../components/AuthCover.jsx";

const PARTS = [
    ["What is stored", "Your name, email address, categories and the entries you write. Your password is stored only as a one-way hash."],
    ["Bank messages and statements", "A message you paste is read to fill in the form, then thrown away: it is not stored or logged. A statement file stays in your browser; its rows are sent to be compared with your entries and cleared after 30 days."],
    ["Photos", "A profile photo you upload is stored by Cloudinary. Without one, DiceBear draws a picture from your name."],
    ["Email", "Emails are sent through Brevo. The daily reminder and report are sent only if you turn them on, and each has a link to stop them."],
    ["Sign-up check", "The sign-up and password forms use Cloudflare Turnstile to keep bots out."],
    ["Repeated tries", "To slow them down, a scrambled copy of an email or network address is kept for about a day."],
    ["Deleting", "Deleted entries are removed from your account."],
];

const Privacy = () => (
    <AuthCover>
        <dl className="space-y-4">
            {PARTS.map(([term, text]) => (
                <div key={term}>
                    <dt className="font-semibold">{term}</dt>
                    <dd className="text-sm text-gray-700">{text}</dd>
                </div>
            ))}
        </dl>
    </AuthCover>
);

export default Privacy;
