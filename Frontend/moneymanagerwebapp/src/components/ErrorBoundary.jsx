import {Component} from "react";
import PropTypes from "prop-types";

// Pages are downloaded when first opened. After a new release the old files are gone,
// so offer a reload instead of leaving a blank screen.
class ErrorBoundary extends Component {
    state = {failed: false};

    static getDerivedStateFromError() {
        return {failed: true};
    }

    render() {
        if (!this.state.failed) return this.props.children;
        return (
            <div className="min-h-screen flex flex-col items-center justify-center gap-4 p-6 text-center">
                <p className="text-gray-700">This page could not load. The app may have been updated.</p>
                <button type="button" className="add-btn" onClick={() => window.location.reload()}>Reload</button>
            </div>
        );
    }
}

ErrorBoundary.propTypes = {children: PropTypes.node};

export default ErrorBoundary;
