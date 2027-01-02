import {Component} from "react";
import PropTypes from "prop-types";

// The last resort, so that an error never leaves a blank screen. A page file removed by a new release
// is handled before this (see util/pageLoad.js).
class ErrorBoundary extends Component {
    state = {failed: false};

    static getDerivedStateFromError() {
        return {failed: true};
    }

    // Going somewhere else, usually with the Back button, leaves the error screen.
    componentDidUpdate(previousProps, previousState) {
        if (this.state.failed && previousState.failed && previousProps.resetKey !== this.props.resetKey) {
            this.setState({failed: false});
        }
    }

    render() {
        if (!this.state.failed) return this.props.children;
        return (
            <div role="alert" className="min-h-screen flex flex-col items-center justify-center gap-4 p-6 text-center">
                <p className="text-gray-700">
                    {navigator.onLine ? "This page could not load." : "You are offline. Check your connection, then reload."}
                </p>
                <button type="button" className="add-btn" onClick={() => window.location.reload()}>Reload</button>
            </div>
        );
    }
}

ErrorBoundary.propTypes = {children: PropTypes.node, resetKey: PropTypes.string};

export default ErrorBoundary;
