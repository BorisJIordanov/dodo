// Calls the dodo server as the person who is signed in.

import { inBulgarian } from "/console/words.js";

const TOKEN = "dodo.console.token";
let onSignedOut = () => {};

/** The server refused, with a reason people can read. */
export class Refused extends Error {
  constructor(reason, status) {
    super(reason);
    this.status = status;
  }
}

export const isSignedIn = () => sessionStorage.getItem(TOKEN) !== null;
export const whenSignedOut = action => { onSignedOut = action; };

export async function signIn(email, password) {
  const { token } = await call("POST", "/auth/login", { email, password });
  sessionStorage.setItem(TOKEN, token);
}

/** The token is kept for this tab only, because a gate computer is shared. */
export function signOut() {
  sessionStorage.removeItem(TOKEN);
  onSignedOut();
}

export const get = path => call("GET", path);
export const post = (path, body) => call("POST", path, body);
export const put = (path, body) => call("PUT", path, body);

export function upload(path, name, file) {
  const form = new FormData();
  form.append(name, file);
  return call("POST", path, form);
}

async function call(method, path, body) {
  const token = sessionStorage.getItem(TOKEN);
  const isForm = body instanceof FormData;
  const headers = {};
  if (token) headers.Authorization = `Bearer ${token}`;
  if (body && !isForm) headers["Content-Type"] = "application/json";
  let response;
  try {
    response = await fetch(`/api${path}`, { method, headers, body: isForm || !body ? body : JSON.stringify(body) });
  } catch {
    throw new Refused("Няма връзка със сървъра.");
  }
  if (response.status === 401 && token) {
    signOut();
    throw new Refused("Входът изтече. Влез отново.");
  }
  if (!response.ok) {
    const problem = await response.json().catch(() => ({}));
    throw new Refused(inBulgarian(problem, response.status), response.status);
  }
  return response.status === 204 ? null : response.json();
}
