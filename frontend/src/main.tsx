import { createRoot } from "react-dom/client";
import { MotionConfig } from "motion/react";
import { LocaleProvider } from "./i18n/LocaleProvider";
import App from "./app/App";
import "./style.css";

createRoot(document.getElementById("root")!).render(
  <MotionConfig reducedMotion="user">
    <LocaleProvider>
      <App />
    </LocaleProvider>
  </MotionConfig>,
);
