import {useEffect} from "react";
import Header from "../components/Header.jsx";
import HeroSection from "../components/HeroSection.jsx";
import ProductShowcase from "../components/ProductShowcase.jsx";
import {useAppContext} from "../context/AppContext.jsx";
import {useSignedIn} from "../hooks/useSignedIn.js";

const LandingPage = () => {
    const {token, clearUser} = useAppContext();
    const signedIn = useSignedIn();

    // A sign-in that ran out while the tab was open is dropped, so that Sign in shows the form.
    useEffect(() => {
        if (token && !signedIn) clearUser();
    }, [token, signedIn, clearUser]);

    // Signed in: the passbook's code and entries are fetched now, so that it opens ready.
    useEffect(() => {
        if (!signedIn) return;
        import("./Passbook.jsx");
        import("../util/passbookStore.js").then(({readAhead}) => readAhead());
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
