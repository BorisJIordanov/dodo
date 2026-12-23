// Talks to the dodo server and remembers the last answers, because garages often have no signal.

const TOKEN = 'dodo.token';
const LAST = 'dodo.last';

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

/** Everything the app shows, with the moment it was read. */
export async function load() {
  const token = localStorage.getItem(TOKEN);
  const [me, vehicles, sessions, reservations, subscriptions] = await Promise.all(
    ['', '/vehicles', '/sessions', '/reservations', '/subscriptions'].map(path => call('GET', `/api/me${path}`)));
  const data = { me, vehicles, sessions, reservations, subscriptions, readAt: new Date().toISOString() };
  // The person may have signed out, or somebody else in, while the answers were on their way.
  if (!isSignedIn()) throw new SignedOut();
  if (localStorage.getItem(TOKEN) !== token) return load();
  localStorage.setItem(LAST, JSON.stringify(data));
  return data;
}

export const lastKnown = () => JSON.parse(localStorage.getItem(LAST));

export const changePassword = (currentPassword, newPassword) =>
  call('PUT', '/api/me/password', { currentPassword, newPassword });

/** The parking lots that accept cars. */
export const lots = async () => (await call('GET', '/api/public/lots')).lots.filter(lot => lot.price);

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
