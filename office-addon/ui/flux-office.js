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
  title.textContent = (params.get("fluxTitle") || "Flux Docs").replace(/\s+\(editable copy\)$/i, "");
  const mode = document.createElement("span");
  mode.className = "flux-mode-label";
  mode.textContent = tr("Editing");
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

  // Draw clean, monochrome vector icons on the existing controls, using the
  // host document's dynamic foreground. Never recreate/replace its actions.
  const glyphs = {
    back:"M19 12H5m7-7-7 7 7 7",
    done:"m5 12 4 4L19 6",
    menu:"M4 6h16M4 12h16M4 18h16",
    close:"m6 6 12 12M18 6 6 18",
    undo:"M9 5 4 10l5 5M4 10h10a5 5 0 0 1 0 10h-3",
    redo:"m15 5 5 5-5 5m5-5H10a5 5 0 0 0 0 10h3",
    format:"M3.5 18.5 10 4l6.5 14.5M6 13h8m3.5 7 4-4-2.5-2.5-4 4-.5 3.5z",
    add:"M12 5v14M5 12h14",
    comment:"M20 15a2 2 0 0 1-2 2h-7l-5 4v-4H4a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h14a2 2 0 0 1 2 2z",
    search:"M15.5 15.5 21 21M17 10a7 7 0 1 1-14 0 7 7 0 0 1 14 0z",
    bold:"M6 4h7a4 4 0 0 1 0 8H6m0-8v16h8a4 4 0 1 0 0-8H6",
    italic:"M10 4h8M6 20h8m1-16L9 20",
    underline:"M6 3v9a6 6 0 0 0 12 0V3M4 21h16",
    play:"M9 5l11 7-11 7z",
    slides:"M4 4h16v11H4zM8 21h8m-4-6v6",
    addslide:"M3 4h18v15H3zm9 3v9m-4-4.5h8",
    duplicate:"M7 7h14v14H7zM17 7V3H3v14h4",
    delete:"M5 6h14m-12 0 1 14h8l1-14M9 6V3h6v3m-5 4v6m4-6v6",
    edit:"m4 17 13-13 3 3L7 20H4zm11-11 3 3",
    file:"M6 3h8l4 4v14H6zm8 0v5h4",
    view:"M2 12c3-5 6-7 10-7s7 2 10 7c-3 5-6 7-10 7s-7-2-10-7zm10-3a3 3 0 1 0 0 6 3 3 0 0 0 0-6z",
    track:"M5 3h10l4 4v14H5zM9 8h6m-6 4h2m-2 4h3m4-3v6m-3-3h6",
    accessibility:"M12 3.5a1.5 1.5 0 1 0 0 3 1.5 1.5 0 0 0 0-3zM4 9h16M12 8v7m0 0-4 6m4-6 4 6",
    page:"M6 3h12v18H6zM9 7h6m-6 4h6m-6 4h4",
    count:"M4 5h16M4 10h10m-10 5h6m4 1h6m-3-3v6",
    check:"m4 12 5 5L20 6",
    table:"M3 4h18v16H3zm0 5h18m-18 5h18M9 9v11m6-11v11",
    arrow:"m9 5 7 7-7 7",
  };
  const svgNs = "http://www.w3.org/2000/svg";
  function setGlyph(parent, key) {
    if (!parent || !glyphs[key]) return;
    let existing = Array.from(parent.children).find(n => n.classList.contains("flux-icon"));
    if (existing && existing.getAttribute("data-glyph") === key) return;
    if (existing) existing.remove();
    const svg = document.createElementNS(svgNs, "svg");
    svg.setAttribute("class","flux-icon");
    svg.setAttribute("data-glyph",key);
    svg.setAttribute("viewBox","0 0 24 24");
    svg.setAttribute("fill","none");
    svg.setAttribute("stroke","currentColor");
    svg.setAttribute("stroke-width","2");
    svg.setAttribute("stroke-linecap","round");
    svg.setAttribute("stroke-linejoin","round");
    svg.setAttribute("aria-hidden","true");
    const path = document.createElementNS(svgNs,"path");
    path.setAttribute("d",glyphs[key]); svg.append(path); parent.append(svg);
  }
  const hamburger = document.getElementById("toolbar-hamburger");
  const menuButton = document.getElementById("main-menu-btn");
  const wizard = document.getElementById("mobile-wizard");
  if (wizard) wizard.setAttribute("data-flux-menu-title", tr("Editor tools"));
  const syncChrome = () => {
    const editing=back.classList.contains("editmode-on");
    setGlyph(back, editing?"done":"back");
    setGlyph(document.getElementById("mobile-edit-button-image"),"edit");
    if (hamburger && menuButton) {
      const opened=hamburger.classList.contains("menuwizard-opened");
      setGlyph(menuButton,opened?"close":"menu");
      menuButton.setAttribute("aria-label",tr(opened?"Close menu":"Menu"));
    }
  };
  syncChrome();
  new MutationObserver(syncChrome).observe(back,{attributes:true,attributeFilter:["class"]});
  if (hamburger) new MutationObserver(syncChrome).observe(hamburger,{attributes:true,attributeFilter:["class"]});
  const toolbarIcons = {
    undo:["undo","Undo"],redo:["redo","Redo"],mobile_wizard:["format","Format"],
    insertion_mobile_wizard:["add","Insert"],comment_wizard:["comment","Comments"],
    showsearchbar:["search","Search"],bold:["bold","Bold"],italic:["italic","Italic"],
    underline:["underline","Underline"],fullscreen:["play","Start presentation"],
    "fullscreen-presentation-toolbar-mobile":["play","Start presentation"],
    insertpage:["addslide","New slide"],duplicatepage:["duplicate","Duplicate slide"],
    deletepage:["delete","Delete slide"],acceptformula:["check","Accept"],
    cancelformula:["close","Cancel"]
  };
  function decorateToolbar(rootNode) {
    if (!rootNode) return;
    for (const [id,[glyph,label]] of Object.entries(toolbarIcons)) {
      const item = rootNode.querySelector("#"+CSS.escape(id));
      if (!item) continue;
      const button = item.matches("button") ? item : item.querySelector("button") || item;
      // Keep visible state indicators, handlers and action IDs; only swap a
      // simple command's image. Never modify color picker samples or canvases.
      const source = button.querySelector("img:not(.flux-icon), .w2ui-icon");
      if (!source) continue;
      source.classList.add("flux-original-icon");
      setGlyph(button,glyph);
      if (!button.hasAttribute("aria-label")) button.setAttribute("aria-label",tr(label));
    }
  }
  const menuIcon = (img) => {
    const name = (img.getAttribute("src")||"").toLowerCase();
    const id = (img.closest(".ui-header")?.id||"").toLowerCase();
    const hint = name+" "+id;
    if (/trackchanges|trackchange|redline/.test(hint)) return "track";
    if (/search|find/.test(hint)) return "search";
    if (/screenread|accessibility/.test(hint)) return "accessibility";
    if (/wordcount|word_count/.test(hint)) return "count";
    if (/watermark|pageformat|pagesetup|paperformat/.test(hint)) return "page";
    if (/view|show/.test(hint)) return "view";
    if (/edit/.test(hint)) return "edit";
    if (/file|document/.test(hint)) return "file";
    if (/insert|newpage/.test(hint)) return "add";
    if (/save/.test(hint)) return "done";
    return null;
  };
  function decorateMenus() {
    if (!wizard) return;
    for (const img of wizard.querySelectorAll("img.menu-entry-icon, .menu-entry-icon > img")) {
      const key=menuIcon(img); if (!key) continue;
      const parent=img.parentElement;
      if (!parent) continue;
      img.classList.add("flux-original-icon");
      setGlyph(parent,key);
      const svg=Array.from(parent.children).find(n=>n.classList.contains("flux-icon"));
      if (svg && svg.nextSibling !== img) parent.insertBefore(svg,img);
    }
  }
  // Coalesce rebuilt toolbar/menu DOM work into one frame; avoid watching
  // document tiles or editable content, and preserve upstream event handlers.
  let pending=false;
  const queueChrome=() => {
    if (pending) return;
    pending=true;
    requestAnimationFrame(()=>{
      pending=false;
      decorateToolbar(document.getElementById("toolbar-up"));
      decorateToolbar(document.getElementById("toolbar-down"));
      decorateMenus();
    });
  };
  for (const id of ["toolbar-up","toolbar-down","mobile-wizard-content"]) {
    const element=document.getElementById(id);
    if (element) new MutationObserver(queueChrome).observe(element,{childList:true,subtree:true});
  }
  queueChrome();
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
