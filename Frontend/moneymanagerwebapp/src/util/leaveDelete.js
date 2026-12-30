// Deletes sent as the passbook is left. Whatever is read next waits for them, so it cannot still show the entry.
let going = Promise.resolve();

export const deletesSettled = () => going;

export function deleteOnLeave(send, onFail) {
    const one = send()
        .then((response) => { if (!response.ok) throw new Error(`Delete failed: ${response.status}`); })
        .catch(onFail);
    going = Promise.all([going, one]).then(() => {});
}
