// Deletes sent as the passbook is left. Whatever is read next waits for them, so it cannot still show the entry,
// but not for long: a stuck delete must not hold up the rest of the app.
let going = Promise.resolve();

export const deletesSettled = () => going;

export function deleteOnLeave(send, onFail, limit = 10000) {
    const one = send()
        .then((response) => { if (!response.ok) throw new Error(`Delete failed: ${response.status}`); })
        .catch(onFail);
    let timer;
    const waited = Promise.race([one, new Promise((resolve) => { timer = setTimeout(resolve, limit); })])
        .finally(() => clearTimeout(timer));
    going = Promise.all([going, waited]).then(() => {});
}
