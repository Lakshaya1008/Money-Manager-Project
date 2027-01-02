import {useAppContext} from "../context/AppContext.jsx";

// For pages anyone can open. A sign-in the server no longer renews is dropped by the first request.
export const useSignedIn = () => !!useAppContext().token;
