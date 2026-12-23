// One customer at a time: their cars, reservations and subscriptions.

import { h } from "/app/dom.js";
import { formatDate, formatPeriod, formatPlate, parseDate } from "/app/format.js";
import { get, post } from "/console/api.js";
import { facts, form, localInput, optionsOf, panel, plate, say, toMoment } from "/console/ui.js";
import { BILLING, ROLE } from "/console/words.js";

const HOUR = 3_600_000;

export function customersView({ lot, lots, isAdmin }) {
  const customer = h("div", {});

  const search = form({ email: { label: "Имейл", type: "email" } }, "Намери", async ({ email }) => {
    const [found] = await get(`/users?email=${encodeURIComponent(email)}`);
    if (found) {
      await show(found);
    } else {
      customer.replaceChildren();
      say("Няма човек с този имейл. Може да го добавиш.", false);
      create.inputs.email.value = email;
      create.inputs.name.focus();
    }
  }, { keep: true });

  const create = form({
    name: { label: "Име" },
    email: { label: "Имейл", type: "email" },
    ...(isAdmin && { role: { label: "Роля", options: optionsOf(ROLE) } }),
    password: { label: "Парола за вход (по избор)", type: "password", required: false, minlength: 10, autocomplete: "new-password" }
  }, "Добави", async values => {
    const added = await post("/users", { role: "DRIVER", ...values });
    say(`${added.name} е добавен като ${ROLE[added.role].toLowerCase()}.`);
    await show(added);
  }, { kind: "" });

  async function show(person) {
    const cars = await get(`/users/${person.id}/vehicles`);
    const details = lot && await get(`/lots/${lot.id}`);
    const spots = (details?.zones ?? []).flatMap(zone => zone.spots
      .filter(spot => spot.state !== "OUT_OF_SERVICE")
      .map(spot => [spot.id, `${zone.name} ${spot.code}${spot.type === "EV" ? " (зарядно)" : ""}`]));
    const soon = new Date(Math.ceil(Date.now() / HOUR) * HOUR);

    customer.replaceChildren(
      panel(person.name,
        facts([["Имейл", person.email], ["Роля", ROLE[person.role]],
          ["Вход в приложението", person.canSignIn ? "Да" : "Не, няма парола"]]),
        h("h3", {}, "Коли"),
        cars.length ? h("p", { class: "plates" }, cars.map(car => plate(car.plate))) : h("p", {}, "Още няма."),
        form({ plate: { label: "Номер", class: "plate-input", maxlength: 12 } }, "Добави кола", async values => {
          const car = await post(`/users/${person.id}/vehicles`, values);
          say(`${formatPlate(car.plate)} е на ${person.name}.`);
          await show(person);
        }, { kind: "" }),
        h("p", { class: "note" }, "Собственикът вижда къде е паркирала колата. Провери документите, преди да я добавиш.")),
      spots.length > 0 && panel(`Резервация в ${lot.name}`, form({
        spotId: { label: "Място", options: spots },
        start: { label: "От", type: "datetime-local", value: localInput(soon) },
        end: { label: "До", type: "datetime-local", value: localInput(new Date(soon.getTime() + 2 * HOUR)) }
      }, "Резервирай", async ({ spotId, start, end }) => {
        const made = await post("/reservations/temporary",
          { userId: person.id, spotId, start: toMoment(start), end: toMoment(end) });
        say(`${made.zone} ${made.spot} е запазено: ${formatPeriod(made.start, made.end)}.`);
      }), h("p", { class: "note" }, "Мястото се пази от 15 минути преди началото до 30 минути след него.")),
      lots.length > 0 && panel("Месечен абонамент", form({
        lotId: { label: "Паркинг", options: lots.map(each => [each.id, each.name]), value: lot?.id },
        start: { label: "От", type: "date", value: localInput(new Date()).slice(0, 10) },
        months: { label: "Месеци", type: "number", min: 1, max: 60, value: 1 }
      }, "Запиши", async values => {
        const made = await post("/subscriptions", { ...values, userId: person.id, months: Number(values.months) });
        const lastDay = parseDate(made.end);
        lastDay.setDate(lastDay.getDate() - 1);
        say(`Абонамент за ${made.lot} до ${formatDate(lastDay)} включително.`);
      }), h("p", { class: "note" }, "Покрива по една кола наведнъж. Сумата се плаща при оператора.")),
      isAdmin && spots.length > 0 ? panel(`Постоянно място в ${lot.name}`, form({
        spotId: { label: "Място", options: spots },
        start: { label: "От", type: "datetime-local", value: localInput(new Date()) },
        end: { label: "До (по избор)", type: "datetime-local", required: false },
        billing: { label: "Плащане", options: optionsOf(BILLING) }
      }, "Дай мястото", async ({ spotId, start, end, billing }) => {
        const made = await post("/reservations/permanent",
          { userId: person.id, spotId, start: toMoment(start), end: toMoment(end), billing });
        say(`${made.zone} ${made.spot} е на ${person.name}.`);
      })) : "");
  }

  return {
    element: h("div", {}, h("h1", {}, "Клиенти"), panel("Намери по имейл", search), customer,
      panel("Нов човек", create))
  };
}
