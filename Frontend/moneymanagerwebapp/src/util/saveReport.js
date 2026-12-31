// Fetches a report and hands it to the browser as `name`. `say` gets what the button should show meanwhile.
export async function saveReport(fetchFile, name, say, doc = document) {
    say("Downloading…");
    try {
        const url = URL.createObjectURL(await fetchFile());
        const link = doc.createElement("a");
        link.href = url;
        link.download = name;
        doc.body.appendChild(link);
        link.click();
        link.remove();
        URL.revokeObjectURL(url);
        say(`Downloaded ${name}`);
    } catch (error) {
        say("");
        throw error;
    }
}
