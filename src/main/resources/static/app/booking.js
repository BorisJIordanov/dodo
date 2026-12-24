// The screen where a driver books a spot. It asks the server again whenever the period changes.

import * as api from './api.js';
import { h } from './dom.js';
import { formatMoney, toInputValue } from './format.js';
import { lotMap } from './map.js';
import { LIMITS } from './rules.js';

const MINUTE = 60_000;
const DAY = 24 * 60 * MINUTE;
const RATE = { HOURLY: 'на час', DAILY: 'на ден', FLAT_RATE: 'за престой' };

/** @param onBooked called with the new reservation */
export function bookingForm({ onBooked, onSignedOut }) {
  const halfHour = 30 * MINUTE;
  const soonest = new Date(Math.ceil((Date.now() + 15 * MINUTE) / halfHour) * halfHour);
  const start = moment('start', 'От', soonest);
  const end = moment('end', 'До', new Date(soonest.getTime() + 120 * MINUTE));
  const lotSelect = h('select', { id: 'field-lot', name: 'lot' });
  const price = h('small');
  const types = choice('type', 'Вид място', [['STANDARD', 'Обикновено'], ['EV', 'Със зарядно']]);
  const ways = choice('way', 'Кое място', [['best', 'Най-доброто свободно'], ['pick', 'Ще избера сам']]);
  const spots = h('div', { class: 'spots', 'aria-live': 'polite' });
  const answer = h('p', { class: 'answer', role: 'alert' });
  const button = h('button', { disabled: true }, 'Запази');
  const form = h('form', { class: 'sheet booking-form', onsubmit: submit, onchange: change },
    h('div', { class: 'field' }, h('label', { for: 'field-lot' }, 'Паркинг'), lotSelect, price),
    h('div', { class: 'period' }, start.field, end.field),
    types, ways, spots, answer, button,
    h('p', { class: 'quiet' }, 'Резервацията е безплатна, плаща се само престоят. '
      + 'Пазим мястото от 15 минути преди началото до 30 минути след него.'));

  let lots = [];
  let free = [];
  let map = null;
  let length = end.value() - start.value();
  // Answers may come back in another order. Only the one to the last question counts.
  let question = 0;

  loadLots();
  return form;

  async function loadLots() {
    try {
      lots = await api.lots();
      lotSelect.append(...lots.map(lot => h('option', { value: lot.id }, lot.name)));
      if (lots.length === 0) answer.textContent = 'В момента няма паркинг, който приема резервации.';
      else await update();
    } catch (error) {
      explain(error);
    }
  }

  async function change(event) {
    if (event.target.name === 'spot') return showButton();
    if (event.target.name === 'way') return showSpots();
    // Moving the start moves the end too, so the stay keeps its length.
    if (event.target.name === 'start' && start.value()) end.set(new Date(start.value().getTime() + length));
    if (start.value() && end.value() > start.value()) length = end.value() - start.value();
    await update();
  }

  async function update() {
    const lot = lots.find(candidate => candidate.id === lotSelect.value);
    if (!lot) return;
    price.textContent = `${formatMoney(lot.price.rate)} ${RATE[lot.price.type]}`;
    types.hidden = lot.ev.total === 0 || lot.standard.total === 0;
    if (types.hidden) types.querySelector(`[value=${lot.ev.total > 0 ? 'EV' : 'STANDARD'}]`).checked = true;
    const asked = ++question;
    free = [];
    answer.textContent = problemWith(start.value(), end.value()) ?? '';
    showSpots();
    if (answer.textContent) return;
    spots.replaceChildren(h('p', { class: 'quiet' }, 'Търсим свободни места…'));
    try {
      const [found, seen] = await Promise.all([api.bookableSpots(period()), api.lotMap(lot.id)]);
      if (asked !== question) return;
      free = found;
      map = seen;
      showSpots();
      if (free.length === 0) answer.textContent = 'Няма свободно място за целия период. Опитайте друг час или паркинг.';
    } catch (error) {
      if (asked !== question) return;
      spots.replaceChildren();
      explain(error);
    }
  }

  function showSpots() {
    if (free.length === 0) {
      spots.replaceChildren();
    } else if (selected('way') === 'best') {
      spots.replaceChildren(h('p', { class: 'best' }, h('strong', null, free[0].code), `Зона ${free[0].zone}`));
    } else {
      const ids = new Set(free.map(spot => spot.id));
      spots.replaceChildren(h('fieldset', { class: 'pick' },
        h('legend', null, 'Изберете светло място'),
        lotMap(map, { stateOf: spot => (ids.has(spot.id) ? 'FREE' : 'OUT_OF_SERVICE'), cellOf: pickable })));
    }
    showButton();
  }

  function showButton() {
    const spot = selected('way') === 'best' ? free[0] : free.find(candidate => candidate.id === selected('spot'));
    button.disabled = !spot;
    button.textContent = spot ? `Запази място ${spot.code}` : 'Запази';
  }

  async function submit(event) {
    event.preventDefault();
    button.disabled = true;
    answer.textContent = '';
    try {
      // Without a chosen spot the server decides again, in case the best one was taken meanwhile.
      const spotId = selected('way') === 'pick' ? selected('spot') : null;
      onBooked(await api.book({ ...period(), spotId }));
    } catch (error) {
      if (error instanceof api.Refused && error.status === 409) {
        await update();
        answer.textContent = 'Мястото току-що беше заето. Вижте кои още са свободни.';
      } else {
        explain(error);
        showButton();
      }
    }
  }

  function period() {
    return {
      lotId: lotSelect.value, type: selected('type'),
      start: start.value().toISOString(), end: end.value().toISOString(),
    };
  }

  function selected(name) {
    return form.querySelector(`[name=${name}]:checked`)?.value;
  }

  function explain(error) {
    if (error instanceof api.SignedOut) onSignedOut();
    else if (error instanceof api.Offline) answer.textContent = 'Няма връзка. Опитайте пак, когато имате сигнал.';
    else answer.textContent = 'Нещо се обърка. Опитайте пак след малко.';
  }
}

/** The server checks the same limits. Here they get an explanation before anything is sent. */
function problemWith(start, end) {
  if (!start || !end) return 'Изберете начало и край.';
  if (end <= start) return 'Краят трябва да е след началото.';
  if (start < Date.now() - MINUTE) return 'Началото вече е минало.';
  if (start - Date.now() > LIMITS.daysAhead * DAY) return `Може да резервирате до ${LIMITS.daysAhead} дни напред.`;
  if (end - start > LIMITS.days * DAY) return `Една резервация може да е най-много ${LIMITS.days} дни.`;
  return null;
}

function moment(name, label, initial) {
  const input = h('input', { id: `field-${name}`, name, type: 'datetime-local', required: true, step: 60 });
  const set = date => { input.value = toInputValue(date); };
  set(initial);
  return {
    field: h('div', { class: 'field' }, h('label', { for: input.id }, label), input),
    value: () => (input.value ? new Date(input.value) : null),
    set,
  };
}

function choice(name, legend, options) {
  return h('fieldset', { class: 'choice' },
    h('legend', null, legend),
    h('div', null, options.map(([value, text], index) => h('label', null,
      h('input', { type: 'radio', name, value, checked: index === 0 }),
      h('span', null, text)))));
}

/** A spot that is free for the whole period can be picked. The others only show where it is. */
function pickable(spot, { state, class: name, content }) {
  if (state !== 'FREE') return h('div', { class: name, 'aria-hidden': 'true' }, content);
  return h('label', { class: name },
    h('input', {
      type: 'radio', name: 'spot', value: spot.id, required: true,
      'aria-label': `Място ${spot.code}, зона ${spot.zone}`,
    }), content);
}
