// Signs people in, moves between the screens and keeps what is on them fresh.

import { h } from "/app/dom.js";
import * as api from "/console/api.js";
import { ROLE } from "/console/words.js";
import { attempt, form, openDialog, say } from "/console/ui.js";
import { parkingView } from "/console/views/parking.js";
import { camerasView } from "/console/views/cameras.js";
import { customersView } from "/console/views/customers.js";
import { reservationsView } from "/console/views/reservations.js";
import { correctionsView } from "/console/views/corrections.js";
import { mapView } from "/console/views/map.js";
import { entranceView } from "/console/views/entrance.js";
import { signsView } from "/console/views/signs.js";
import { settingsView } from "/console/views/settings.js";

const REFRESH = 5000;
const LOT = "dodo.console.lot";
const SCREENS = {
  parking: { name: "Паркинг", build: parkingView },
  cameras: { name: "Камери", build: camerasView },
  customers: { name: "Клиенти", build: customersView },
  reservations: { name: "Резервации", build: reservationsView },
  corrections: { name: "Сбъркани изходи", build: correctionsView },
  map: { name: "Карта", build: mapView, admin: true },
  settings: { name: "Настройки", build: settingsView, admin: true },
  // Without the frame around them: one is for a big screen, the other for paper.
  entrance: { name: "Екран за входа", build: entranceView, bare: true },
  signs: { name: "Табели", build: signsView, bare: true }
};

const page = document.getElementById("page");
let me = null;
let lots = [];
/** The screen that is open: { element, refresh }. */
let screen = null;
let refreshing = false;

api.whenSignedOut(() => {
  me = null;
  screen = null;
  document.querySelectorAll("dialog").forEach(dialog => dialog.close());
  showSignIn();
});
window.addEventListener("hashchange", () => me && showScreen());
setInterval(refresh, REFRESH);
document.addEventListener("visibilitychange", refresh);
start();

async function start() {
  if (!api.isSignedIn()) {
    showSignIn();
    return;
  }
  await attempt(null, async () => {
    me = await api.get("/me");
    if (me.role === "DRIVER") {
      api.signOut();
      say("Този екран е за служители. Шофьорите влизат в приложението на /app/.", false);
      return;
    }
    lots = await api.get("/lots");
    showScreen();
  });
}

function showSignIn() {
  const signIn = form({
    email: { label: "Имейл", type: "email", autocomplete: "username" },
    password: { label: "Парола", type: "password", autocomplete: "current-password" }
  }, "Вход", async ({ email, password }) => {
    await api.signIn(email, password);
    await start();
  }, { keep: true });
  page.className = "sign-in";
  page.replaceChildren(h("main", {},
    h("a", { href: "/", class: "mark" }, h("img", { src: "/brand/logo.svg", alt: "", width: 72, height: 72 }), "dodo"),
    h("h1", {}, "Вход за служители"), signIn));
  signIn.inputs.email.focus();
}

function currentName() {
  const name = location.hash.slice(1).split("/")[0];
  const known = Object.hasOwn(SCREENS, name) && (!SCREENS[name].admin || isAdmin());
  return known ? name : "parking";
}

const isAdmin = () => me.role === "ADMIN";

function currentLot() {
  return lots.find(lot => lot.id === localStorage.getItem(LOT)) ?? lots[0];
}

function showScreen() {
  const current = currentName();
  const lot = currentLot();
  const context = { lot, lots, me, isAdmin: isAdmin(), reloadLots, refresh };
  screen = lot || current === "settings" || current === "customers" ? SCREENS[current].build(context) : noLots();

  page.className = "";
  if (SCREENS[current].bare && lot) {
    page.replaceChildren(screen.element);
    refresh();
    return;
  }
  page.replaceChildren(
    h("header", { class: "bar" },
      h("a", { href: "/", class: "mark" }, h("img", { src: "/brand/logo.svg", alt: "", width: 34, height: 34 }), "dodo"),
      lots.length > 0 && h("select", {
        "aria-label": "Паркинг",
        onchange: event => { localStorage.setItem(LOT, event.target.value); showScreen(); }
      }, lots.map(each => h("option", { value: each.id, selected: each === lot }, each.name))),
      h("button", { type: "button", class: "who", onclick: showProfile }, me.name)),
    h("nav", { "aria-label": "Екрани" }, Object.entries(SCREENS)
      .filter(([, { admin, bare }]) => !bare && (!admin || isAdmin()))
      .map(([name, { name: text }]) => h("a", { href: `#${name}`, "aria-current": name === current && "page" }, text))),
    h("main", {}, screen.element));
  page.querySelector("nav [aria-current]").scrollIntoView({ block: "nearest", inline: "center" });
  refresh();
}

function noLots() {
  return {
    element: h("section", { class: "panel" }, h("h2", {}, "Още няма паркинг"),
      h("p", {}, isAdmin() ? h("a", { href: "#settings" }, "Добави първия в „Настройки“.") : "Администраторът го добавя."))
  };
}

async function refresh() {
  const shown = screen;
  if (refreshing || document.hidden || !shown?.refresh) return;
  refreshing = true;
  try {
    await shown.refresh();
    page.classList.remove("stale");
  } catch (error) {
    // An open screen keeps what it shows and says that it is old.
    page.classList.add("stale");
    if (!(error instanceof api.Refused)) console.error(error);
  } finally {
    refreshing = false;
    if (screen !== shown) refresh();
  }
}

async function reloadLots(chosenId) {
  lots = await api.get("/lots");
  if (chosenId) localStorage.setItem(LOT, chosenId);
  showScreen();
}

function showProfile() {
  const dialog = openDialog(me.name,
    h("p", {}, `${ROLE[me.role]}, ${me.email}`),
    h("h3", {}, "Смяна на паролата"),
    form({
      currentPassword: { label: "Сегашна парола", type: "password", autocomplete: "current-password" },
      newPassword: { label: "Нова парола (поне 10 знака)", type: "password", minlength: 10, autocomplete: "new-password" }
    }, "Смени", async values => {
      await api.put("/me/password", values);
      dialog.close();
      say("Паролата е сменена.");
    }, { kind: "" }),
    h("div", { class: "row end" }, h("button", { type: "button", onclick: api.signOut }, "Изход от профила")));
}
