// The cameras: what they see, switching them on and choosing where the picture comes from.

import { h } from "/app/dom.js";
import { formatDay, formatTime } from "/app/format.js";
import { get, post, put, upload } from "/console/api.js";
import { button, form, openDialog, optionsOf, panel, plate, say, table } from "/console/ui.js";
import { CAMERA_STATE, DIRECTION, MATCH, SOURCE, translate } from "/console/words.js";

export function camerasView({ lot, isAdmin }) {
  const base = `/lots/${lot.id}`;
  const list = h("div", { class: "cameras" });
  const readings = h("div", {});
  const photoResult = h("p", { role: "status" });
  let drawn = "";

  async function refresh() {
    const [cameras, recognitions] = await Promise.all([get(`${base}/cameras`), get(`${base}/recognitions`)]);
    const now = JSON.stringify([cameras, recognitions]);
    if (now === drawn) return;
    drawn = now;
    list.replaceChildren(...(cameras.length ? cameras.map(card)
      : [h("p", { class: "empty" }, isAdmin ? "Още няма камери. Добави първата." : "Още няма камери. Добавя ги администраторът.")]));
    readings.replaceChildren(table(["Кога", "Прочетено", "Намерена кола", "Съвпадение", "Сигурност"],
      recognitions.map(each => [`${formatDay(each.capturedAt)}, ${formatTime(each.capturedAt)}`, plate(each.plateRead),
        each.plateMatched && plate(each.plateMatched),
        h("span", { class: `chip ${each.match.toLowerCase()}` }, MATCH[each.match]),
        each.confidence != null && `${each.confidence}%`]),
      "Още няма прочетени номера на изхода."));
  }

  function card(camera) {
    const { state, problem, lastPlate, lastResult, lastSeenAt } = camera.status;
    const on = state !== "OFF" && state !== "ENDED";
    return h("article", { class: "panel camera" },
      h("div", { class: "head" }, h("h2", {}, camera.name),
        h("span", { class: `chip ${state.toLowerCase()}` }, CAMERA_STATE[state])),
      h("p", {}, `${DIRECTION[camera.direction]}. ${SOURCE[camera.sourceKind].name}`,
        camera.sourceAddress && h("code", {}, camera.sourceAddress)),
      problem && h("p", { class: "problem" }, translate(problem)),
      lastPlate && h("p", { class: "last" }, plate(lastPlate),
        ` ${translate(lastResult)}, ${formatDay(lastSeenAt)} в ${formatTime(lastSeenAt)}`),
      h("div", { class: "row" },
        button(on ? "Изключи" : "Включи", async () => {
          await put(`/cameras/${camera.id}/power`, { on: !on });
          await refresh();
        }, on ? "" : "main"),
        isAdmin && h("button", { type: "button", onclick: () => changeSource(camera) }, "Смени източника")));
  }

  function changeSource(camera) {
    const dialog = openDialog(`Източник: ${camera.name}`, sourceForm("Смени", async source => {
      await put(`/cameras/${camera.id}/source`, source);
      dialog.close();
      say(`${camera.name}: ${SOURCE[source.kind].name}.`);
      await refresh();
    }, {}, camera));
  }

  function addCamera() {
    const dialog = openDialog("Нова камера", sourceForm("Добави", async (source, { name, direction }) => {
      await post(`${base}/cameras`, { name, direction, source });
      dialog.close();
      say(`${name} е добавена. Включи я, когато е готова.`);
      await refresh();
    }, {
      name: { label: "Име", placeholder: "Вход от улицата" },
      direction: { label: "Къде гледа", options: optionsOf(DIRECTION) }
    }));
  }

  const photo = form({ photo: { label: "Снимка", type: "file", accept: "image/*" } }, "Прочети", async values => {
    photoResult.textContent = "Чета...";
    try {
      const reading = await upload("/plate-readings", "photo", values.photo);
      photoResult.replaceChildren(...(reading.plate
        ? [plate(reading.plate), ` Сигурност ${reading.confidence}%.`]
        : ["Не виждам номер. Опитай по-отблизо, отпред и на по-добра светлина."]));
    } catch (error) {
      photoResult.textContent = "";
      throw error;
    }
  }, { kind: "", keep: true });

  return {
    refresh,
    element: h("div", {},
      h("div", { class: "head" }, h("h1", {}, "Камери"),
        isAdmin && h("button", { type: "button", class: "main", onclick: addCamera }, "Нова камера")),
      list,
      panel("Прочетени номера на изхода", readings),
      panel("Проба със снимка", h("p", {}, "Само чете номера. Бариерата не се вдига."), photo, photoResult))
  };
}

/** The hint under the address follows the chosen kind of source. */
function sourceForm(text, submit, before, camera) {
  const view = form({
    ...before,
    kind: { label: "Източник", options: optionsOf(SOURCE), value: camera?.sourceKind },
    address: { label: "", wide: true, value: camera?.sourceAddress ?? "" }
  }, text, ({ kind, address, ...rest }) => submit({ kind, address }, rest), { keep: true });
  const { kind, address } = view.inputs;
  const explain = () => {
    address.previousElementSibling.textContent = SOURCE[kind.value].address;
    address.placeholder = SOURCE[kind.value].example;
  };
  kind.addEventListener("change", () => { address.value = ""; explain(); });
  explain();
  return view;
}
