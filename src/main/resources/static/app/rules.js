// What a reservation or subscription means at a given moment.

const MINUTE = 60_000;

// The same times as in TemporaryReservation.java.
const HELD_BEFORE_START = 15 * MINUTE;
const NO_SHOW_AFTER_START = 30 * MINUTE;

// The same limits as in DriverBooking.java.
export const LIMITS = { upcoming: 3, days: 7, daysAhead: 30 };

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

/** Bookings the driver can still use, the nearest first. */
export function upcomingBookings(reservations, now = new Date()) {
  return reservations
    .filter(reservation => reservation.kind === 'TEMPORARY' && stateOf(reservation, now) === 'ACTIVE')
    .sort((a, b) => new Date(a.start) - new Date(b.start));
}
