// Dates, money and plates the way people in Bulgaria write them.

const MINUTE = 60_000;
const DAY = 24 * 60 * MINUTE;

const money = new Intl.NumberFormat('bg-BG', { style: 'currency', currency: 'EUR' });
const time = new Intl.DateTimeFormat('bg-BG', { hour: '2-digit', minute: '2-digit' });
const day = new Intl.DateTimeFormat('bg-BG', { weekday: 'short', day: 'numeric', month: 'long' });
const dayWithYear = new Intl.DateTimeFormat('bg-BG', { day: 'numeric', month: 'long', year: 'numeric' });
const month = new Intl.DateTimeFormat('bg-BG', { month: 'long', year: 'numeric' });

export const formatMoney = amount => money.format(amount);
export const formatTime = moment => time.format(new Date(moment));
export const formatMonth = moment => capitalise(month.format(new Date(moment)));

export function formatDay(moment, now = new Date()) {
  const date = new Date(moment);
  const away = Math.round((startOfDay(date) - startOfDay(now)) / DAY);
  if (away === 0) return 'днес';
  if (away === 1) return 'утре';
  if (away === -1) return 'вчера';
  return (date.getFullYear() === now.getFullYear() ? day : dayWithYear).format(date);
}

export function formatPeriod(start, end) {
  if (!end) return `от ${dayWithYear.format(new Date(start))}, безсрочно`;
  const from = `${formatDay(start)}, ${formatTime(start)}`;
  const sameDay = startOfDay(new Date(start)).getTime() === startOfDay(new Date(end)).getTime();
  return sameDay ? `${from} – ${formatTime(end)}` : `${from} – ${formatDay(end)}, ${formatTime(end)}`;
}

/** Reads a date without a time, such as 2027-01-31, as that day here and not in UTC. */
export function parseDate(text) {
  const [year, monthNumber, dayNumber] = text.split('-').map(Number);
  return new Date(year, monthNumber - 1, dayNumber);
}

export const formatDate = date => dayWithYear.format(date);

export function formatDuration(from, to) {
  const minutes = Math.max(0, Math.floor((new Date(to) - new Date(from)) / MINUTE));
  const days = Math.floor(minutes / (24 * 60));
  const hours = Math.floor(minutes / 60) % 24;
  if (days > 0) return `${days} д ${hours} ч`;
  if (hours === 0) return `${minutes} мин`;
  return minutes % 60 === 0 ? `${hours} ч` : `${hours} ч ${minutes % 60} мин`;
}

/** CB1234AB becomes CB 1234 AB. Anything unusual stays as it is. */
export const formatPlate = plate => plate.replace(/^([A-Z]{1,2})(\d{4})([A-Z]{1,2})$/, '$1 $2 $3');

/** The local time in the form that a datetime-local field takes. */
export function toInputValue(date) {
  const two = number => String(number).padStart(2, '0');
  return `${date.getFullYear()}-${two(date.getMonth() + 1)}-${two(date.getDate())}`
    + `T${two(date.getHours())}:${two(date.getMinutes())}`;
}

export const capitalise = text => text.charAt(0).toUpperCase() + text.slice(1);

function startOfDay(date) {
  return new Date(date.getFullYear(), date.getMonth(), date.getDate());
}
