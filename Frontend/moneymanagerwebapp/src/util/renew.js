// One renewal at a time, across tabs: each refresh token works only once.
export const renewer = ({storage, locks, post}) => (stale) => locks.request("renew", async () => {
    // another tab renewed it, or signed out
    if (storage.getItem("token") !== stale) return storage.getItem("token");
    const token = await post();
    // signed out while the server was answering: the new token is not kept
    if (storage.getItem("token") !== stale) return storage.getItem("token");
    storage.setItem("token", token);
    return token;
});
