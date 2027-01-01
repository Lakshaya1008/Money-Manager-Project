import PropTypes from "prop-types";
import {useLocation} from "react-router";
import ErrorBoundary from "./ErrorBoundary.jsx";

// Tells the error screen which page it is on, so that moving to another one tries again.
const PageErrorBoundary = ({children}) => <ErrorBoundary resetKey={useLocation().pathname}>{children}</ErrorBoundary>;

PageErrorBoundary.propTypes = {children: PropTypes.node};

export default PageErrorBoundary;
