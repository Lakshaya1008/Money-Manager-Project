import {useAppContext} from "../context/AppContext.jsx";
import {sessionEnded} from "../util/session.js";

// For pages anyone can open: true only while there is a sign-in that can still work.
export const useSignedIn = () => {
    const {token} = useAppContext();
    return !!token && !sessionEnded(token);
};
