/* Flux Docs chrome adapter. Do not alter document contents or send UNO commands. */
(() => {
  "use strict";
  const params = new URLSearchParams(location.search);
  const root = document.documentElement;
  root.setAttribute("data-flux-office", "true");
  const palette = {
    fluxSurface:"--flux-surface",
    fluxContainer:"--flux-container",
    fluxContainerHigh:"--flux-container-high",
    fluxOnSurface:"--flux-on-surface",
    fluxOnMuted:"--flux-on-muted",
    fluxPrimary:"--flux-primary",
    fluxOnPrimary:"--flux-on-primary",
    fluxPrimaryContainer:"--flux-primary-container",
    fluxOnPrimaryContainer:"--flux-on-primary-container",
    fluxOutline:"--flux-outline",
  };
  for (const [param, variable] of Object.entries(palette)) {
    const value = params.get(param);
    if (value && /^[0-9a-fA-F]{6}$/.test(value)) root.style.setProperty(variable, "#" + value);
  }
  const tr = (word) => {try {return typeof window._ === "function" ? window._(word) : word;} catch (_) {return word;}};
  const wrapper = document.getElementById("toolbar-wrapper");
  const back = document.getElementById("toolbar-mobile-back");
  const edit = document.getElementById("mobile-edit-button");
  if (!wrapper || !back || !edit) return;
  const caption = document.createElement("div");
  caption.className = "flux-editor-caption";
  const title = document.createElement("span");
  title.className = "flux-doc-name";
  title.textContent = params.get("fluxTitle") || "Flux Docs";
  const mode = document.createElement("span");
  mode.className = "flux-mode-label";
  mode.textContent = tr("Edit");
  caption.append(title, mode);
  wrapper.insertBefore(caption, wrapper.firstChild);
  const labels = () => {
    const editing = back.classList.contains("editmode-on");
    back.setAttribute("data-flux-label", tr(editing ? "Done" : "Back"));
    back.setAttribute("aria-label", tr(editing ? "Done editing" : "Back"));
    back.setAttribute("role", "button");
    back.setAttribute("tabindex", "0");
    edit.setAttribute("data-flux-label", tr("Edit"));
  };
  labels();
  new MutationObserver(labels).observe(back, {attributes:true,attributeFilter:["class"]});
  back.addEventListener("keydown", (e) => {
    if (e.key === "Enter" || e.key === " ") {e.preventDefault();back.click();}
  });
  // Label the real formula input for accessibility and normal UI navigation.
  const formula = document.getElementById("formulabar");
  const labelFormula = () => {
    const field = document.getElementById("sc_input_window");
    if (field && !field.hasAttribute("aria-label")) {
      field.setAttribute("aria-label", tr("Formula bar"));
      if (!field.hasAttribute("role")) field.setAttribute("role", "textbox");
    }
  };
  if (formula) {
    labelFormula();
    new MutationObserver(labelFormula).observe(formula, {childList:true,subtree:true});
  }
  // The user explicitly clicked Edit in the signed base app. Use the real
  // upstream permission handler once, only after the document is ready.
  // Never keep entering edit mode after the user taps Done.
  if (params.get("fluxDirectEdit") !== "1" || params.get("permission") !== "edit") return;
  const deadline = Date.now() + 30000;
  let attempted = false;
  const timer = setInterval(() => {
    if (Date.now() > deadline || attempted) {clearInterval(timer);return;}
    const map = window.app && window.app.map;
    if (!map || !map._docLayer || map._permission !== "readonly") return;
    const type = document.body.getAttribute("data-docType");
    if (!["text","spreadsheet","presentation"].includes(type)) return;
    if (map.options && map.options.canTryLock) return;
    if ((window.app.localEditorNames || []).length > 0) return;
    const rect = edit.getBoundingClientRect();
    if (!rect.width || !rect.height || getComputedStyle(edit).display === "none") return;
    // Do not auto-enter if upstream detects password/format gates or another modal.
    if (map._docHasPasswordToModify && !map._modifyPasswordProvided) return;
    if (typeof map._shouldStartReadOnly === "function" && map._shouldStartReadOnly()) return;
    if (document.querySelector("dialog[open]:not(#content-keeper)")) return;
    attempted = true;
    clearInterval(timer);
    edit.click();
  }, 120);
})();
