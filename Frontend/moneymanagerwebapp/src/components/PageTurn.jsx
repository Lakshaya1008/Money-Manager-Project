import {Link} from "react-router";
import PropTypes from "prop-types";

// The passbook's pages, in order.
const PAGES = [["/profile", "Account page"], ["/dashboard", "Entries"], ["/about", "Last page"]];

const PageTurn = ({page}) => {
    const at = PAGES.findIndex(([to]) => to === page);
    const [previous, next] = [PAGES[at - 1], PAGES[at + 1]];
    return (
        <nav aria-label="Passbook pages" className="grid grid-cols-[1fr_auto_1fr] items-center gap-2 px-3 border-t border-[#C9D8E6] text-sm">
            <span>{previous && <Link to={previous[0]} className="inline-block py-3 text-purple-700">‹ {previous[1]}</Link>}</span>
            <span className="dot text-[13px] uppercase">Page {at + 1} of {PAGES.length}</span>
            <span className="text-right">{next && <Link to={next[0]} className="inline-block py-3 text-purple-700">{next[1]} ›</Link>}</span>
        </nav>
    );
};

PageTurn.propTypes = {page: PropTypes.string.isRequired};

export default PageTurn;
