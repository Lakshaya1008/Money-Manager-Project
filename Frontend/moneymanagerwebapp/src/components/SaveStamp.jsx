import {useLayoutEffect, useRef} from "react";
import {gsap} from "gsap";
import {formatDate, todayInputValue} from "../util/util.js";

// The rubber stamp that lands when an entry is saved, then lifts away.
// Decoration only: the "Saved …" bar says the same thing to screen readers.
const SaveStamp = () => {
    const stamp = useRef(null);

    useLayoutEffect(() => {
        const still = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
        const land = gsap.timeline();
        if (still) {
            land.fromTo(stamp.current, {autoAlpha: 0, rotation: -14}, {autoAlpha: .92, duration: .3});
        } else {
            land.fromTo(stamp.current, {autoAlpha: 0, scale: 2.6, rotation: -4},
                {autoAlpha: 1, scale: .92, rotation: -14, duration: .28, ease: "power3.in"})
                .to(stamp.current, {scale: 1.05, duration: .12})
                .to(stamp.current, {scale: 1, autoAlpha: .92, duration: .12});
        }
        land.to(stamp.current, {autoAlpha: 0, duration: .4}, "+=.8");
        return () => land.kill();
    }, []);

    return (
        <svg ref={stamp} viewBox="0 0 200 200" aria-hidden="true" fill="none" stroke="currentColor"
             className="fixed inset-0 m-auto z-40 w-44 h-44 text-purple-700 pointer-events-none">
            <circle cx="100" cy="100" r="95" strokeWidth="6" />
            <circle cx="100" cy="100" r="80" strokeWidth="2" strokeDasharray="8 6" />
            <g className="dot" fill="currentColor" stroke="none" textAnchor="middle">
                <text x="100" y="64" fontSize="34">₹</text>
                <text x="100" y="112" fontSize="32">ENTERED</text>
                <text x="100" y="146" fontSize="17">{formatDate(todayInputValue()).toUpperCase()}</text>
            </g>
        </svg>
    );
};

export default SaveStamp;
