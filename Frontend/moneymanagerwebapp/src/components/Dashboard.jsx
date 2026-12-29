import Menubar from "./Menubar.jsx";
import {useContext} from "react";
import {AppContext} from "../context/AppContext.jsx";

const Dashboard = ({children}) => {
    const {user} = useContext(AppContext);

    return (
        <div className="min-h-screen lg:grid lg:grid-cols-[232px_minmax(0,1fr)]">
            <Menubar />
            <div className="px-3 sm:px-5 lg:px-8 min-w-0">
                {user && <div className="max-w-[1360px] mx-auto">{children}</div>}
            </div>
        </div>
    );
};

export default Dashboard;
