// Round rubber stamp with a rupee sign. Takes the text colour.
const Logo = ({className = "h-9 w-9"}) => (
    <svg viewBox="0 0 48 48" className={`${className} -rotate-12 shrink-0`} fill="none" stroke="currentColor" aria-hidden="true">
        <circle cx="24" cy="24" r="22" strokeWidth="2.5" />
        <circle cx="24" cy="24" r="17" strokeWidth="1.5" strokeDasharray="3 2.5" />
        <text x="24" y="32" textAnchor="middle" fontSize="23" fontWeight="800" fill="currentColor" stroke="none">₹</text>
    </svg>
);

export default Logo;
