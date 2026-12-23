import logo from "./logo.png";
import login_bg from "./login-bg.webp";
import landing from "./landing.png";
import {Coins, FunnelPlus, LayoutDashboard, List, User, Wallet} from "lucide-react";

export const assets = {
    logo,
    login_bg,
    landing,
};

export const SIDE_BAR_DATA = [
    {
        id: "01",
        label: "Dashboard",
        icon: LayoutDashboard,
        path: "/dashboard",
    },
    {
        id: "02",
        label: "Category",
        icon: List,
        path: "/category",
    },
    {
        id: "03",
        label: "Income",
        icon: Wallet,
        path: "/income",
    },
    {
        id: "04",
        label: "Expense",
        icon: Coins,
        path: "/expense",
    },
    {
        id: "05",
        label: "Filters",
        icon: FunnelPlus,
        path: "/filter",
    },
    // Fix: Profile was only reachable via the Menubar dropdown — many users never find it.
    // Adding it to the sidebar makes Change Password and Update Photo discoverable.
    {
        id: "06",
        label: "Profile",
        icon: User,
        path: "/profile",
    },
];