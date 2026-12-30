import {gsap} from "gsap";

// The order of the pages in the book, as in the menu.
const ORDER = ["/profile", "/dashboard", "/category", "/filter", "/about"];
const DEPTH = 2800;
const SHADOW = "0 0 32px rgb(18 50 88 / .35)";

let leaf = null; // a copy of the page being left

// Call while the old page is still on screen. The copy only lasts for this one update.
export function liftLeaf(page, path) {
    const rect = page.getBoundingClientRect();
    const copy = page.cloneNode(true);
    // What floats over the screen is not part of the leaf.
    const floating = page.querySelectorAll(".fixed");
    copy.querySelectorAll(".fixed").forEach((el, i) => {
        if (getComputedStyle(floating[i]).position === "fixed") el.remove();
    });
    copy.querySelectorAll(".print").forEach((el) => el.classList.remove("print"));
    leaf = {copy, rect, path};
    queueMicrotask(() => { leaf = null; }); // signing out leaves no copy behind
}

// Turns from the lifted copy to the page now on screen. Returns a way to finish at once.
export function turnTo(page, path) {
    const left = leaf;
    leaf = null;
    if (!left || left.path === path) return undefined;
    window.scrollTo(0, 0); // a page is turned to its top

    // Only the part of the old page that was on screen.
    const top = Math.max(left.rect.top, 0);
    const sheet = document.createElement("div");
    sheet.className = "leaf";
    sheet.inert = true;
    sheet.setAttribute("aria-hidden", "true");
    Object.assign(sheet.style, {left: `${left.rect.left}px`, top: `${top}px`, width: `${left.rect.width}px`,
        height: `${window.innerHeight - top}px`});
    left.copy.style.marginTop = `${left.rect.top - top}px`;
    sheet.append(left.copy);
    document.body.append(sheet);

    let hidden = [];
    const done = () => {
        sheet.remove();
        gsap.set(page, {clearProps: "all"});
        hidden.forEach((el) => { el.style.visibility = ""; });
    };
    const turn = gsap.timeline({onComplete: done});
    if (window.matchMedia("(prefers-reduced-motion: reduce)").matches) {
        turn.to(sheet, {opacity: 0, duration: .2});
    } else if (ORDER.indexOf(path) > ORDER.indexOf(left.path)) {
        // Forward: the old leaf lifts off the spine and turns over, showing the page under it.
        gsap.set(sheet, {transformPerspective: DEPTH, transformOrigin: "left center"});
        turn.to(sheet, {rotationY: -100, filter: "brightness(.7)", duration: .8, ease: "power2.inOut"})
            .to(sheet, {opacity: 0, duration: .15}, "-=.15");
    } else {
        // Back: the earlier leaf comes down from the spine over the old one.
        // A transformed page would drag the bar fixed to the screen along with it, so that waits until the end.
        hidden = [...page.querySelectorAll(".fixed")].filter((el) => getComputedStyle(el).position === "fixed");
        hidden.forEach((el) => { el.style.visibility = "hidden"; });
        gsap.set(page, {position: "relative", zIndex: 36, minHeight: "100vh", backgroundColor: "#FBFBF7", boxShadow: SHADOW,
            transformPerspective: DEPTH, transformOrigin: `left ${window.innerHeight / 2}px`});
        turn.fromTo(page, {rotationY: -100, filter: "brightness(.7)"},
            {rotationY: 0, filter: "brightness(1)", duration: .8, ease: "power2.inOut"})
            .fromTo(page, {opacity: 0}, {opacity: 1, duration: .15}, 0);
    }
    return () => {
        turn.kill();
        done();
    };
}
