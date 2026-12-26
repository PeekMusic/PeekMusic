// Shared by all pages: theme, language, entrance animations and the large screenshots.
(function () {
  "use strict";
  var root = document.documentElement;
  var store = {
    get: function (key) { try { return localStorage.getItem(key); } catch (e) { return null; } },
    set: function (key, value) { try { value ? localStorage.setItem(key, value) : localStorage.removeItem(key); } catch (e) { /* private mode */ } }
  };
  var ICONS = {
    system: "M10.85 12.65h2.3L12 9zM20 8.69V6c0-1.1-.9-2-2-2h-2.69l-1.9-1.9c-.78-.78-2.05-.78-2.83 0L8.69 4H6c-1.1 0-2 .9-2 2v2.69l-1.9 1.9c-.78.78-.78 2.05 0 2.83l1.9 1.9V18c0 1.1.9 2 2 2h2.69l1.9 1.9c.78.78 2.05.78 2.83 0l1.9-1.9H18c1.1 0 2-.9 2-2v-2.69l1.9-1.9c.78-.78.78-2.05 0-2.83zm-5.91 6.71L13.6 14h-3.2l-.49 1.4c-.13.36-.46.6-.84.6-.62 0-1.05-.61-.84-1.19l2.44-6.86c.2-.57.73-.95 1.33-.95s1.13.38 1.34.94l2.44 6.86c.21.58-.22 1.19-.84 1.19-.39.01-.72-.23-.85-.59",
    light: "M12 7c-2.76 0-5 2.24-5 5s2.24 5 5 5 5-2.24 5-5-2.24-5-5-5M2 13h2c.55 0 1-.45 1-1s-.45-1-1-1H2c-.55 0-1 .45-1 1s.45 1 1 1m18 0h2c.55 0 1-.45 1-1s-.45-1-1-1h-2c-.55 0-1 .45-1 1s.45 1 1 1M11 2v2c0 .55.45 1 1 1s1-.45 1-1V2c0-.55-.45-1-1-1s-1 .45-1 1m0 18v2c0 .55.45 1 1 1s1-.45 1-1v-2c0-.55-.45-1-1-1s-1 .45-1 1M5.99 4.58c-.39-.39-1.03-.39-1.41 0-.39.39-.39 1.03 0 1.41l1.06 1.06c.39.39 1.03.39 1.41 0s.39-1.03 0-1.41zm12.37 12.37c-.39-.39-1.03-.39-1.41 0-.39.39-.39 1.03 0 1.41l1.06 1.06c.39.39 1.03.39 1.41 0 .39-.39.39-1.03 0-1.41zm1.06-10.96c.39-.39.39-1.03 0-1.41-.39-.39-1.03-.39-1.41 0l-1.06 1.06c-.39.39-.39 1.03 0 1.41s1.03.39 1.41 0zM7.05 18.36c.39-.39.39-1.03 0-1.41-.39-.39-1.03-.39-1.41 0l-1.06 1.06c-.39.39-.39 1.03 0 1.41s1.03.39 1.41 0z",
    dark: "M11.01 3.05C6.51 3.54 3 7.36 3 12c0 4.97 4.03 9 9 9 4.63 0 8.45-3.5 8.95-8 .09-.79-.78-1.42-1.54-.95-.84.54-1.84.85-2.91.85-2.98 0-5.4-2.42-5.4-5.4 0-1.06.31-2.06.84-2.89.45-.67-.04-1.63-.93-1.56",
    translate: "M12.65 15.67c.14-.36.05-.77-.23-1.05l-2.09-2.06.03-.03c1.74-1.94 2.98-4.17 3.71-6.53h1.94c.54 0 .99-.45.99-.99v-.02c0-.54-.45-.99-.99-.99H10V3c0-.55-.45-1-1-1s-1 .45-1 1v1H1.99c-.54 0-.99.45-.99.99 0 .55.45.99.99.99h10.18C11.5 7.92 10.44 9.75 9 11.35c-.81-.89-1.49-1.86-2.06-2.88-.16-.29-.45-.47-.78-.47-.69 0-1.13.75-.79 1.35.63 1.13 1.4 2.21 2.3 3.21L3.3 16.87c-.4.39-.4 1.03 0 1.42.39.39 1.02.39 1.42 0L9 14l2.02 2.02c.51.51 1.38.32 1.63-.35M17.5 10c-.6 0-1.14.37-1.35.94l-3.67 9.8c-.24.61.22 1.26.87 1.26.39 0 .74-.24.88-.61l.89-2.39h4.75l.9 2.39c.14.36.49.61.88.61.65 0 1.11-.65.88-1.26l-3.67-9.8c-.22-.57-.76-.94-1.36-.94m-1.62 7 1.62-4.33L19.12 17z",
    check: "M9 16.17 5.53 12.7a.996.996 0 0 0-1.41 0c-.39.39-.39 1.02 0 1.41l4.18 4.18c.39.39 1.02.39 1.41 0L20.29 7.71c.39-.39.39-1.02 0-1.41a.996.996 0 0 0-1.41 0z",
    close: "M18.3 5.71a.996.996 0 0 0-1.41 0L12 10.59 7.11 5.7a.996.996 0 0 0-1.41 0c-.39.39-.39 1.02 0 1.41L10.59 12 5.7 16.89c-.39.39-.39 1.02 0 1.41s1.02.39 1.41 0L12 13.41l4.89 4.89c.39.39 1.02.39 1.41 0s.39-1.02 0-1.41L13.41 12l4.89-4.89c.38-.38.38-1.02 0-1.4"
  };
  var icon = function (name) { return '<svg viewBox="0 0 24 24" aria-hidden="true"><path d="' + ICONS[name] + '"/></svg>'; };

  // Texts every page has, and the ones this file adds. Each page brings its own German in #de-texts.
  var UI = {
    en: { theme: { system: "Theme: System", light: "Theme: Light", dark: "Theme: Dark" }, language: "Change language", close: "Close" },
    de: { theme: { system: "Design: System", light: "Design: Hell", dark: "Design: Dunkel" }, language: "Sprache wechseln", close: "Schließen" }
  };
  var de = {
    "c.home": "Startseite",
    "c.download": "Herunterladen",
    "c.fork": 'PeekMusic ist ein Fork von <a href="https://github.com/MetrolistGroup/Metrolist">Metrolist</a>, lizenziert unter GPL-3.0. Keine Verbindung zu YouTube oder Google.',
    "c.privacy": "Datenschutz"
  };
  var pageTexts = document.getElementById("de-texts");
  if (pageTexts) Object.assign(de, JSON.parse(pageTexts.textContent));

  /* Theme: follows the system until the visitor picks one */
  var controls = document.querySelector(".controls");
  var themeButton = document.createElement("button");
  themeButton.type = "button";
  themeButton.className = "round";
  var MODES = ["system", "light", "dark"];
  var mode = MODES.indexOf(store.get("theme")) > 0 ? store.get("theme") : "system";
  function showTheme() {
    if (mode === "system") delete root.dataset.theme; else root.dataset.theme = mode;
    themeButton.innerHTML = icon(mode);
    themeButton.title = UI[lang].theme[mode];
    themeButton.setAttribute("aria-label", UI[lang].theme[mode]);
  }
  themeButton.addEventListener("click", function () {
    mode = MODES[(MODES.indexOf(mode) + 1) % 3];
    store.set("theme", mode === "system" ? null : mode);
    showTheme();
  });

  /* Language: English is in the page, German replaces it */
  var hash = location.hash.slice(1);
  var saved = store.get("lang");
  var lang = hash === "de" || hash === "en" ? hash
    : saved === "de" || saved === "en" ? saved
    : /^de\b/i.test(navigator.language || "") ? "de" : "en";
  var texts = Array.from(document.querySelectorAll("[data-t]"));
  var english = new Map(texts.map(function (element) { return [element, element.innerHTML]; }));
  var picker = document.createElement("div");
  picker.className = "lang";
  picker.innerHTML = '<button type="button" class="pill" aria-haspopup="menu" aria-expanded="false">' + icon("translate") + '<span></span></button>' +
    '<div class="menu" role="menu" hidden>' + [["de", "Deutsch"], ["en", "English"]].map(function (entry) {
      return '<button type="button" role="menuitemradio" lang="' + entry[0] + '" data-lang="' + entry[0] + '">' + entry[1] + icon("check") + "</button>";
    }).join("") + "</div>";
  var pill = picker.querySelector(".pill");
  var menu = picker.querySelector(".menu");
  function showLanguage() {
    root.lang = lang;
    root.dataset.lang = lang;
    texts.forEach(function (element) {
      var german = de[element.dataset.t];
      element.innerHTML = lang === "de" && german !== undefined ? german : english.get(element);
    });
    document.querySelectorAll(".screens figure").forEach(function (figure) {
      figure.querySelector("img").alt = figure.querySelector("figcaption").textContent;
    });
    pill.querySelector("span").textContent = lang.toUpperCase();
    pill.setAttribute("aria-label", UI[lang].language);
    menu.querySelectorAll("button").forEach(function (item) { item.setAttribute("aria-checked", String(item.dataset.lang === lang)); });
    showTheme();
    document.dispatchEvent(new Event("site-language"));
  }
  function toggleMenu(open, focus) {
    menu.hidden = !open;
    pill.setAttribute("aria-expanded", String(open));
    if (focus) (open ? menu.querySelector('[aria-checked="true"]') : pill).focus();
  }
  pill.addEventListener("click", function () { toggleMenu(menu.hidden, true); });
  menu.addEventListener("click", function (event) {
    var item = event.target.closest("button");
    if (!item) return;
    lang = item.dataset.lang;
    store.set("lang", lang);
    toggleMenu(false, true);
    showLanguage();
  });
  picker.addEventListener("keydown", function (event) {
    if (event.key === "Escape" && !menu.hidden) toggleMenu(false, true);
    if ((event.key === "ArrowDown" || event.key === "ArrowUp") && !menu.hidden) {
      event.preventDefault();
      var items = Array.from(menu.children);
      items[(items.indexOf(document.activeElement) + 1) % items.length].focus();
    }
  });
  document.addEventListener("click", function (event) { if (!picker.contains(event.target)) toggleMenu(false); });

  controls.prepend(themeButton, picker);
  showLanguage();

  /* Entrance: everything marked .rise comes in when it is scrolled into view */
  var calm = matchMedia("(prefers-reduced-motion: reduce)").matches;
  if ("IntersectionObserver" in window && !calm) {
    root.classList.add("motion");
    var seen = new IntersectionObserver(function (entries) {
      entries.forEach(function (entry) {
        if (!entry.isIntersecting) return;
        entry.target.classList.add("in");
        seen.unobserve(entry.target);
      });
    }, { rootMargin: "0px 0px -8% 0px" });
    document.querySelectorAll(".rise").forEach(function (element) { seen.observe(element); });
  }

  /* Screenshots open large, the picture glides there and back */
  var screens = document.querySelector(".screens");
  if (!screens || !window.HTMLDialogElement) return;
  var dialog = document.createElement("dialog");
  dialog.className = "lightbox";
  dialog.innerHTML = '<img alt=""><p></p><button type="button" class="round">' + icon("close") + "</button>";
  document.body.append(dialog);
  var large = dialog.querySelector("img");
  var current = null;
  function glide(from, change, to) {
    if (!document.startViewTransition || calm) return change();
    from.style.viewTransitionName = "screen";
    var transition = document.startViewTransition(function () {
      from.style.viewTransitionName = "";
      change();
      to.style.viewTransitionName = "screen";
    });
    var done = function () { to.style.viewTransitionName = ""; };
    transition.finished.then(done, done);
    transition.ready.catch(function () {});
  }
  function close() { glide(large, function () { dialog.close(); }, current); }
  screens.querySelectorAll("figure").forEach(function (figure) {
    var button = document.createElement("button");
    var image = figure.querySelector("img");
    button.type = "button";
    button.className = "shot";
    image.replaceWith(button);
    button.append(image);
    button.addEventListener("click", function () {
      current = image;
      large.src = image.src;
      large.alt = image.alt;
      dialog.querySelector("p").textContent = image.alt;
      dialog.querySelector("button").setAttribute("aria-label", UI[lang].close);
      glide(image, function () { dialog.showModal(); }, large);
    });
  });
  dialog.addEventListener("cancel", function (event) { event.preventDefault(); close(); });
  dialog.addEventListener("click", function (event) { if (event.target !== large) close(); });
})();
