// The conversation with dodo. It lives only in this tab: the server saves nothing and reloading clears it.

const GREETING = "Здравей, аз съм dodo. Питай ме за свободни места, цени или как работи паркингът.";
const IDEAS = ["Има ли свободни места?", "Колко струва?", "Как се резервира място?"];
const LONGEST_QUESTION = 500;
const LONGEST_LINE = 1500;
/** Odd, so that what is sent always starts with the visitor. */
const REMEMBERED = 11;

export function startChat(openers) {
  const conversation = [];
  const view = build();
  document.body.append(view.button, view.panel);

  const open = () => {
    view.panel.hidden = false;
    view.button.hidden = true;
    view.input.focus();
  };
  const close = () => {
    view.panel.hidden = true;
    view.button.hidden = false;
    view.button.focus();
  };
  const ask = async question => {
    view.ideas.remove();
    view.send.disabled = true;
    addLine(view.lines, "visitor", question);
    const wait = view.lines.appendChild(node("div", { className: "chat-wait", ariaLabel: "dodo мисли" }));
    scrollDown(view.lines);
    try {
      const messages = [...conversation, { from: "VISITOR", text: question }].slice(-REMEMBERED);
      const text = await send(messages);
      conversation.push({ from: "VISITOR", text: question }, { from: "DODO", text: text.slice(0, LONGEST_LINE) });
      addLine(view.lines, "dodo", text);
    } catch (error) {
      addLine(view.lines, "problem", error.message);
      view.input.value ||= question;
    } finally {
      wait.remove();
      view.send.disabled = false;
      scrollDown(view.lines);
    }
  };

  view.button.addEventListener("click", open);
  openers.forEach(opener => opener.addEventListener("click", open));
  view.close.addEventListener("click", close);
  view.panel.addEventListener("keydown", event => event.key === "Escape" && close());
  view.form.addEventListener("submit", event => {
    event.preventDefault();
    const question = view.input.value.trim();
    if (question && !view.send.disabled) {
      view.input.value = "";
      ask(question);
    }
  });
  for (const idea of IDEAS) {
    const button = view.ideas.appendChild(node("button", { type: "button", textContent: idea }));
    button.addEventListener("click", () => { view.input.focus(); ask(idea); });
  }
  addLine(view.lines, "dodo", GREETING);
}

async function send(messages) {
  let response;
  try {
    response = await fetch("/api/public/chat", {
      method: "POST",
      headers: { "Content-Type": "application/json" },
      body: JSON.stringify({ messages })
    });
  } catch {
    throw new Error("Няма връзка. Провери интернета и опитай пак.");
  }
  if (response.status === 429) {
    throw new Error("Много въпроси наведнъж. Изчакай една минута и опитай пак.");
  }
  if (!response.ok) {
    throw new Error("Не успях да отговоря. Опитай пак след малко.");
  }
  return (await response.json()).text;
}

function build() {
  const logo = () => node("img", { src: "/brand/logo.svg", alt: "" });
  const button = node("button", { type: "button", className: "chat-open" }, logo(), "Попитай dodo");
  const close = node("button", { type: "button", ariaLabel: "Затвори", textContent: "×" });
  const lines = node("div", { className: "chat-lines" });
  lines.setAttribute("role", "log");
  lines.tabIndex = 0;
  const ideas = node("div", { className: "chat-ideas" });
  const input = node("input", {
    type: "text", maxLength: LONGEST_QUESTION, autocomplete: "off", placeholder: "Напиши въпрос", ariaLabel: "Въпрос"
  });
  const send = node("button", { type: "submit", textContent: "Питай" });
  const form = node("form", {}, input, send);
  const panel = node("section", { className: "chat", hidden: true, ariaLabel: "Разговор с dodo" },
    node("header", {}, logo(), node("h2", { textContent: "Попитай dodo" }), close),
    lines, ideas, form,
    node("small", { textContent: "Отговорите са автоматични и може да са неточни. Не пиши лични данни." }));
  return { button, panel, close, lines, ideas, input, send, form };
}

/** Everything is shown as plain text. Only the address of the drivers' app becomes a link. */
function addLine(lines, kind, text) {
  const line = node("p", { className: kind });
  text.split(/(\/app\/)/).forEach(part =>
    line.append(part === "/app/" ? node("a", { href: part, textContent: part }) : part));
  lines.append(line);
}

function scrollDown(lines) {
  lines.scrollTop = lines.scrollHeight;
}

function node(name, properties, ...children) {
  const created = Object.assign(document.createElement(name), properties);
  created.append(...children);
  return created;
}
