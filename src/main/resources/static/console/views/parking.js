// The lot as it is now: who is where, letting cars in and out.

import { h } from "/app/dom.js";
import { formatDay, formatDuration, formatMoney, formatPlate, formatTime } from "/app/format.js";
import { get, post, put } from "/console/api.js";
import { button, facts, form, openDialog, panel, plate, say, table } from "/console/ui.js";
import { EXIT_RESULT, PRICING, SESSION_STATUS, SPOT_TYPE } from "/console/words.js";

export function parkingView({ lot, isAdmin }) {
  const base = `/lots/${lot.id}`;
  const counts = h("p", { class: "counts" });
  const map = h("div", { class: "map" });
  const checks = h("div", {});
  const inside = h("div", {});
  const history = h("div", {});
  let spots = [];
  let sessions = [];
  let drawn = "";

  const plateField = { label: "Номер", class: "plate-input", placeholder: "CB 1234 AB", maxlength: 12 };
  const entry = form({
    plate: plateField,
    spotType: { label: "Място", options: Object.entries(SPOT_TYPE) }
  }, "Пусни", async values => {
    const session = await post(`${base}/entries`, values);
    say(`${formatPlate(session.plate)} влезе. Мястото е ${session.zone} ${session.spot}.`);
    await refresh();
  });
  const exit = form({ plate: plateField }, "Изведи", async values => {
    const { result } = await post(`${base}/exits`, values);
    say(EXIT_RESULT[result], result === "LEFT");
    await refresh();
  });
  const search = form({ plate: plateField }, "Търси", async values => {
    const found = await get(`/sessions?plate=${encodeURIComponent(values.plate)}`);
    history.replaceChildren(table(["Номер", "Паркинг", "Място", "Влязла", "Излязла", "Сума", "Състояние"],
      found.map(each => [plate(each.plate), each.lot, `${each.zone} ${each.spot}`, moment(each.entryTime),
        each.exitTime && moment(each.exitTime), each.amount != null && formatMoney(each.amount),
        SESSION_STATUS[each.status]]),
      "Няма посещения с този номер."));
  }, { kind: "", keep: true });

  async function refresh() {
    const [details, open, pending] = await Promise.all(
      [get(base), get(`${base}/sessions`), get(`${base}/spot-checks`)]);
    // Rebuilding what has not changed would take away the keyboard focus.
    const now = JSON.stringify([details, open, pending, Math.floor(Date.now() / 60_000)]);
    if (now === drawn) return;
    drawn = now;
    spots = details.zones.flatMap(zone => zone.spots.map(spot => ({ ...spot, zone: zone.name })));
    sessions = open;
    draw(details.zones, pending);
  }

  function draw(zones, pending) {
    const free = spots.filter(spot => spot.state === "FREE" && !spot.reserved).length;
    const taken = spots.filter(spot => spot.state === "OCCUPIED").length;
    counts.replaceChildren(h("b", {}, free), " свободни, ", h("b", {}, taken), " заети от ", h("b", {}, spots.length));
    map.replaceChildren(...zones.map(zone => h("section", {},
      h("h3", {}, zone.name.length < 3 ? `Зона ${zone.name}` : zone.name),
      h("div", { class: "bays" }, zone.spots.map(spot => bay({ ...spot, zone: zone.name }, pending))))));
    if (!spots.length) {
      map.replaceChildren(h("p", { class: "empty" }, "Паркингът още няма места. Добавят се в „Настройки“."));
    }

    checks.replaceChildren(...(pending.length ? [panel("Провери на място",
      h("p", {}, "Тези коли излязоха с неточно прочетен номер. Мястото се освобождава, когато някой види, че е празно."),
      h("ul", { class: "list" }, pending.map(each => h("li", {},
        h("strong", {}, `${each.zone} ${each.spot}`), plate(each.plate),
        button("Мястото е празно", async () => {
          await post(`/sessions/${each.id}/spot-check`);
          say(`${each.zone} ${each.spot} е свободно.`);
          await refresh();
        })))))] : []));

    inside.replaceChildren(table(["Номер", "Място", "Влязла", "Престой", "Дотук", ""],
      sessions.map(each => [plate(each.plate), `${each.zone} ${each.spot}`, moment(each.entryTime),
        formatDuration(each.entryTime, new Date()), each.costSoFar != null && formatMoney(each.costSoFar),
        h("button", { type: "button", onclick: () => showCar(each) }, "Отвори")]),
      "В момента няма коли вътре."));
  }

  function bay(spot, pending) {
    const session = sessions.find(each => each.spotId === spot.id);
    const toCheck = pending.some(each => each.spotId === spot.id);
    const state = toCheck ? "check" : spot.state === "FREE" && spot.reserved ? "reserved" : spot.state.toLowerCase();
    const text = {
      check: "за проверка", reserved: "запазено", free: "свободно", occupied: "заето", out_of_service: "извън употреба"
    }[state];
    return h("button", {
      type: "button", class: `bay ${state}${session?.pricing === "PENALTY" ? " penalty" : ""}`,
      "aria-label": `Място ${spot.code}, ${text}${session ? `, ${formatPlate(session.plate)}` : ""}`,
      onclick: () => session ? showCar(session) : showSpot(spot, text)
    },
    h("span", { class: "code" }, spot.code, spot.type === "EV" && h("i", { title: SPOT_TYPE.EV }, "⚡")),
    session ? h("span", { class: "car" }, formatPlate(session.plate)) : h("span", { class: "state" }, text));
  }

  function showCar(session) {
    const free = spots.filter(spot => spot.state === "FREE");
    const dialog = openDialog(formatPlate(session.plate),
      facts([["Място", `${session.zone} ${session.spot}`], ["Влязла", moment(session.entryTime)],
        ["Престой", formatDuration(session.entryTime, new Date())],
        ["Дотук", session.costSoFar != null ? formatMoney(session.costSoFar) : null],
        ["Цена", PRICING[session.pricing]], ["Състояние", SESSION_STATUS[session.status]]]),
      button("Изведи колата", async () => {
        const { result } = await post(`/sessions/${session.id}/exit`);
        dialog.close();
        say(EXIT_RESULT[result], result === "LEFT");
        await refresh();
      }, "main"),
      free.length > 0 && h("h3", {}, "Колата е на друго място"),
      free.length > 0 && form({
        spotId: {
          label: "Къде е всъщност",
          options: free.map(spot => [spot.id, `${spot.zone} ${spot.code}${spot.reserved ? " (запазено)" : ""}`])
        }
      }, "Премести", async values => {
        const { session: moved, reservationWithoutSpot } = await put(`/sessions/${session.id}/spot`, values);
        dialog.close();
        if (reservationWithoutSpot) {
          say("Записано. Една резервация остана без място и няма с какво да се замени. Виж „Резервации“.", false);
        } else {
          say(`${formatPlate(moved.plate)} се води на ${moved.zone} ${moved.spot}. ${PRICING[moved.pricing]}.`);
        }
        await refresh();
      }, { kind: "" }));
  }

  function showSpot(spot, text) {
    const inService = spot.state === "OUT_OF_SERVICE";
    const change = async () => {
      await put(`/spots/${spot.id}/service`, { inService });
      dialog.close();
      say(inService ? `${spot.zone} ${spot.code} пак се ползва.` : `${spot.zone} ${spot.code} е извън употреба.`);
      await refresh();
    };
    const dialog = openDialog(`${spot.zone} ${spot.code}`,
      facts([["Вид", SPOT_TYPE[spot.type]], ["Състояние", text]]),
      isAdmin && spot.state !== "OCCUPIED"
        && button(inService ? "Върни в употреба" : "Извади от употреба", change));
  }

  return {
    refresh,
    element: h("div", { class: "parking" },
      h("div", { class: "gates" }, h("section", { class: "gate" }, h("h2", {}, "Вход"), entry),
        h("section", { class: "gate" }, h("h2", {}, "Изход"), exit)),
      checks,
      h("section", { class: "asphalt" }, h("div", { class: "head" }, h("h2", {}, lot.name), counts,
        h("a", { href: "#entrance" }, "Екран за входа")), map),
      panel("Колите вътре", inside),
      panel("Посещения на една кола", search, history))
  };
}

const moment = value => `${formatDay(value)}, ${formatTime(value)}`;
