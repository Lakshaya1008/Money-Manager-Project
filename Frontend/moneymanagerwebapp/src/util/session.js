// Whether a sign-in token is past its date, to renew it ahead of a request that cannot do so itself.
export function sessionEnded(token, now = Date.now()) {
    try {
        const {exp} = JSON.parse(atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
        return !(exp * 1000 > now);
    } catch {
        return true; // not a token the server could accept
    }
}

// Remembers, for this tab, that a sign-in ran out, so that the sign-in page can say why it is there.
const RAN_OUT = "session-ran-out";
const quietly = (action) => {
    try {
        return action(sessionStorage);
    } catch {
        return null; // storage blocked: only the message is lost
    }
};
export const noteSessionRanOut = () => quietly((s) => s.setItem(RAN_OUT, "1"));
export const forgetSessionRanOut = () => quietly((s) => s.removeItem(RAN_OUT));
export const sessionRanOut = () => quietly((s) => s.getItem(RAN_OUT)) === "1";
