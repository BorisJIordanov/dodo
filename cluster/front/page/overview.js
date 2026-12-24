// Asks the simulator of every parking once a second what is going on, and draws it.

import { h } from './app/dom.js';
import { lotMap } from './app/map.js';

const PARKINGS = [
  { id: 'center', port: 8091 },
  { id: 'airport', port: 8092 },
  { id: 'mall', port: 8093 },
];
const UNIT = { HOURLY: 'на час', DAILY: 'на ден', FLAT_RATE: 'на посещение' };
const euro = new Intl.NumberFormat('bg-BG', { style: 'currency', currency: 'EUR' });
const wholeEuro = new Intl.NumberFormat('bg-BG', { style: 'currency', currency: 'EUR', maximumFractionDigits: 0 });
const clock = new Intl.DateTimeFormat('bg-BG', { hour: '2-digit', minute: '2-digit', second: '2-digit' });

for (const parking of PARKINGS) {
  const news = h('div', { class: 'news' }, h('div', { class: 'waiting' }, 'Паркингът още не е тръгнал.'));
  const card = h('section', { class: 'parking' }, news);
  document.getElementById('parkings').append(card);
  follow(parking, card, news);
}

async function follow({ id, port }, card, news) {
  let last = null;
  while (true) {
    let live = false;
    try {
      const answer = await fetch(`parkings/${id}/state`, { signal: AbortSignal.timeout(4000) });
      if (!answer.ok) throw new Error(answer.status);
      const state = await answer.json();
      // The heading is drawn once, so that its link never disappears under the mouse.
      if (!last) card.prepend(heading(state, port));
      last = state;
      live = true;
    } catch {
      // Shown below as a parking that does not answer.
    }
    if (last) {
      card.classList.toggle('away', !live || !last.answering);
      news.replaceChildren(...latest(last, live));
    }
    await new Promise(resolve => setTimeout(resolve, 1000));
  }
}

function heading(state, port) {
  return h('div', { class: 'top' },
    h('div', null,
      h('h2', null, state.name),
      h('p', { class: 'about' }, `${state.about} · ${euro.format(state.tariff.rate)} ${UNIT[state.tariff.type]}`)),
    h('a', { class: 'open', href: `http://${location.hostname}:${port}/`, target: '_blank' }, 'Отвори сайта'));
}

function latest(state, live) {
  const spots = state.map?.spots ?? [];
  const taken = spots.filter(spot => spot.state === 'OCCUPIED').length;
  return [
    h('ul', { class: 'copies', 'aria-label': 'Работещи копия на dodo' }, status(state, live)),
    state.map ? lotMap(state.map) : h('div', { class: 'waiting' }, 'Паркингът се изгражда.'),
    h('dl', { class: 'numbers' },
      number('Заети места', `${taken}/${spots.length}`),
      number('Влезли', state.counts.in),
      number('Върнати', state.counts.turnedAway),
      number('Приход', wholeEuro.format(state.counts.takings))),
    h('ol', { class: 'events' }, state.events.map(event)),
  ];
}

function status(state, live) {
  if (!live) return h('li', { class: 'problem' }, 'Симулаторът не отговаря, Docker го пуска наново');
  if (!state.answering) {
    return h('li', { class: 'problem' }, state.map ? 'dodo не отговаря, колите чакат' : 'dodo тръгва');
  }
  return state.copies.map(copy => h('li', null, `Копие ${copy} отговаря`));
}

function number(name, value) {
  return h('div', null, h('dt', null, name), h('dd', null, value));
}

function event({ time, kind, plate, zone, spot, amount, type }) {
  const at = h('time', null, clock.format(new Date(time)));
  const car = plate && h('span', { class: 'plate' }, plate.replace(/^(\D+)(\d+)(\D+)$/, '$1 $2 $3'));
  switch (kind) {
    case 'IN': return h('li', null, at, car, h('span', null, `влезе на ${zone} ${spot}`));
    case 'OUT': return h('li', null, at, car, h('span', null, `излезе, плати ${euro.format(amount)}`));
    case 'FULL': return h('li', null, at, car, h('span', null, type === 'EV' ? 'няма свободна зарядна' : 'няма свободно място'));
    case 'DOWN': return h('li', { class: 'problem' }, at, 'dodo спря да отговаря');
    default: return h('li', { class: 'fine' }, at, 'dodo отговаря');
  }
}
