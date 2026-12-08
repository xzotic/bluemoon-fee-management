import React, { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState } from "react";

// Toasts replace the banners that pushed the page down, and the confirm dialog replaces window.confirm.
//   const toast = useToast();     toast.success("Đã lưu") / toast.error(msg)
//   const confirm = useConfirm(); if (!(await confirm("Xóa xe 29A1?"))) return;

const FeedbackContext = createContext(null);
let nextToastId = 1;

const TOAST_ICONS = {
  success: <path d="M20 6 9 17l-5-5" />,
  error: <path d="M12 8v5M12 16.5v.01M10.3 3.9 2.4 17.5A2 2 0 0 0 4.1 20.5h15.8a2 2 0 0 0 1.7-3L13.7 3.9a2 2 0 0 0-3.4 0z" />,
  warning: <path d="M12 8v5M12 16.5v.01M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z" />,
  info: <path d="M12 11v5M12 7.5v.01M12 22a10 10 0 1 0 0-20 10 10 0 0 0 0 20z" />,
};

function ToastIcon({ kind }) {
  return (
    <svg width="18" height="18" viewBox="0 0 24 24" fill="none" stroke="currentColor"
      strokeWidth="2" strokeLinecap="round" strokeLinejoin="round" aria-hidden="true">
      {TOAST_ICONS[kind]}
    </svg>
  );
}

function ConfirmDialog({ dialog, onClose }) {
  const { message = "", cancelLabel = "Hủy" } = dialog;
  const destructive = dialog.danger ?? /^\s*xóa/i.test(message);
  const title = dialog.title || (destructive ? "Xác nhận xóa" : "Xác nhận");
  const confirmLabel = dialog.confirmLabel || (destructive ? "Xóa" : "Đồng ý");
  const cancelRef = useRef(null);
  const confirmRef = useRef(null);

  useEffect(() => {
    const previouslyFocused = document.activeElement;
    // A destructive action starts on "Hủy" so that a stray Enter cannot delete anything.
    (destructive ? cancelRef : confirmRef).current?.focus();
    const onKey = (e) => {
      if (e.key === "Escape") {
        e.preventDefault();
        onClose(false);
      } else if (e.key === "Tab") {
        const order = [cancelRef.current, confirmRef.current];
        const i = order.indexOf(document.activeElement);
        if (i === -1 || (e.shiftKey && i === 0) || (!e.shiftKey && i === order.length - 1)) {
          e.preventDefault();
          order[e.shiftKey ? order.length - 1 : 0].focus();
        }
      }
    };
    document.addEventListener("keydown", onKey);
    return () => {
      document.removeEventListener("keydown", onKey);
      previouslyFocused?.focus?.();
    };
  }, []);

  return (
    <div className="dialog-backdrop" onMouseDown={(e) => e.target === e.currentTarget && onClose(false)}>
      <div className="dialog" role="alertdialog" aria-modal="true" aria-labelledby="dialog-title" aria-describedby="dialog-message">
        <h3 id="dialog-title">{title}</h3>
        <p id="dialog-message">{message}</p>
        <div className="dialog-actions">
          <button ref={cancelRef} className="dialog-btn" onClick={() => onClose(false)}>{cancelLabel}</button>
          <button ref={confirmRef} className={`dialog-btn ${destructive ? "danger" : "primary"}`} onClick={() => onClose(true)}>
            {confirmLabel}
          </button>
        </div>
      </div>
    </div>
  );
}

export function FeedbackProvider({ children }) {
  const [toasts, setToasts] = useState([]);
  const [dialog, setDialog] = useState(null);
  const timers = useRef(new Map());

  const dismiss = useCallback((id) => {
    clearTimeout(timers.current.get(id));
    timers.current.delete(id);
    setToasts((list) => list.filter((t) => t.id !== id));
  }, []);

  const push = useCallback((kind, message) => {
    const id = nextToastId++;
    setToasts((list) => [...list.slice(-3), { id, kind, message: String(message) }]); // at most 4 on screen
    timers.current.set(id, setTimeout(() => dismiss(id), kind === "error" ? 8000 : 4500));
  }, [dismiss]);

  const toast = useMemo(() => ({
    success: (m) => push("success", m),
    error: (m) => push("error", m),
    warning: (m) => push("warning", m),
    info: (m) => push("info", m),
  }), [push]);

  const confirm = useCallback((options) => new Promise((resolve) => {
    const opts = typeof options === "string" ? { message: options } : options;
    setDialog({ ...opts, resolve });
  }), []);

  const closeDialog = (result) => {
    dialog?.resolve(result);
    setDialog(null);
  };

  const value = useMemo(() => ({ toast, confirm }), [toast, confirm]);

  return (
    <FeedbackContext.Provider value={value}>
      {children}
      <div className="toast-region" aria-live="polite">
        {toasts.map((t) => (
          <div key={t.id} className={`toast toast-${t.kind}`} role={t.kind === "error" ? "alert" : "status"}>
            <ToastIcon kind={t.kind} />
            <span className="toast-text">{t.message}</span>
            <button className="toast-close" aria-label="Đóng thông báo" onClick={() => dismiss(t.id)}>×</button>
          </div>
        ))}
      </div>
      {dialog && <ConfirmDialog dialog={dialog} onClose={closeDialog} />}
    </FeedbackContext.Provider>
  );
}

function useFeedback() {
  const ctx = useContext(FeedbackContext);
  if (!ctx) throw new Error("FeedbackProvider is missing: wrap the app in <FeedbackProvider> (see App.jsx)");
  return ctx;
}

export const useToast = () => useFeedback().toast;
export const useConfirm = () => useFeedback().confirm;
