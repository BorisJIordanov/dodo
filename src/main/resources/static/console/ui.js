// The parts every screen is made of.

import { h } from "/app/dom.js";
import { formatPlate } from "/app/format.js";
import { Refused } from "/console/api.js";

const notice = document.getElementById("notice");
let hiding = 0;

/** One short sentence at the bottom of the window. */
export function say(text, good = true) {
  clearTimeout(hiding);
  notice.textContent = text;
  notice.className = good ? "good" : "bad";
  hiding = setTimeout(() => { notice.className = ""; }, 7000);
}

/** Runs an action, holds its button meanwhile and tells people when it was refused. */
export async function attempt(button, action, onRefused = text => say(text, false)) {
  if (button) button.disabled = true;
  try {
    await action();
  } catch (error) {
    if (!(error instanceof Refused)) console.error(error);
    onRefused(error instanceof Refused ? error.message : "Нещо се обърка. Обнови страницата.");
  } finally {
    if (button) button.disabled = false;
  }
}

export function button(text, action, kind = "") {
  return h("button", { type: "button", class: kind, onclick: event => attempt(event.currentTarget, action) }, text);
}

/**
 * @param fields name to { label, type, value, options, required = true, wide, ... }
 * @param submit gets the filled fields. Empty optional ones are null
 */
export function form(fields, submitText, submit, { kind = "main", keep = false } = {}) {
  const inputs = {};
  const problem = h("p", { class: "problem", role: "alert", hidden: true });
  const labels = Object.entries(fields).map(([name, { label, options, wide, required = true, ...rest }]) => {
    inputs[name] = options
      ? h("select", { name, required }, options.map(([value, text]) =>
        h("option", { value, selected: value === rest.value }, text)))
      : h("input", { name, required, autocomplete: "off", ...rest });
    return h("label", { class: wide ? "wide" : null }, h("span", {}, label), inputs[name]);
  });
  const send = h("button", { class: kind }, submitText);
  const view = h("form", {
    onsubmit: event => {
      event.preventDefault();
      problem.hidden = true;
      const values = Object.fromEntries(Object.entries(inputs).map(([name, input]) =>
        [name, input.type === "file" ? input.files[0] : input.value.trim() || null]));
      attempt(send, async () => {
        await submit(values);
        if (!keep) clear(inputs, values);
      }, text => {
        problem.textContent = text;
        problem.hidden = false;
      });
    }
  }, h("div", { class: "fields" }, labels, send), problem);
  view.inputs = inputs;
  return view;
}

/** Leaves alone what somebody has already typed for the next car. */
function clear(inputs, sent) {
  for (const [name, input] of Object.entries(inputs)) {
    if (input.tagName === "INPUT" && input.value.trim() === (sent[name] ?? "")) input.value = input.defaultValue;
  }
}

/** A window over the page. Closes itself after a form inside calls close. */
export function openDialog(title, ...content) {
  const dialog = h("dialog", { "aria-label": title, onclose: () => dialog.remove() });
  dialog.append(
    h("header", {}, h("h2", {}, title),
      h("button", { type: "button", class: "plain", "aria-label": "Затвори", onclick: () => dialog.close() }, "×")),
    ...content.flat().filter(Boolean));
  document.body.append(dialog);
  dialog.showModal();
  return dialog;
}

/** Asks before something that cannot be taken back. */
export function confirmFirst(question, text, action) {
  const dialog = openDialog(question,
    h("div", { class: "row" },
      button(text, async () => { await action(); dialog.close(); }, "danger"),
      h("button", { type: "button", onclick: () => dialog.close() }, "Не")));
}

export const plate = value => h("span", { class: "plate" }, formatPlate(value));

export const panel = (title, ...content) => h("section", { class: "panel" }, title && h("h2", {}, title), ...content);

/** @param rows arrays of cells, one for each heading */
export function table(headings, rows, empty) {
  if (!rows.length) return h("p", { class: "empty" }, empty);
  return h("div", { class: "scroll" }, h("table", {},
    h("thead", {}, h("tr", {}, headings.map(text => h("th", { scope: "col" }, text)))),
    h("tbody", {}, rows.map(cells => h("tr", {}, cells.map((cell, index) =>
      h("td", { "data-label": headings[index] }, cell === false || cell == null ? "–" : cell)))))));
}

export const facts = pairs => h("dl", { class: "facts" },
  pairs.filter(([, value]) => value != null).map(([name, value]) => h("div", {}, h("dt", {}, name), h("dd", {}, value))));

export const optionsOf = words => Object.entries(words).map(([value, text]) => [value, text.name ?? text]);

/** What a datetime-local field needs, in the clock of this computer. */
export function localInput(date) {
  const local = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return local.toISOString().slice(0, 16);
}

export const toMoment = text => text && new Date(text).toISOString();
