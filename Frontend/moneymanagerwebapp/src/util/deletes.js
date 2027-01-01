// Deletes made in this app. No page shows the entry again unless the server refuses, however slow it is to answer.
// Whatever is read next waits for the delete, though not for long: a stuck delete must not hold up the app.
let hidden = new Set(); // keys like "expense-3"; a new set on every change, so pages redraw
const listeners = new Set();
let going = Promise.resolve();

export const hiddenKeys = () => hidden;

export const watchHidden = (listener) => {
    listeners.add(listener);
    return () => listeners.delete(listener);
};

const change = (edit) => {
    hidden = new Set(hidden);
    edit(hidden);
    listeners.forEach((listener) => listener());
};

export const hide = (key) => change((keys) => keys.add(key)); // while it can still be undone
export const unhide = (key) => change((keys) => keys.delete(key));

export const deletesSettled = () => going;

// send() answers like fetch, or like axios, which rejects when the server refuses.
export function sendDelete(key, send, onFail, limit = 10000) {
    hide(key);
    const one = send()
        .then((response) => {
            if (response?.ok === false) throw new Error(`Delete failed: ${response.status}`);
            change(() => {}); // however late: what the server worked out before this answer is asked again
        })
        .catch((error) => { unhide(key); onFail(error); });
    let timer;
    const waited = Promise.race([one, new Promise((resolve) => { timer = setTimeout(resolve, limit); })])
        .finally(() => clearTimeout(timer));
    going = Promise.all([going, waited]).then(() => {});
    return one;
}
