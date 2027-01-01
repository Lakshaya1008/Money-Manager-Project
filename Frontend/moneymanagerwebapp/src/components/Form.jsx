import {useState} from "react";
import PropTypes from "prop-types";

// The parts the small forms of the Accounts and Standing instructions pages share.
export const Field = ({label, children}) => (
    <label className="block mb-3 text-sm font-medium">
        {label}
        <span className="block mt-1 font-normal">{children}</span>
    </label>
);
Field.propTypes = {label: PropTypes.string.isRequired, children: PropTypes.node.isRequired};

export const Save = ({saving}) => (
    <div className="flex justify-end">
        <button type="submit" disabled={saving} className="add-btn px-6 disabled:opacity-60">{saving ? "Saving…" : "Save"}</button>
    </div>
);
Save.propTypes = {saving: PropTypes.bool};

// Runs a form's save once at a time.
// eslint-disable-next-line react-refresh/only-export-components
export const useSubmit = (send) => {
    const [saving, setSaving] = useState(false);
    const submit = async (e) => {
        e.preventDefault();
        if (saving) return;
        setSaving(true);
        await send();
        setSaving(false);
    };
    return [saving, submit];
};
