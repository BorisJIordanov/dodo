// The page behind the code at the entrance: one visit, without an account.

import { h } from './dom.js';
import { formatDuration, formatTime } from './format.js';
import { showSpot } from './map.js';
import { parkedCar } from './screens.js';

const REFRESH_EVERY = 30_000;
const LAST = 'dodo.visit';

const view = document.getElementById('view');
const notice = document.getElementById('notice');
// After the #, so that the key of the visit is never sent with the address of the page.
const id = location.hash.slice(1);

let visit = kept();
if (visit) draw();
refresh();
setInterval(() => { if (!document.hidden) refresh(); }, REFRESH_EVERY);
document.addEventListener('visibilitychange', () => { if (!document.hidden) refresh(); });
setInterval(() => {
  for (const element of view.querySelectorAll('[data-since]')) {
    element.textContent = formatDuration(element.dataset.since, new Date());
  }
}, 5_000);

async function refresh() {
  let response;
  try {
    response = await fetch(`/api/public/visits/${encodeURIComponent(id)}`);
  } catch {
    say(visit ? `Няма връзка. Данните са от ${formatTime(visit.readAt)}.` : 'Няма връзка. Ще опитаме пак след малко.');
    return;
  }
  if (response.ok) {
    visit = { ...await response.json(), id, readAt: new Date().toISOString() };
    localStorage.setItem(LAST, JSON.stringify(visit));
    say(null);
    draw();
  } else if (response.status === 404 || response.status === 400) {
    if (visit) localStorage.removeItem(LAST);
    const ended = visit !== null;
    visit = null;
    say(null);
    view.replaceChildren(h('header', { class: 'ground title' }, h('h1', null, ended ? 'Лек път!' : 'Няма такъв престой')),
      h('p', { class: 'sheet' }, ended ? 'Престоят ви приключи.'
        : 'Престоят е приключил или кодът е сканиран непълно. Кодът се показва на екрана на входа.'));
  } else {
    say('dodo не отговаря в момента.');
  }
}

function draw() {
  const { session, map, readAt } = visit;
  view.replaceChildren(parkedCar(session, { maps: { [map.lotId]: map }, readAt }),
    h('p', { class: 'sheet quiet' }, 'Запазете тази страница, за да намерите колата. '
      + 'Който има връзката към нея, вижда мястото, докато сте вътре.'));
  view.querySelectorAll('.lot-map').forEach(each => showSpot(each));
}

/** Without signal the page still knows the spot, if it is the same visit. */
function kept() {
  const last = JSON.parse(localStorage.getItem(LAST));
  return last?.id === id ? last : null;
}

function say(text) {
  notice.hidden = !text;
  notice.textContent = text ?? '';
}
