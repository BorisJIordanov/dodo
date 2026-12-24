// The parking lot from above. The drivers' app and the staff screens draw it with this.

import { h, s } from './dom.js';

const STATE = { FREE: 'свободно', OCCUPIED: 'заето', RESERVED: 'запазено', OUT_OF_SERVICE: 'затворено' };
const MEANING = { MINE: 'Вашето място', FREE: 'Свободно', OCCUPIED: 'Заето', RESERVED: 'Запазено, не спирайте' };

/**
 * @param map  what /api/lots/{id}/map returns
 * @param mine the ids of the spots that belong to this person now
 * @param stateOf the state to draw for a spot, when it is not the one from the map
 * @param cellOf makes the element of a spot from { class, state, label, content }. A plain one when missing
 * @param empty makes the element of a cell without anything on it. Such cells stay bare when missing
 * @param size  { rows, columns } to draw, when more than the map needs
 */
export function lotMap(map, { mine = [], stateOf = spot => spot.state, cellOf = plainCell, empty, size } = {}) {
  const placed = map.spots.filter(spot => spot.row !== null);
  const missing = map.spots.filter(spot => spot.row === null);
  const severalZones = new Set(map.spots.map(spot => spot.zone)).size > 1;
  const { rows, columns } = size ?? sizeOf(map);
  const grid = h('div', { class: 'lot-grid' });
  // Set from script, because the rows and columns come from the data.
  grid.style.setProperty('--columns', columns);
  grid.style.setProperty('--rows', rows);

  const put = (element, row, column) => {
    element.style.gridArea = `${row + 1} / ${column + 1}`;
    grid.append(element);
  };
  if (empty) {
    const taken = new Set([...placed, ...(map.entrance ? [map.entrance] : [])].map(({ row, column }) => `${row} ${column}`));
    for (let row = 0; row < rows; row++) {
      for (let column = 0; column < columns; column++) {
        if (!taken.has(`${row} ${column}`)) put(empty(row, column), row, column);
      }
    }
  }
  if (map.entrance) put(h('div', { class: 'lot-entrance' }, 'Вход'), map.entrance.row, map.entrance.column);
  for (const spot of placed) put(draw(spot), spot.row, spot.column);

  return h('div', { class: 'lot-map' },
    h('div', { class: 'lot-scroll' }, grid),
    missing.length > 0 && h('div', { class: 'lot-missing' },
      h('p', null, 'Още не са на картата:'), h('div', null, missing.map(draw))));

  function draw(spot) {
    const state = mine.includes(spot.id) ? 'MINE' : stateOf(spot);
    return cellOf(spot, {
      state,
      class: `lot-spot ${state.toLowerCase()}`,
      label: `Място ${spot.code}, зона ${spot.zone}, ${state === 'MINE' ? 'вашето място' : STATE[state]}`,
      // Two zones may both have a spot 01.
      content: [severalZones && h('small', null, spot.zone), h('b', null, spot.code), symbol(state)],
    });
  }
}

export function sizeOf(map) {
  const cells = [...map.spots.filter(spot => spot.row !== null), ...(map.entrance ? [map.entrance] : [])];
  return {
    rows: Math.max(0, ...cells.map(cell => cell.row)) + 1,
    columns: Math.max(0, ...cells.map(cell => cell.column)) + 1,
  };
}

/** What the drawings mean, only for those that are on this map. */
export function legend(states, words = MEANING) {
  return h('ul', { class: 'lot-legend' }, Object.keys(words).filter(state => states.has(state)).map(state =>
    h('li', null, h('span', { class: `lot-spot ${state.toLowerCase()}`, 'aria-hidden': 'true' }, symbol(state)), words[state])));
}

/** Brings a spot into view when the map is wider than the screen, without moving the page. */
export function showSpot(view, selector = '.lot-spot.mine') {
  const spot = view.querySelector(`.lot-grid ${selector}`);
  const scroll = view.querySelector('.lot-scroll');
  if (spot && scroll) scroll.scrollLeft = spot.offsetLeft - (scroll.clientWidth - spot.offsetWidth) / 2;
}

function plainCell(spot, { class: name, label, content }) {
  return h('div', { class: name, role: 'img', 'aria-label': label }, content);
}

/** Shapes and not only colours, so that nobody depends on telling red from green. */
function symbol(state) {
  if (state === 'RESERVED') {
    return s('svg', { viewBox: '0 0 24 24', 'aria-hidden': 'true' },
      s('path', { class: 'solid', d: 'M5 11h14v10H5z' }),
      s('path', { d: 'M8 11V7.5a4 4 0 0 1 8 0V11' }));
  }
  if (state === 'MINE' || state === 'OCCUPIED') {
    return s('svg', { viewBox: '0 0 24 24', 'aria-hidden': 'true' },
      s('path', { class: 'solid', d: 'M3 18v-5l2.5-6.5h13L21 13v5h-3v2h-3v-2H9v2H6v-2z' }));
  }
  if (state === 'OUT_OF_SERVICE') {
    return s('svg', { viewBox: '0 0 24 24', 'aria-hidden': 'true' }, s('path', { d: 'M6 6l12 12M18 6L6 18' }));
  }
  return null;
}
