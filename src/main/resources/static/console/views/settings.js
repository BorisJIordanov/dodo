// Lots, zones, spots and prices. Only for administrators.

import { h } from "/app/dom.js";
import { formatDay, formatMoney, formatTime } from "/app/format.js";
import { get, post, put, Refused } from "/console/api.js";
import { form, localInput, optionsOf, panel, say, table, toMoment } from "/console/ui.js";
import { SPOT_TYPE, TARIFF } from "/console/words.js";

const DAY = 86_400_000;
const MOST_SPOTS_AT_ONCE = 100;

export function settingsView({ lot, reloadLots }) {
  const prices = h("div", {});
  const zones = h("div", {});
  const place = h("div", {});

  async function load() {
    const [details, tariff] = await Promise.all([get(`/lots/${lot.id}`), currentTariff(lot)]);
    drawPrices(tariff);
    drawZones(details.zones);
    drawPlace(details.lot.location);
  }

  function drawPrices(tariff) {
    const rate = { label: "Цена", type: "number", min: 0, step: "0.01", inputmode: "decimal" };
    if (!tariff) {
      prices.replaceChildren(h("p", {}, "Без тарифа паркингът не приема коли."), form({
        name: { label: "Име", value: "Стандартна" },
        type: { label: "Как се смята", options: optionsOf(TARIFF) },
        rate
      }, "Добави тарифа", async values => {
        await post(`/lots/${lot.id}/tariff`, { ...values, rate: Number(values.rate) });
        say("Тарифата важи от сега.");
        await load();
      }));
      return;
    }
    const now = new Date();
    const current = tariff.prices.findLastIndex(price => new Date(price.validFrom) <= now);
    prices.replaceChildren(
      h("p", {}, `${tariff.name}. ${TARIFF[tariff.type]}.`),
      table(["От", "Цена", ""], tariff.prices.map((price, index) => [
        `${formatDay(price.validFrom)}, ${formatTime(price.validFrom)}`, formatMoney(price.rate),
        index === current ? h("span", { class: "chip watching" }, "Важи сега") : index > current ? "Обявена" : "Минала"
      ]), ""),
      h("h3", {}, "Нова цена"),
      form({
        validFrom: { label: "Важи от", type: "datetime-local", value: localInput(new Date(now.getTime() + DAY)) },
        rate
      }, "Обяви", async values => {
        await post(`/lots/${lot.id}/tariff/changes`, { validFrom: toMoment(values.validFrom), rate: Number(values.rate) });
        say("Новата цена е обявена. Колите вътре плащат по старата.");
        await load();
      }));
  }

  /** Google Maps copies both numbers together, so one field takes them together. */
  function drawPlace(location) {
    place.replaceChildren(
      h("p", {}, "Навигацията в колата води дотук. В Google Maps щракнете с десния бутон върху входа и изберете координатите, за да ги копирате."),
      form({
        point: {
          label: "Координати на входа", placeholder: "42.69670, 23.32150", wide: true,
          pattern: "\\s*-?\\d+(\\.\\d+)?\\s*,\\s*-?\\d+(\\.\\d+)?\\s*", title: "Две числа, разделени със запетая",
          value: location ? `${location.latitude}, ${location.longitude}` : ""
        }
      }, "Запиши", async ({ point }) => {
        const [latitude, longitude] = point.split(",").map(Number);
        await put(`/lots/${lot.id}/location`, { latitude, longitude });
        say("Мястото на входа е записано.");
      }, { kind: "", keep: true }));
  }

  function drawZones(list) {
    zones.replaceChildren(
      ...list.map(zone => h("div", { class: "zone" },
        h("h3", {}, `${zone.name}: ${zone.spots.length} места`),
        form({
          first: { label: "От номер", type: "number", min: 1, max: 9999, value: nextNumber(zone.spots) },
          count: { label: "Брой", type: "number", min: 1, max: MOST_SPOTS_AT_ONCE, value: 10 },
          type: { label: "Вид", options: optionsOf(SPOT_TYPE) }
        }, "Добави места", async ({ first, count, type }) => {
          try {
            for (let number = Number(first); number < Number(first) + Number(count); number++) {
              await post(`/zones/${zone.id}/spots`, { code: String(number).padStart(2, "0"), type });
            }
            say(`Добавени са ${count} места в ${zone.name}.`);
          } finally {
            // Some of them may have been added before one was refused.
            await load();
          }
        }, { kind: "" }))),
      h("h3", {}, "Нова зона"),
      form({ name: { label: "Име", placeholder: "A" } }, "Добави зона", async values => {
        await post(`/lots/${lot.id}/zones`, values);
        await load();
      }, { kind: "" }));
  }

  const newLot = form({
    name: { label: "Име" },
    address: { label: "Адрес", required: false },
    timeZone: { label: "Часова зона", value: Intl.DateTimeFormat().resolvedOptions().timeZone }
  }, "Добави паркинг", async values => {
    const added = await post("/lots", values);
    say(`${added.name} е добавен. Сега му дай цена, зони и места.`);
    await reloadLots(added.id);
  }, { kind: lot ? "" : "main" });

  let loaded = false;
  return {
    async refresh() {
      // Once is enough: nothing here changes by itself and a redraw would clear the fields.
      if (!lot || loaded) return;
      await load();
      loaded = true;
    },
    element: h("div", {}, h("h1", {}, "Настройки"),
      lot && panel(`Цени на ${lot.name}`, prices),
      lot && panel(`Зони и места на ${lot.name}`, zones),
      lot && panel(`Къде е ${lot.name}`, place),
      panel("Нов паркинг", newLot),
      h("p", { class: "note" }, "Служителите се добавят от ", h("a", { href: "#customers" }, "„Клиенти“"), ", с роля оператор или администратор."))
  };
}

async function currentTariff(lot) {
  try {
    return await get(`/lots/${lot.id}/tariff`);
  } catch (error) {
    if (error instanceof Refused && error.status === 404) return null;
    throw error;
  }
}

function nextNumber(spots) {
  return Math.max(0, ...spots.map(spot => Number.parseInt(spot.code, 10) || 0)) + 1;
}
