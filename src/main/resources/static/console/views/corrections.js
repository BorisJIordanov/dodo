// Exits that were charged to the wrong car.

import { h } from "/app/dom.js";
import { formatDay, formatMoney, formatPlate, formatTime } from "/app/format.js";
import { get, post } from "/console/api.js";
import { button, form, panel, say, table } from "/console/ui.js";

const moment = value => `${formatDay(value)}, ${formatTime(value)}`;

export function correctionsView({ lot }) {
  const open = h("div", {});
  const second = h("div", {});
  let drawn = "";

  async function refresh() {
    const corrections = await get("/corrections");
    const now = JSON.stringify(corrections);
    if (now === drawn) return;
    drawn = now;
    open.replaceChildren(table(["Открито", "За връщане", ""],
      corrections.map(each => [moment(each.detectedAt), each.refundAmount != null && formatMoney(each.refundAmount),
        button("Върни сумата", async () => {
          await post(`/corrections/${each.id}/refund`);
          say("Сумата е върната.");
          await refresh();
        }, "main")]),
      "Няма суми, които чакат връщане."));
  }

  // First the car that paid by mistake, then the one that really left.
  const first = form({
    plate: { label: "Номер на колата, която е платила по грешка", class: "plate-input", wide: true, maxlength: 12 }
  }, "Намери", async ({ plate }) => {
    const [visits, inside] = await Promise.all(
      [get(`/sessions?plate=${encodeURIComponent(plate)}`), get(`/lots/${lot.id}/sessions`)]);
    const closed = visits.filter(visit => visit.status === "CLOSED" && visit.lot === lot.name);
    if (!closed.length || !inside.length) {
      second.replaceChildren(h("p", { class: "empty" }, closed.length
        ? "Вътре няма коли, затова няма коя да е излязла вместо нея."
        : "Тази кола няма приключили посещения в този паркинг."));
      return;
    }
    second.replaceChildren(form({
      chargedSessionId: {
        label: "Кое посещение е таксувано", options: closed.map(visit =>
          [visit.id, `${formatPlate(visit.plate)}, изход ${moment(visit.exitTime)}, ${formatMoney(visit.amount ?? 0)}`])
      },
      actualSessionId: {
        label: "Коя кола е излязла всъщност", options: inside.map(visit =>
          [visit.id, `${formatPlate(visit.plate)}, ${visit.zone} ${visit.spot}`])
      }
    }, "Поправи", async values => {
      const made = await post("/corrections", values);
      second.replaceChildren();
      say(made.status === "RESOLVED" ? "Поправено." : "Поправено. Остава да се върне сумата.");
      await refresh();
    }));
  }, { kind: "", keep: true });

  return {
    refresh,
    element: h("div", {}, h("h1", {}, "Сбъркани изходи"),
      panel("Чакат връщане на сума", open),
      panel("Нова поправка",
        h("p", {}, "Когато изходът е таксувал друга кола: таксуваната пак се води вътре, а сметката се оправя с двамата шофьори."),
        first, second))
  };
}
