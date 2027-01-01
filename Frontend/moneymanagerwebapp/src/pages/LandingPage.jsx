import {useEffect} from "react";
import Header from "../components/Header.jsx";
import HeroSection from "../components/HeroSection.jsx";
import ProductShowcase from "../components/ProductShowcase.jsx";
import {useSignedIn} from "../hooks/useSignedIn.js";

const LandingPage = () => {
    const signedIn = useSignedIn();

    // Signed in: the passbook's code and entries are fetched now, so that it opens ready.
    useEffect(() => {
        if (!signedIn) return;
        // Only a head start: if it fails, opening the passbook deals with that.
        import("./Passbook.jsx").catch(() => {});
        import("../util/passbookStore.js").then(({readAhead}) => readAhead()).catch(() => {});
    }, [signedIn]);

    return (
        <div className="min-h-screen">
            <Header />
            <main>
                <HeroSection/>
                <ProductShowcase />
            </main>
        </div>
    )
}

export default LandingPage;
