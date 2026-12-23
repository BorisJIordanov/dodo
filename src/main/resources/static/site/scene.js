// The parking lot in the hero, seen from above. One car arrives, parks, pays and leaves, over and over.

const NS = "http://www.w3.org/2000/svg";
const HEIGHT = 360;
const LANE = 262;
const BAY = { width: 92, depth: 158 };
const PLATE = "CB 4417 KT";
const PAINT = "#ffffff";
const BEAK = "#ffb300";
// Which bays are taken, and by a car of which colour. One bay is always left for our car.
const PARKED = ["#8d99a8", null, "#c23325", "#dfe3e8", "#5a7fd6", null, "#dfe3e8", "#47505d", null, "#8d99a8", "#c23325"];

/** Seconds at which each part of the story ends. */
const STORY = { arrive: 1.6, read: 3.2, lift: 3.9, park: 7, stay: 9.6, out: 12.2, pay: 14.2, leave: 16, rest: 16.8 };

export function drawScene(box, steps) {
  const still = matchMedia("(prefers-reduced-motion: reduce)");
  let scene = build(box);
  let frame = 0;
  let visible = true;

  const start = () => {
    cancelAnimationFrame(frame);
    if (still.matches) {
      show(scene, STORY.read - .3, steps);
      steps.forEach(step => step.classList.remove("now"));
    } else if (visible) {
      frame = requestAnimationFrame(tick);
    }
  };
  const tick = now => {
    show(scene, now / 1000 % STORY.rest, steps);
    frame = requestAnimationFrame(tick);
  };

  new ResizeObserver(() => { scene = build(box); start(); }).observe(box);
  new IntersectionObserver(([entry]) => { visible = entry.isIntersecting; start(); }).observe(box);
  still.addEventListener("change", start);
}

function build(box) {
  const width = Math.max(640, HEIGHT * box.clientWidth / box.clientHeight);
  const gateX = Math.min(215, width * .28);
  const svg = element("svg", { viewBox: `0 0 ${width} ${HEIGHT}`, preserveAspectRatio: "xMidYMid slice" });
  const count = Math.max(1, Math.floor((width - 2 * gateX - 60) / BAY.width));
  const left = (width - count * BAY.width) / 2;
  const target = Math.min(count - 1, Math.floor(count / 2));
  const bayX = index => left + BAY.width * (index + .5);

  for (let i = 0; i <= count; i++) {
    svg.append(element("rect", { x: left + BAY.width * i - 3, y: 0, width: 6, height: BAY.depth, fill: PAINT }));
  }
  for (let i = 0; i < count; i++) {
    const colour = PARKED[i % PARKED.length];
    if (i !== target && colour) {
      const parked = car(colour);
      parked.setAttribute("transform", `translate(${bayX(i)} 72) rotate(-90)`);
      svg.append(parked);
    } else if (i !== target) {
      svg.append(element("text", { x: bayX(i), y: 94, fill: "#69717e", "font-size": 58, "text-anchor": "middle" }, "P"));
    }
  }
  for (let x = gateX + 60; x < width - gateX - 60; x += 74) {
    svg.append(element("rect", { x, y: 338, width: 40, height: 5, fill: "#69717e" }));
  }

  const ours = element("g");
  const body = car(BEAK);
  const tag = plateTag();
  const bill = label("2 ч 10 мин · 6,00 €");
  ours.append(body);
  const entry = gate(gateX);
  const exit = gate(width - gateX);
  svg.append(entry.view, exit.view, ours, tag, bill);
  box.replaceChildren(svg);

  const bay = bayX(target);
  const inward = path(`M -90 ${LANE} H ${gateX - 78}`);
  const toBay = path(`M ${gateX - 78} ${LANE} H ${bay - 78} C ${bay - 18} ${LANE} ${bay} ${LANE - 28} ${bay} ${LANE - 96} V 72`);
  const toExit = path(`M ${bay} 72 V ${LANE - 96} C ${bay} ${LANE - 28} ${bay + 18} ${LANE} ${bay + 78} ${LANE} H ${width - gateX - 78}`);
  const outward = path(`M ${width - gateX - 78} ${LANE} H ${width + 90}`);
  return { ours, tag, bill, entry, exit, inward, toBay, toExit, outward, bay, width };
}

/** Puts everything where it is at the given second of the story. */
function show(scene, second, steps) {
  const part = (from, to) => Math.min(1, Math.max(0, (second - from) / (to - from)));
  let place;
  if (second < STORY.lift) {
    place = along(scene.inward, slowDown(part(0, STORY.arrive)));
  } else if (second < STORY.stay) {
    place = along(scene.toBay, ease(part(STORY.lift, STORY.park)));
  } else if (second < STORY.pay) {
    // It backs out of the bay in one move with the turn. At this size nobody misses the reverse gear.
    place = along(scene.toExit, ease(part(STORY.stay, STORY.out)));
  } else {
    place = along(scene.outward, speedUp(part(STORY.pay, STORY.leave)));
  }
  scene.ours.setAttribute("transform", `translate(${place.x} ${place.y}) rotate(${place.angle})`);

  const reading = second > STORY.arrive && second < STORY.lift;
  const paying = second > STORY.out && second < STORY.pay;
  scene.entry.set(part(STORY.read, STORY.lift) - part(STORY.lift + 1.2, STORY.lift + 1.9), reading && second < STORY.read);
  scene.exit.set(part(STORY.pay - .6, STORY.pay) - part(STORY.leave, STORY.rest), paying && second < STORY.pay - .6);

  appear(scene.tag, reading, Math.max(80, place.x - 26), LANE - 66);
  // Each of the three readings adds a few characters.
  const letters = Math.ceil(PLATE.length * part(STORY.arrive, STORY.read - .5));
  scene.tag.lastChild.textContent = PLATE.slice(0, letters);
  appear(scene.bill, paying, place.x - 58, LANE - 62);

  const step = second < STORY.read ? 0 : second < STORY.park ? 1 : second < STORY.stay ? 2 : 3;
  steps.forEach((item, index) => item.classList.toggle("now", index === step));
}

function appear(view, visible, x, y) {
  view.setAttribute("opacity", visible ? 1 : 0);
  view.setAttribute("transform", `translate(${x} ${y})`);
}

function along(route, share) {
  const length = route.getTotalLength();
  const at = route.getPointAtLength(length * share);
  const behind = route.getPointAtLength(Math.max(0, length * share - 2));
  const ahead = route.getPointAtLength(Math.min(length, length * share + 2));
  return { x: at.x, y: at.y, angle: Math.atan2(ahead.y - behind.y, ahead.x - behind.x) * 180 / Math.PI };
}

const ease = t => t < .5 ? 2 * t * t : 1 - (2 - 2 * t) ** 2 / 2;
const slowDown = t => 1 - (1 - t) ** 2;
const speedUp = t => t * t;

/** A car pointing right, with its middle at 0, 0. */
function car(colour) {
  const view = element("g");
  view.append(
    element("rect", { x: -56, y: -27, width: 112, height: 54, rx: 17, fill: colour }),
    element("path", { d: "M12-21q14 21 0 42l16 3q13-24 0-48z", fill: "#20242b", opacity: .82 }),
    element("path", { d: "M-32-19q-7 19 0 38l-9 3q-9-22 0-44z", fill: "#20242b", opacity: .82 }),
    element("path", { d: "M-27-22H8l-4 5h-28zM-27 22H8l-4-5h-28z", fill: "#20242b", opacity: .6 }),
    element("path", { d: "M52-21l4 9-5 1zM52 21l4-9-5-1z", fill: "#fff" }),
    element("path", { d: "M-55-19v9l3-1v-8zM-55 19v-9l3 1v8z", fill: "#7d1a10" }));
  return view;
}

/** A barrier across the lane, and the camera that watches the cars in front of it. */
function gate(x) {
  const view = element("g");
  const beam = element("path", { d: `M ${x - 6} 186 L ${x - 120} ${LANE - 34} V ${LANE + 34} Z`, fill: BEAK });
  const arm = element("g");
  arm.append(element("rect", { x: x - 5, y: 192, width: 10, height: 138, rx: 5, fill: BEAK }));
  for (let y = 212; y < 320; y += 34) {
    arm.append(element("rect", { x: x - 5, y, width: 10, height: 16, fill: PAINT }));
  }
  view.append(beam, arm,
    element("rect", { x: x - 15, y: 172, width: 30, height: 30, rx: 6, fill: PAINT }),
    element("circle", { cx: x, cy: 187, r: 6, fill: "#20242b" }));
  return {
    view,
    set(open, watching) {
      arm.setAttribute("transform", `rotate(${-84 * ease(Math.max(0, open))} ${x} 187)`);
      beam.setAttribute("opacity", watching ? .32 : 0);
    }
  };
}

function plateTag() {
  const view = element("g");
  view.append(
    element("rect", { x: -74, y: -22, width: 148, height: 38, rx: 6, fill: PAINT }),
    element("path", { d: "M-60-22h-8a6 6 0 0 0-6 6v26a6 6 0 0 0 6 6h8z", fill: "#0a49c4" }),
    element("text", { x: -48, y: 8, "font-size": 31, "letter-spacing": 1.5, fill: "#20242b" }));
  return view;
}

function label(text) {
  const view = element("g");
  view.append(
    element("rect", { x: -106, y: -24, width: 212, height: 40, rx: 6, fill: "#59e0a8" }),
    element("text", { y: 6, "font-size": 29, "text-anchor": "middle", fill: "#20242b" }, text));
  return view;
}

function path(d) {
  return element("path", { d });
}

function element(name, attributes = {}, text) {
  const created = document.createElementNS(NS, name);
  Object.entries(attributes).forEach(([key, value]) => created.setAttribute(key, value));
  if (text) {
    created.textContent = text;
  }
  return created;
}
