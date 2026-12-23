import {useEffect, useId, useRef} from "react";
import {X} from "lucide-react";

const Modal = ({ isOpen, onClose, children, title }) => {
    const titleId = useId();
    const dialogRef = useRef(null);
    const closeRef = useRef(onClose);
    closeRef.current = onClose;

    useEffect(() => {
        if (!isOpen) return undefined;
        const previous = document.activeElement;
        dialogRef.current?.focus();
        const onKey = (e) => {
            if (e.key === "Escape") closeRef.current();
        };
        document.addEventListener("keydown", onKey);
        return () => {
            document.removeEventListener("keydown", onKey);
            previous?.focus?.();
        };
    }, [isOpen]);

    if (!isOpen) return null;

    return (
        <div
            className="fixed inset-0 z-50 flex justify-center items-center w-full h-full overflow-hidden bg-black/40
      backdrop-blur-sm"
        >
            <div
                ref={dialogRef}
                role="dialog"
                aria-modal="true"
                aria-labelledby={titleId}
                tabIndex={-1}
                className="relative p-4 w-full max-w-2xl max-h-[90vh] overflow-y-auto outline-none">
                {/* Modal header */}
                <div className="relative bg-white rounded-xl shadow-2xl border border-gray-100">
                    {/* Modal content */}
                    <div className="flex items-center justify-between p-5 md:p-6 border-b border-gray-100 rounded-t-xl">
                        <h3 id={titleId} className="text-xl font-semibold text-gray-800">
                            {title}
                        </h3>

                        <button
                            type="button"
                            aria-label="Close"
                            className="text-gray-500 bg-gray-50 hover:bg-gray-100 hover:text-gray-700 rounded-lg text-sm w-9 h-9 flex justify-center items-center transition-colors duration-200 cursor-pointer focus:outline-none focus:ring-2 focus:ring-blue-500 focus:ring-offset-2"
                            onClick={onClose}
                        >
                            <X className="w-4 h-4" />
                        </button>
                    </div>

                    {/*Modal body*/}
                    <div className="p-5 md:p-6 text-gray-700">
                        {children}
                    </div>
                </div>
            </div>
        </div>
    );
};

export default Modal;
