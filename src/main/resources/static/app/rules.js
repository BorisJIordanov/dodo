// What a reservation or subscription means at a given moment.

const MINUTE = 60_000;

// The same times as in TemporaryReservation.java.
const HELD_BEFORE_START = 15 * MINUTE;
const NO_SHOW_AFTER_START = 30 * MINUTE;

// The same limits as in DriverBooking.java.
export const LIMITS = { upcoming: 3, days: 7, daysAhead: 30 };

/** For this long after the entrance the driver is still looking for the spot. */
export const PARKING_TAKES = 5 * MINUTE;

export const isInside = session => session.status !== 'CLOSED';

/** When the spot is kept for a booking: a little before its start, until the driver is considered absent. */
export function holdOf(reservation) {
  const start = new Date(reservation.start).getTime();
  const noShow = start + NO_SHOW_AFTER_START;
  return {
    from: new Date(start - HELD_BEFORE_START),
    until: new Date(Math.min(noShow, new Date(reservation.end).getTime())),
  };
}

/** The server marks missed bookings only when the next car arrives, so the app checks the time itself. */
export function stateOf(reservation, now = new Date()) {
  if (reservation.status !== 'ACTIVE') return reservation.status;
  const ends = reservation.kind === 'PERMANENT' ? reservation.end : holdOf(reservation).until;
  return ends && new Date(ends) <= now ? 'EXPIRED' : 'ACTIVE';
}

/** The lots whose maps are needed now: where the cars are, or else where the driver may go next. */
export function lotsToShow(data) {
  const inside = data.sessions.filter(isInside).map(session => session.lotId);
  const next = upcomingBookings(data.reservations).slice(0, 1).map(booking => booking.lotId);
  return [...new Set(inside.length > 0 ? inside : [...next, data.lotId])].filter(Boolean);
}

/** The spots in this lot that wait for the driver at this moment. */
export function ownSpots(data, lotId, now = new Date()) {
  const cars = data.sessions.filter(session => isInside(session) && session.lotId === lotId);
  if (cars.length > 0) return cars.map(session => session.spotId);
  return data.reservations
    .filter(reservation => reservation.lotId === lotId && stateOf(reservation, now) === 'ACTIVE'
      && new Date(reservation.kind === 'PERMANENT' ? reservation.start : holdOf(reservation).from) <= now)
    .map(reservation => reservation.spotId);
}

/** Bookings the driver can still use, the nearest first. */
export function upcomingBookings(reservations, now = new Date()) {
  return reservations
    .filter(reservation => reservation.kind === 'TEMPORARY' && stateOf(reservation, now) === 'ACTIVE')
    .sort((a, b) => new Date(a.start) - new Date(b.start));
}
