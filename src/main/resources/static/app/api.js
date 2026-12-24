// Talks to the dodo server and remembers the last answers, because garages often have no signal.

import { lotsToShow, upcomingBookings } from './rules.js';

const TOKEN = 'dodo.token';
// The number goes up when the kept data gets another shape, so that an old copy is not read.
const LAST = 'dodo.last.2';

export class SignedOut extends Error {}
export class Offline extends Error {}
export class Refused extends Error {
  constructor(status) {
    super(`The server answered ${status}`);
    this.status = status;
  }
}

export const isSignedIn = () => localStorage.getItem(TOKEN) !== null;

export async function signIn(email, password) {
  const { token } = await call('POST', '/api/auth/login', { email, password });
  localStorage.setItem(TOKEN, token);
}

export function signOut() {
  localStorage.removeItem(TOKEN);
  localStorage.removeItem(LAST);
}

/**
 * Everything the app shows, with the moment it was read.
 *
 * @param chosenLotId the lot the driver is looking at while no car is parked
 */
export async function load(chosenLotId) {
  const token = localStorage.getItem(TOKEN);
  const [openLots, me, vehicles, sessions, reservations, subscriptions] = await Promise.all([lots(),
    ...['', '/vehicles', '/sessions', '/reservations', '/subscriptions'].map(path => call('GET', `/api/me${path}`))]);
  const data = { lots: openLots, me, vehicles, sessions, reservations, subscriptions, readAt: new Date().toISOString() };
  data.lotId = [chosenLotId, upcomingBookings(reservations)[0]?.lotId, openLots[0]?.id]
    .find(id => openLots.some(lot => lot.id === id));
  // The maps are kept with the rest, because underground there may be no signal just when they are needed.
  const maps = await Promise.all(lotsToShow(data).map(lotMap));
  data.maps = Object.fromEntries(maps.map(map => [map.lotId, map]));
  // The person may have signed out, or somebody else in, while the answers were on their way.
  if (!isSignedIn()) throw new SignedOut();
  if (localStorage.getItem(TOKEN) !== token) return load(chosenLotId);
  localStorage.setItem(LAST, JSON.stringify(data));
  return data;
}

export const lastKnown = () => JSON.parse(localStorage.getItem(LAST));

export const changePassword = (currentPassword, newPassword) =>
  call('PUT', '/api/me/password', { currentPassword, newPassword });

/** The parking lots that accept cars. */
export const lots = async () => (await call('GET', '/api/public/lots')).lots.filter(lot => lot.price);

export const lotMap = lotId => call('GET', `/api/lots/${lotId}/map`);

/** Free spots for the whole period, the best one first. */
export const bookableSpots = period => call('GET', `/api/me/bookable-spots?${new URLSearchParams(period)}`);

export const book = booking => call('POST', '/api/me/reservations', booking);

export const cancel = reservationId => call('POST', `/api/me/reservations/${reservationId}/cancellation`);

async function call(method, path, body) {
  const token = localStorage.getItem(TOKEN);
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body) headers['Content-Type'] = 'application/json';
  let response;
  try {
    response = await fetch(path, { method, headers, body: body && JSON.stringify(body) });
  } catch {
    throw new Offline();
  }
  if (response.status === 401 && token) {
    signOut();
    throw new SignedOut();
  }
  if (!response.ok) throw new Refused(response.status);
  return response.status === 204 ? null : response.json();
}
