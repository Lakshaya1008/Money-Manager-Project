import Menubar from "./Menubar.jsx";
import EmailChoice from "./EmailChoice.jsx";
import {useContext, useEffect, useLayoutEffect, useRef} from "react";
import {useLocation} from "react-router";
import {AppContext} from "../context/AppContext.jsx";
import {liftLeaf, turnTo} from "../util/pageTurn.js";
import {readAhead} from "../util/passbookStore.js";

const Dashboard = ({children}) => {
    const {user} = useContext(AppContext);
    const {pathname} = useLocation();
    const pageRef = useRef(null);

    // Each page mounts its own Dashboard: the one leaving hands its leaf to the one arriving.
    useLayoutEffect(() => {
        const page = pageRef.current;
        const finish = turnTo(page, pathname);
        return () => {
            finish?.();
            liftLeaf(page, pathname);
        };
    }, [pathname]);

    // The passbook is read ahead, so that it turns in with its entries.
    useEffect(() => {
        if (user && pathname !== "/dashboard") readAhead();
    }, [user, pathname]);

    return (
        <div className="min-h-screen lg:grid lg:grid-cols-[232px_minmax(0,1fr)]">
            <Menubar />
            <div ref={pageRef} className="px-3 sm:px-5 lg:px-8 min-w-0">
                {user && <div className="max-w-[1360px] mx-auto">{children}</div>}
                {user && user.emailsAsked !== true && <EmailChoice />}
            </div>
        </div>
    );
};

export default Dashboard;
