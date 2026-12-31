// Run with: node src/util/saveReport.check.js
import assert from "node:assert/strict";
import {saveReport} from "./saveReport.js";

// stands in for the page: notes what the browser is handed, and whether the link was on the page when clicked
const page = () => {
    const handed = [], on = new Set();
    return {
        handed,
        on,
        body: {appendChild: (el) => on.add(el)},
        createElement: () => {
            const link = {href: "", download: "", click: () => handed.push({name: link.download, href: link.href, onPage: on.has(link)}),
                remove: () => on.delete(link)};
            return link;
        },
    };
};

// the button says it is downloading before the server answers, then names the file
{
    const doc = page(), said = [];
    let answer;
    const running = saveReport(() => new Promise((resolve) => { answer = resolve; }), "income_report.xlsx", (t) => said.push(t), doc);
    assert.deepEqual(said, ["Downloading…"]);
    assert.equal(doc.handed.length, 0);
    answer(new Blob(["x"]));
    await running;
    assert.deepEqual(said, ["Downloading…", "Downloaded income_report.xlsx"]);
    assert.equal(doc.handed[0].name, "income_report.xlsx");
    assert.match(doc.handed[0].href, /^blob:/);
    assert.equal(doc.handed[0].onPage, true);
    assert.equal(doc.on.size, 0); // the link does not stay on the page
}

// a failed download leaves no message behind, and the caller hears why
{
    const doc = page(), said = [];
    await assert.rejects(saveReport(() => Promise.reject(new Error("no server")), "a.xlsx", (t) => said.push(t), doc), /no server/);
    assert.deepEqual(said, ["Downloading…", ""]);
    assert.equal(doc.handed.length, 0);
}

console.log("saveReport check ok");
