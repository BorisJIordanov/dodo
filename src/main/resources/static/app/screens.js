// The screens. Each one turns the loaded data into page elements.

import { bookingForm } from './booking.js';
import { h, s } from './dom.js';
import {
  capitalise, formatDate, formatDay, formatDuration, formatMoney, formatMonth, formatPeriod, formatPlate, formatTime,
  parseDate,
} from './format.js';
import { legend, lotMap } from './map.js';
import { holdOf, isInside, LIMITS, ownSpots, PARKING_TAKES, stateOf, upcomingBookings } from './rules.js';

export function parkingScreen(data, { onLot }) {
  const inside = data.sessions.filter(isInside);
  const [booking] = upcomingBookings(data.reservations);
  return [
    ...(inside.length > 0 ? inside.map(session => parkedCar(session, data)) : [emptySpot(data.vehicles)]),
    h('section', { class: 'sheet' },
      booking && h('h2', null, 'Следваща резервация'),
      booking ? bookingCard(booking) : bookLink()),
    inside.length === 0 && data.lots.length > 0 && whereToPark(data, onLot),
  ];
}

/** Before the entrance: how full a lot is and which spots are not for everybody. */
function whereToPark(data, onLot) {
  const map = data.maps[data.lotId];
  const own = ownSpots(data, data.lotId);
  const free = map.spots.filter(spot => spot.state === 'FREE' || own.includes(spot.id)).length;
  return h('section', { class: 'sheet' },
    h('h2', null, 'Къде има места'),
    h('div', { class: 'field' },
      h('label', { for: 'field-lot' }, 'Паркинг'),
      h('select', { id: 'field-lot', onchange: event => onLot(event.target.value) },
        data.lots.map(lot => h('option', { value: lot.id, selected: lot.id === data.lotId }, lot.name)))),
    h('p', null, own.length > 0 ? 'Вашето място е в жълто и ви чака.'
      : `Свободни са ${free} от ${map.spots.length} места. На входа ще получите свое място и то ще се покаже тук.`),
    ...mapWithLegend(map, own));
}

function mapWithLegend(map, own) {
  const states = new Set(map.spots.map(spot => (own.includes(spot.id) ? 'MINE' : spot.state)));
  return [
    lotMap(map, { mine: own }),
    legend(states),
    !map.arranged && h('p', { class: 'quiet' },
      'Това е схема по зони, а не точен план. Следвайте номера, изписан на мястото.'),
  ];
}

/** @param session with a plate, or without one for a visitor who has no account */
export function parkedCar(session, data) {
  const map = data.maps[session.lotId];
  const isArriving = Date.now() - new Date(session.entryTime) < PARKING_TAKES;
  return h('article', { class: 'stay' },
    h('header', { class: 'ground' },
      h('h1', null, session.lot),
      bay(true,
        h('p', { class: 'spot' },
          h('span', null, 'Място'),
          h('strong', { class: session.spot.length > 3 ? 'long' : null }, session.spot),
          h('span', null, `Зона ${session.zone}`)))),
    h('div', { class: 'sheet' },
      session.plate && plate(session.plate),
      h('dl', { class: 'figures' },
        h('div', null,
          h('dt', null, 'Престой'),
          h('dd', { 'data-since': session.entryTime }, formatDuration(session.entryTime, new Date()))),
        h('div', null, ...cost(session))),
      h('p', { class: 'quiet' },
        `Влязохте ${formatDay(session.entryTime)} в ${formatTime(session.entryTime)}. `
        + (session.costSoFar === null || session.pricing === 'COVERED'
          ? '' : `Сумата е към ${formatTime(data.readAt)}, а окончателната се изчислява на изхода.`)),
      session.pricing === 'PENALTY' && h('p', { class: 'warning' },
        'Това място е запазено за друг шофьор, затова важи повишена цена. Обърнете се към оператора.'),
      session.status === 'AWAITING_PAYMENT' && h('p', { class: 'warning' },
        'Плащането на изхода не е завършило. Ако бариерата не се вдигне, обърнете се към оператора.'),
      h('h2', null, isArriving ? `Паркирайте на място ${session.spot}, зона ${session.zone}` : 'Къде е колата'),
      isArriving && h('p', null,
        'То е в жълто на картата. Ако на него има друга кола, не избирайте друго, а кажете на оператора.'),
      ...mapWithLegend(map, [session.spotId])));
}

function cost(session) {
  if (session.pricing === 'COVERED') return [h('dt', null, 'Цена'), h('dd', null, 'Покрито')];
  if (session.costSoFar === null) return [h('dt', null, 'Цена'), h('dd', null, formatMoney(session.amount))];
  return [h('dt', null, 'Дотук'), h('dd', null, formatMoney(session.costSoFar))];
}

function emptySpot(vehicles) {
  return h('section', { class: 'stay' },
    h('header', { class: 'ground' },
      h('h1', null, 'Няма паркирана кола'),
      bay(false, h('p', { class: 'hint' }, vehicles.length > 0
        ? 'Щом камерата разпознае номера ви на входа, мястото ще се появи тук.'
        : 'Още нямате регистрирана кола. Кажете номера ѝ на оператора на паркинга.'))),
    vehicles.length > 0 && h('div', { class: 'sheet' },
      h('h2', null, 'Моите коли'),
      h('div', { class: 'plates' }, vehicles.map(vehicle => plate(vehicle.plate)))));
}

/** A parking spot seen from above, with words next to it. */
function bay(taken, words) {
  return h('div', { class: 'bay' },
    s('svg', { viewBox: '0 0 150 220', 'aria-hidden': 'true' },
      s('path', { class: 'line', d: 'M5 220V5H145V220' }),
      taken && carFromAbove()),
    words);
}

function carFromAbove() {
  return s('g', { class: 'car' },
    s('path', { class: 'shade', d: 'M39 48c0-20 12-26 40-26s40 6 40 26v136c0 14-10 20-40 20s-40-6-40-20z' }),
    s('path', { class: 'body', d: 'M35 44c0-20 12-26 40-26s40 6 40 26v136c0 14-10 20-40 20s-40-6-40-20z' }),
    s('path', { class: 'body', d: 'M35 74l-9 5v7l9-2zM115 74l9 5v7l-9-2z' }),
    s('path', { class: 'glass', d: 'M43 78c8-9 56-9 64 0l-6 22c-12-4-40-4-52 0z' }),
    s('path', { class: 'glass', d: 'M50 162c12 3 38 3 50 0l6 17c-12 7-50 7-62 0z' }),
    s('path', { class: 'glass', d: 'M41 88l5 18v48l-5 14zM109 88l-5 18v48l5 14z' }),
    s('path', { class: 'lamp', d: 'M40 34c3-7 9-9 16-10l-3 7c-4 1-8 3-13 7zM110 34c-3-7-9-9-16-10l3 7c4 1 8 3 13 7z' }),
    s('path', { class: 'tail', d: 'M38 190c4 5 9 7 16 8l-2-5c-5 0-9-3-14-7zM112 190c-4 5-9 7-16 8l2-5c5 0 9-3 14-7z' }));
}

function plate(number) {
  return h('span', { class: 'plate' }, formatPlate(number));
}

export function visitsScreen(data) {
  const past = data.sessions.filter(session => !isInside(session));
  if (past.length === 0) {
    return [title('Престои'), h('p', { class: 'sheet' }, 'Тук ще виждате къде и кога сте паркирали и колко е струвало.')];
  }
  const months = Map.groupBy(past, session => formatMonth(session.entryTime));
  return [
    title('Престои'),
    ...[...months].map(([name, sessions]) => h('section', { class: 'sheet' },
      h('h2', null, name),
      h('ul', { class: 'rows' }, sessions.map(visit)))),
    data.sessions.length === 20 && h('p', { class: 'sheet quiet' }, 'Показани са последните 20 престоя.'),
  ];
}

function visit(session) {
  return h('li', null,
    h('details', null,
      h('summary', null,
        h('span', { class: 'main' }, session.lot),
        h('span', { class: 'sum' }, session.pricing === 'COVERED' ? 'Покрито' : formatMoney(session.amount)),
        h('span', { class: 'quiet' },
          `${capitalise(formatDay(session.entryTime))}, ${formatDuration(session.entryTime, session.exitTime)}`)),
      h('dl', { class: 'facts' },
        fact('Кола', formatPlate(session.plate)),
        fact('Място', `${session.spot}, зона ${session.zone}`),
        fact('Вход', `${formatDay(session.entryTime)}, ${formatTime(session.entryTime)}`),
        fact('Изход', `${formatDay(session.exitTime)}, ${formatTime(session.exitTime)}`),
        session.pricing === 'PENALTY' && fact('Цена', 'Повишена, мястото е било запазено за друг'),
        session.pricing === 'COVERED' && fact('Цена', 'Покрита от абонамент или постоянно място'))));
}

const fact = (name, value) => h('div', null, h('dt', null, name), h('dd', null, value));

const bookLink = () => h('a', { class: 'button', href: '#book' }, 'Запази място');

export function reservationsScreen(data, { onCancel }) {
  const now = new Date();
  const current = data.reservations.filter(reservation => stateOf(reservation, now) === 'ACTIVE').reverse();
  const past = data.reservations.filter(reservation => stateOf(reservation, now) !== 'ACTIVE');
  return [
    title('Резервации'),
    h('section', { class: 'sheet' },
      h('h2', null, 'Предстоящи'),
      current.length > 0
        ? current.map(reservation => bookingCard(reservation, onCancel))
        : h('p', null, 'Нямате предстоящи резервации.'),
      bookLink()),
    h('section', { class: 'sheet' },
      h('h2', null, 'Абонаменти'),
      data.subscriptions.length > 0
        ? h('ul', { class: 'rows' }, data.subscriptions.map(subscription => subscriptionRow(subscription, now)))
        : h('p', null, 'Нямате абонамент. Можете да го купите от оператора на паркинга.')),
    past.length > 0 && h('section', { class: 'sheet' },
      h('h2', null, 'Минали'),
      h('ul', { class: 'rows' }, past.map(reservation => h('li', { class: 'row' },
        h('span', { class: 'main' }, `${reservation.lot}, място ${reservation.spot}`),
        h('span', { class: 'sum' }, OUTCOME[stateOf(reservation, now)]),
        h('span', { class: 'quiet' }, capitalise(formatPeriod(reservation.start, reservation.end))))))),
  ];
}

const OUTCOME = { USED: 'Използвана', CANCELLED: 'Отказана', EXPIRED: 'Изтекла' };

export function bookScreen(data, actions) {
  const obstacle = data.vehicles.length === 0
    ? 'Входът ви познава по колата, а още нямате регистрирана. Кажете номера ѝ на оператора на паркинга.'
    : upcomingBookings(data.reservations).length >= LIMITS.upcoming
      ? `Вече имате ${LIMITS.upcoming} предстоящи резервации. Откажете някоя, за да запазите друго място.` : null;
  return [
    title('Запази място'),
    obstacle ? h('p', { class: 'sheet' }, obstacle) : bookingForm(actions),
  ];
}

/** @param onCancel leaves out the cancel button when missing. Permanent spots never have one. */
function bookingCard(reservation, onCancel) {
  const permanent = reservation.kind === 'PERMANENT';
  const hold = permanent ? null : holdOf(reservation);
  return h('article', { class: 'booking' },
    h('p', { class: 'code' }, reservation.spot),
    h('div', null,
      h('h3', null, reservation.lot),
      h('p', null, permanent ? `Постоянно място ${formatPeriod(reservation.start, reservation.end)}`
        : capitalise(formatPeriod(reservation.start, reservation.end))),
      h('p', { class: 'quiet' }, `Зона ${reservation.zone}. `
        + (permanent ? '' : `Пазим мястото от ${formatTime(hold.from)} до ${formatTime(hold.until)}.`)),
      onCancel && !permanent && cancelButton(() => onCancel(reservation))));
}

/** Asks once more on the spot, because a cancelled booking cannot be brought back. */
function cancelButton(onConfirm) {
  const question = h('details', { class: 'cancel' },
    h('summary', null, 'Откажи'),
    h('p', null, 'Мястото ще бъде дадено на друг.'),
    h('p', { class: 'answer', role: 'alert' }),
    h('button', { type: 'button', class: 'danger', onclick: confirm }, 'Да, откажи резервацията'));
  return question;

  async function confirm(event) {
    const button = event.target;
    button.disabled = true;
    question.querySelector('.answer').textContent = await onConfirm() ?? '';
    button.disabled = false;
  }
}

function subscriptionRow(subscription, now) {
  const start = parseDate(subscription.start);
  // The end is the first day that is no longer covered. People expect to read the last covered one.
  const end = parseDate(subscription.end);
  const lastDay = new Date(end.getFullYear(), end.getMonth(), end.getDate() - 1);
  const state = now < start ? 'Предстоящ' : now < end ? 'Активен' : 'Изтекъл';
  return h('li', { class: 'row' },
    h('span', { class: 'main' }, subscription.lot),
    h('span', { class: state === 'Активен' ? 'sum on' : 'sum' }, state),
    h('span', { class: 'quiet' }, `${formatDate(start)} – ${formatDate(lastDay)}`));
}

export function profileScreen(data, { onSignOut, onChangePassword, onInstall }) {
  return [
    title(data.me.name),
    h('section', { class: 'sheet' },
      h('p', null, data.me.email),
      h('h2', null, 'Моите коли'),
      data.vehicles.length > 0
        ? h('div', { class: 'plates' }, data.vehicles.map(vehicle => plate(vehicle.plate)))
        : h('p', null, 'Още нямате регистрирана кола.'),
      h('p', { class: 'quiet' }, 'Коли добавя само операторът, защото собственикът на номера вижда къде е паркирано.')),
    !window.dodoShell && h('section', { class: 'sheet' },
      h('h2', null, 'Приложение на телефона'),
      onInstall
        ? h('button', { type: 'button', onclick: onInstall }, 'Добави на началния екран')
        : h('p', null, 'За да отваряте dodo като приложение, изберете „Добавяне към началния екран“ от менюто на браузъра.')),
    h('section', { class: 'sheet' },
      h('details', { class: 'password' },
        h('summary', null, 'Смяна на паролата'),
        h('form', { onsubmit: onChangePassword },
          field('Сегашна парола', { name: 'current', type: 'password', autocomplete: 'current-password', required: true }),
          field('Нова парола', {
            name: 'new', type: 'password', autocomplete: 'new-password', required: true, minlength: 10,
          }, 'Поне 10 знака.'),
          h('p', { class: 'answer', role: 'status' }),
          h('button', null, 'Смени паролата')))),
    h('section', { class: 'sheet' },
      h('button', { type: 'button', class: 'plain', onclick: onSignOut }, 'Изход от профила'),
      // Remove this line when a real bank is connected.
      h('p', { class: 'quiet' }, 'Пробна версия: банката е симулирана и от картата ви не се теглят пари.')),
  ];
}

export function signInScreen(onSignIn) {
  return [
    h('section', { class: 'sign-in ground' },
      bay(true),
      h('h1', null, 'dodo'),
      h('p', null, 'Къде е колата ви, откога и колко струва дотук.')),
    h('form', { class: 'sheet', onsubmit: onSignIn },
      field('Имейл', { name: 'email', type: 'email', autocomplete: 'username', required: true }),
      field('Парола', { name: 'password', type: 'password', autocomplete: 'current-password', required: true }),
      h('p', { class: 'answer', role: 'alert' }),
      h('button', null, 'Вход'),
      h('p', { class: 'quiet' }, 'Нямате профил? Прави го операторът на паркинга, заедно с регистрацията на колата.')),
  ];
}

function field(label, attributes, hint) {
  const id = `field-${attributes.name}`;
  return h('div', { class: 'field' },
    h('label', { for: id }, label),
    h('input', { ...attributes, id, 'aria-describedby': hint ? `${id}-hint` : null }),
    hint && h('small', { id: `${id}-hint` }, hint));
}

const title = text => h('header', { class: 'ground title' }, h('h1', null, text));
