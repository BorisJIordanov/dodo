// Free spots and prices, refreshed while the page is open.

const REFRESH = 30_000;
const PER = { HOURLY: "на започнат час", DAILY: "на започнато денонощие", FLAT_RATE: "за целия престой" };

export function showLots(list, note) {
  const load = async () => {
    try {
      const response = await fetch("/api/public/lots");
      if (!response.ok) {
        throw new Error(response.status);
      }
      const { currency, lots } = await response.json();
      list.replaceChildren(...(lots.length ? lots.map(lot => row(lot, currency)) : [nothingYet()]));
      note.textContent = lots.length ? `Обновено в ${new Date().toLocaleTimeString("bg-BG", { hour: "2-digit", minute: "2-digit" })}` : "";
    } catch {
      note.textContent = "Няма връзка с паркингите. Опитваме отново след малко.";
    }
  };
  load();
  setInterval(() => document.hidden || load(), REFRESH);
  document.addEventListener("visibilitychange", () => document.hidden || load());
}

function row(lot, currency) {
  const money = new Intl.NumberFormat("bg-BG", { style: "currency", currency });
  const place = node("div", "");
  place.append(node("h3", "", lot.name), node("p", "address", lot.address ?? ""));

  const price = node("p", "price");
  if (lot.price) {
    price.append(node("strong", "", money.format(lot.price.rate)), node("small", "", PER[lot.price.type]));
    if (lot.price.nextChange) {
      const from = new Date(lot.price.nextChange.from).toLocaleDateString("bg-BG", { day: "numeric", month: "long" });
      price.append(node("small", "", `от ${from}: ${money.format(lot.price.nextChange.rate)}`));
    }
  } else {
    price.append(node("small", "", "Още не приема коли"));
  }

  const board = node("div", "board");
  board.append(count(lot.standard, "свободни"));
  if (lot.ev.total > 0) {
    board.append(count(lot.ev, "със зарядно"));
  }
  const item = node("li", "");
  item.append(place, price, board);
  return item;
}

function count(spots, text) {
  const view = node("div", spots.free ? "" : "full");
  view.append(node("b", "", spots.free), node("span", "", `${text} от ${spots.total}`));
  return view;
}

function nothingYet() {
  return node("li", "empty", "Още няма добавен паркинг. Администраторът го прави от екрана за служители.");
}

function node(name, className, text) {
  const created = document.createElement(name);
  created.className = className;
  if (text !== undefined) {
    created.textContent = text;
  }
  return created;
}
