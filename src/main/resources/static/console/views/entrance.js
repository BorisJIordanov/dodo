// A big screen next to the barrier. It tells drivers without the app where to park.

import { h, s } from "/app/dom.js";
import { formatPlate } from "/app/format.js";
import { legend, lotMap } from "/app/map.js";
import { get } from "/console/api.js";
import qrcode from "/console/vendor/qrcode.js";

const REFRESH = 2000;
/** How long an arrival stays on the screen, in case the car is slow to move. */
const SHOWN_FOR = 90_000;
const MEANING = {
  MINE: "Твоето място", FREE: "Свободно", OCCUPIED: "Заето", RESERVED: "Запазено, не спирай", OUT_OF_SERVICE: "Затворено"
};

export function entranceView({ lot, refresh: refreshScreen }) {
  const now = h("div", { class: "now", "aria-live": "polite" });
  const footer = h("footer", {});
  const element = h("div", { class: "entrance" },
    h("header", {}, h("h1", {}, lot.name),
      h("div", { class: "row" },
        h("button", { type: "button", onclick: () => document.documentElement.requestFullscreen() }, "На цял екран"),
        h("a", { href: "#parking" }, "Назад"))),
    now, footer);
  let drawn = "";

  // A driver waits in front of it, so it asks more often than the other screens.
  const timer = setInterval(() => element.isConnected ? refreshScreen() : clearInterval(timer), REFRESH);

  async function refresh() {
    const [map, sessions] = await Promise.all([get(`/lots/${lot.id}/map`), get(`/lots/${lot.id}/sessions`)]);
    const arrived = sessions
      .filter(session => Date.now() - new Date(session.entryTime) < SHOWN_FOR)
      .sort((a, b) => new Date(b.entryTime) - new Date(a.entryTime));
    const state = JSON.stringify([map, arrived.map(session => [session.id, session.spotId])]);
    if (state === drawn) return;
    drawn = state;
    draw(map, arrived);
  }

  function draw(map, [latest, ...earlier]) {
    const mine = latest ? [latest.spotId] : [];
    const free = map.spots.filter(spot => spot.state === "FREE").length;
    now.replaceChildren(
      latest ? h("div", { class: "go" },
        h("span", { class: "plate" }, formatPlate(latest.plate)),
        h("p", {}, "Паркирай на място"),
        h("strong", { class: latest.spot.length > 3 ? "long" : null }, latest.spot),
        h("p", {}, `Зона ${latest.zone}`),
        code(latest),
        earlier.length > 0 && h("div", { class: "also" }, earlier.slice(0, 3).map(session =>
          h("span", {}, `${formatPlate(session.plate)}: ${session.zone} ${session.spot}`))))
        : h("div", { class: "go" },
          h("p", {}, free === 1 ? "Свободно място" : "Свободни места"),
          h("strong", {}, free),
          h("p", {}, "Мястото ти ще се появи тук")),
      lotMap(map, { mine }));
    const states = new Set(map.spots.map(spot => mine.includes(spot.id) ? "MINE" : spot.state));
    footer.replaceChildren(legend(states, MEANING));
  }

  return { refresh, element };
}

/** Lets a driver without an account take the spot along on the phone. */
function code(session) {
  // A phone cannot open an address that means "this computer".
  if (["localhost", "127.0.0.1", "[::1]"].includes(location.hostname)) return null;
  const qr = qrcode(0, "M");
  qr.addData(`${location.origin}/app/visit.html#${session.id}`);
  qr.make();
  const count = qr.getModuleCount();
  let dark = "";
  for (let row = 0; row < count; row++) {
    for (let column = 0; column < count; column++) {
      if (qr.isDark(row, column)) dark += `M${column + 4} ${row + 4}h1v1h-1z`;
    }
  }
  const size = count + 8;
  return h("div", { class: "scan" },
    s("svg", { viewBox: `0 0 ${size} ${size}`, role: "img", "aria-label": "QR код", "shape-rendering": "crispEdges" },
      s("path", { d: dark })),
    h("p", {}, "Сканирай, за да видиш мястото и цената на телефона си"));
}
