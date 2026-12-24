// Arranging the map of a lot: where each spot is and where the entrance is.

import { h } from "/app/dom.js";
import { lotMap, showSpot, sizeOf } from "/app/map.js";
import { get, put } from "/console/api.js";
import { button, confirmFirst, panel, say } from "/console/ui.js";

const MOST = { rows: 60, columns: 40 };
const ENTRANCE = "entrance";

export function mapView({ lot }) {
  const area = h("div", { class: "arrange" });
  const help = h("p", { role: "status" });
  let map = null;
  /** How many cells to offer. A little more than what is in use. */
  let size = null;
  /** The id of the spot that the next click puts somewhere, or ENTRANCE. */
  let picked = null;
  let changed = false;

  function open(loaded) {
    map = loaded;
    changed = false;
    if (!map.arranged) {
      // The scheme is a start. It moves down a row, so that the entrance has a place of its own.
      map.spots.forEach(spot => { if (spot.row !== null && spot.row + 1 < MOST.rows) spot.row++; });
      map.entrance = { row: 0, column: 0 };
    }
    const used = sizeOf(map);
    size = { rows: grow(used.rows, 1, "rows"), columns: grow(used.columns, 1, "columns") };
    picked = map.spots.find(spot => spot.row === null)?.id ?? null;
    draw();
  }

  function draw() {
    const scrolled = area.querySelector(".lot-scroll")?.scrollLeft ?? 0;
    const spot = map.spots.find(each => each.id === picked);
    help.textContent = picked === ENTRANCE ? "Натисни празна клетка, за да преместиш входа там."
      : spot ? `Натисни празна клетка за място ${spot.code}, зона ${spot.zone}.`
        : "Натисни място или входа, а после празната клетка, на която се намира.";
    const view = lotMap(map, {
      stateOf: () => "FREE",
      cellOf: (each, { label, content }) => h("button", {
        type: "button", class: `lot-spot free ${each.id === picked ? "picked" : ""}`, "aria-label": label,
        "aria-pressed": String(each.id === picked), title: `Зона ${each.zone}`, onclick: () => pick(each.id)
      }, content),
      empty: (row, column) => h("button", {
        type: "button", class: "cell", "aria-label": `Празна клетка, ред ${row + 1}, колона ${column + 1}`,
        onclick: () => place(row, column)
      }),
      size
    });
    const entrance = view.querySelector(".lot-entrance");
    entrance.replaceWith(entranceButton(entrance.style.gridArea));
    area.replaceChildren(
      h("div", { class: "row" },
        h("button", { type: "button", onclick: () => widen("columns") }, "Още колони"),
        h("button", { type: "button", onclick: () => widen("rows") }, "Още редове"),
        spot?.row != null && h("button", { type: "button", onclick: takeOff }, `Махни ${spot.code} от картата`)),
      view,
      h("div", { class: "row" }, button("Запази картата", save, "main"),
        map.arranged || changed ? h("button", { type: "button", onclick: startOver }, "Подреди по зони") : null));
    view.querySelector(".lot-scroll").scrollLeft = scrolled;
    if (spot && !scrolled) showSpot(view, ".picked");
  }

  function entranceButton(position) {
    const element = h("button", {
      type: "button", class: `lot-entrance ${picked === ENTRANCE ? "picked" : ""}`,
      "aria-pressed": String(picked === ENTRANCE), onclick: () => pick(ENTRANCE)
    }, "Вход");
    element.style.gridArea = position;
    return element;
  }

  function pick(what) {
    picked = picked === what ? null : what;
    draw();
  }

  function place(row, column) {
    if (!picked) return;
    if (picked === ENTRANCE) {
      map.entrance = { row, column };
      picked = null;
    } else {
      const spot = map.spots.find(each => each.id === picked);
      const isNew = spot.row === null;
      Object.assign(spot, { row, column });
      // Spots that are not on the map yet come one after another, so a row of them is a row of clicks.
      picked = isNew ? map.spots.find(each => each.row === null)?.id ?? null : null;
    }
    changed = true;
    draw();
  }

  function takeOff() {
    Object.assign(map.spots.find(each => each.id === picked), { row: null, column: null });
    changed = true;
    draw();
  }

  function widen(direction) {
    size[direction] = grow(size[direction], 2, direction);
    draw();
  }

  function startOver() {
    confirmFirst("Да подредя ли всички места отново по зони?", "Подреди", async () => {
      const zones = Map.groupBy(map.spots, spot => spot.zone);
      let row = 1;
      for (const spots of zones.values()) {
        spots.forEach((spot, index) => {
          const cell = { row: row + Math.floor(index / 6), column: index % 6 };
          Object.assign(spot, cell.row < MOST.rows ? cell : { row: null, column: null });
        });
        row += Math.ceil(spots.length / 6) + 1;
      }
      map.entrance = { row: 0, column: 0 };
      picked = null;
      changed = true;
      size.rows = Math.max(size.rows, grow(sizeOf(map).rows, 1, "rows"));
      size.columns = Math.max(size.columns, 7);
      draw();
    });
  }

  async function save() {
    const spots = map.spots.filter(spot => spot.row !== null).map(({ id, row, column }) => ({ id, row, column }));
    open(await put(`/lots/${lot.id}/map`, { entrance: map.entrance, spots }));
    say("Картата е записана. Шофьорите я виждат в приложението.");
  }

  let loaded = false;
  return {
    async refresh() {
      // Only once, so that nothing takes away what is not saved yet.
      if (loaded) return;
      open(await get(`/lots/${lot.id}/map`));
      loaded = true;
    },
    element: h("div", {}, h("h1", {}, "Карта"),
      panel(lot.name,
        h("p", {}, "Подреди местата така, както са на паркинга, гледан отгоре. Празните клетки са пътят. "
          + "Най-близкото до входа място се дава първо."),
        help, area))
  };
}

const grow = (count, more, direction) => Math.min(count + more, MOST[direction]);
