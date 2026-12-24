// Paper signs for the spots that always belong to somebody. They do not say to whom.

import { h } from "/app/dom.js";
import { get } from "/console/api.js";

export function signsView({ lot }) {
  const sheets = h("div", {});
  const print = h("button", { type: "button", class: "main", onclick: () => window.print(), disabled: true }, "Печат");
  const about = h("p", {});
  let loaded = false;

  async function refresh() {
    if (loaded) return;
    const now = Date.now();
    const permanent = (await get(`/lots/${lot.id}/reservations`))
      .filter(each => each.kind === "PERMANENT" && (!each.end || new Date(each.end) > now))
      .sort((a, b) => a.zone.localeCompare(b.zone, "bg") || a.spot.localeCompare(b.spot, "bg", { numeric: true }));
    loaded = true;
    print.disabled = permanent.length === 0;
    about.textContent = permanent.length === 0 ? "В този паркинг няма постоянни места."
      : "Листовете са A4. Ламинирай ги и ги закачи пред мястото. Временните резервации се сменят, затова за тях е "
        + "екранът на входа.";
    sheets.replaceChildren(...permanent.map(each => h("section", { class: "sign" },
      h("h2", {}, "ЗАПАЗЕНО"),
      h("p", {}, "Място", h("strong", { class: each.spot.length > 3 ? "long" : null }, each.spot), `Зона ${each.zone}`),
      h("small", {}, "Тук паркира само титулярът. Чужда кола плаща повишена цена. "
        + "Твоето място е на екрана на входа и в приложението dodo."))));
  }

  return {
    refresh,
    element: h("div", { class: "signs" },
      h("header", {}, h("h1", {}, `Табели за ${lot.name}`), about,
        h("div", { class: "row" }, print, h("a", { href: "#reservations" }, "Назад"))),
      sheets)
  };
}
