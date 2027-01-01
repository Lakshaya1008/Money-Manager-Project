import {useSessionWatch} from "../hooks/useSessionWatch.js";

// Draws nothing. It sits inside the router, which the watch needs to know when the page changes.
const SessionWatch = () => {
    useSessionWatch();
    return null;
};

export default SessionWatch;
