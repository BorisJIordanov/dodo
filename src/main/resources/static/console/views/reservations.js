// Reservations in force now or later.

import { h } from "/app/dom.js";
import { formatPeriod } from "/app/format.js";
import { get, post } from "/console/api.js";
import { confirmFirst, panel, say, table } from "/console/ui.js";
import { BILLING } from "/console/words.js";

export function reservationsView({ lot, isAdmin }) {
  const list = h("div", {});
  let drawn = "";

  async function refresh() {
    const reservations = await get(`/lots/${lot.id}/reservations`);
    const now = JSON.stringify(reservations);
    if (now === drawn) return;
    drawn = now;
    list.replaceChildren(table(["Място", "За кого", "Кога", "Вид", ""],
      reservations.map(each => [`${each.zone} ${each.spot}`, each.userName, formatPeriod(each.start, each.end),
        each.kind === "PERMANENT" ? `Постоянно, ${BILLING[each.billing].toLowerCase()}` : "Временна",
        each.kind === "PERMANENT" && !isAdmin ? ""
          : h("button", { type: "button", onclick: () => cancel(each) }, "Откажи")]),
      "Няма активни резервации."));
  }

  function cancel(reservation) {
    confirmFirst(`Да откажа ли ${reservation.zone} ${reservation.spot} на ${reservation.userName}?`, "Откажи резервацията",
      async () => {
        await post(`/reservations/${reservation.id}/cancellation`);
        say("Резервацията е отказана.");
        await refresh();
      });
  }

  return {
    refresh,
    element: h("div", {}, h("h1", {}, "Резервации"),
      panel(lot.name, list,
        h("p", {}, h("a", { href: "#signs" }, "Табели за постоянните места"), " за печат, по една на лист."),
        h("p", { class: "note" }, "Нова резервация се прави от ", h("a", { href: "#customers" }, "клиента"), ".")))
  };
}
