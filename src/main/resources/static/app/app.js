// Starts the app, moves between its screens and keeps the data fresh.

import * as api from './api.js';
import { formatDay, formatDuration, formatTime } from './format.js';
import {
  bookScreen, parkingScreen, profileScreen, reservationsScreen, signInScreen, visitsScreen,
} from './screens.js';

const REFRESH_EVERY = 60_000;
const SCREENS = {
  parking: parkingScreen,
  visits: visitsScreen,
  reservations: loaded => reservationsScreen(loaded, { onCancel: cancel }),
  book: loaded => bookScreen(loaded, { onBooked: showBooked, onSignedOut: askToSignIn }),
  profile: loaded => profileScreen(loaded, {
    onSignOut: leave, onChangePassword: changePassword, onInstall: installPrompt && install,
  }),
};

const view = document.getElementById('view');
const tabs = document.getElementById('tabs');
const notice = document.getElementById('notice');

let data = null;
let installPrompt = null;
let refreshing = false;
/** Whether the notice is about something just done, which the next screen does not need. */
let brief = false;

function currentTab() {
  const name = location.hash.slice(1);
  return Object.hasOwn(SCREENS, name) ? name : 'parking';
}

function render() {
  const signedIn = api.isSignedIn();
  tabs.hidden = !signedIn;
  if (!signedIn) {
    view.replaceChildren(...signInScreen(signIn));
  } else if (data) {
    const tab = currentTab();
    for (const link of tabs.children) {
      if (link.hash === `#${tab === 'book' ? 'reservations' : tab}`) link.setAttribute('aria-current', 'page');
      else link.removeAttribute('aria-current');
    }
    view.replaceChildren(...SCREENS[tab](data).filter(Boolean));
  } else {
    view.replaceChildren();
  }
}

/** Everything except what changes by itself every minute. */
const lasting = loaded => JSON.stringify({
  ...loaded, readAt: null, sessions: loaded?.sessions.map(session => ({ ...session, costSoFar: null })),
});

async function refresh() {
  if (refreshing || !api.isSignedIn()) return;
  refreshing = true;
  try {
    const fresh = await api.load();
    const changed = lasting(fresh) !== lasting(data);
    data = fresh;
    say(null);
    // Redrawing would close an opened visit or wipe a password that is being typed.
    if (currentTab() === 'parking' || (changed && !view.querySelector('form'))) render();
  } catch (error) {
    if (error instanceof api.SignedOut) {
      askToSignIn();
    } else {
      sayStale(error instanceof api.Offline ? 'Няма връзка.' : 'dodo не отговаря в момента.');
    }
  } finally {
    refreshing = false;
  }
}

function sayStale(reason) {
  say(data ? `${reason} Данните са от ${formatDay(data.readAt)}, ${formatTime(data.readAt)}.`
    : `${reason} Ще опитаме пак след малко.`);
}

function say(text, isBrief = false) {
  brief = isBrief;
  notice.hidden = !text;
  notice.textContent = text ?? '';
}

async function signIn(event) {
  event.preventDefault();
  await submit(event.target, async form => {
    await api.signIn(form.get('email').trim(), form.get('password'));
    say(null);
    history.replaceState(null, '', '#parking');
    render();
    await refresh();
  }, { 401: 'Грешен имейл или парола.' });
}

async function changePassword(event) {
  event.preventDefault();
  const form = event.target;
  await submit(form, async values => {
    // The server cannot store more than 72 bytes, and a Cyrillic letter takes two.
    if (new TextEncoder().encode(values.get('new')).length > 72) return 'Новата парола е твърде дълга.';
    await api.changePassword(values.get('current'), values.get('new'));
    form.reset();
    return 'Паролата е сменена.';
  }, { 400: 'Сегашната парола не е вярна.' });
}

/** Runs a form's action once and writes its answer, or what went wrong, in the form. */
async function submit(form, action, refusals) {
  const answer = form.querySelector('.answer');
  const button = form.querySelector('button');
  button.disabled = true;
  answer.textContent = '';
  try {
    answer.textContent = await action(new FormData(form)) ?? '';
  } catch (error) {
    if (error instanceof api.SignedOut) {
      askToSignIn();
    } else if (error instanceof api.Offline) {
      answer.textContent = 'Няма връзка. Опитайте пак.';
    } else {
      answer.textContent = refusals[error.status] ?? 'Нещо се обърка. Опитайте пак след малко.';
    }
  } finally {
    button.disabled = false;
  }
}

function showBooked(reservation) {
  keep(reservation);
  // Replaces the form, so that going back does not open it again.
  history.replaceState(null, '', '#reservations');
  render();
  scrollTo(0, 0);
  say(`Запазено: място ${reservation.spot}, зона ${reservation.zone}.`, true);
}

/** @return what went wrong, or nothing */
async function cancel(reservation) {
  try {
    keep(await api.cancel(reservation.id));
    render();
    say('Резервацията е отказана.', true);
    return null;
  } catch (error) {
    if (error instanceof api.SignedOut) return askToSignIn();
    if (error instanceof api.Offline) return 'Няма връзка. Опитайте пак.';
    refresh();
    return 'Резервацията вече не може да се откаже.';
  }
}

/** Shows a changed reservation at once, before the next refresh. */
function keep(reservation) {
  const others = data.reservations.filter(other => other.id !== reservation.id);
  data = {
    ...data,
    reservations: [reservation, ...others].sort((a, b) => new Date(b.start) - new Date(a.start)),
  };
}

function askToSignIn() {
  leave();
  say('Влезте отново, за да продължите.');
}

function leave() {
  api.signOut();
  data = null;
  say(null);
  render();
}

async function install() {
  await installPrompt.prompt();
  installPrompt = null;
  render();
}

addEventListener('hashchange', () => {
  if (brief) say(null);
  render();
  scrollTo(0, 0);
  view.focus({ preventScroll: true });
});
addEventListener('online', refresh);
document.addEventListener('visibilitychange', () => {
  if (!document.hidden) refresh();
});
addEventListener('beforeinstallprompt', event => {
  event.preventDefault();
  installPrompt = event;
});
setInterval(() => {
  if (!document.hidden) refresh();
}, REFRESH_EVERY);
setInterval(() => {
  for (const element of document.querySelectorAll('[data-since]')) {
    element.textContent = formatDuration(element.dataset.since, new Date());
  }
}, 5_000);

if (api.isSignedIn()) data = api.lastKnown();
render();
refresh();
navigator.serviceWorker?.register('sw.js').catch(() => {
  // Works without it too, only not without a connection.
});
