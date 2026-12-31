// Whether a sign-in token is past its date. The server has the last word; this only stops the app
// from treating a token that can no longer work as a sign-in.
export function sessionEnded(token, now = Date.now()) {
    try {
        const {exp} = JSON.parse(atob(token.split(".")[1].replace(/-/g, "+").replace(/_/g, "/")));
        return !(exp * 1000 > now);
    } catch {
        return true; // not a token the server could accept
    }
}
