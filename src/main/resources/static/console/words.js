// What the server says, in Bulgarian. The API itself speaks English to other programs.

export const SPOT_TYPE = { STANDARD: "Обикновено", EV: "Със зарядно" };
export const PRICING = { NORMAL: "По тарифа", COVERED: "Покрито от абонамент или постоянно място", PENALTY: "Двойна цена, на чуждо място" };
export const SESSION_STATUS = { ACTIVE: "Вътре", AWAITING_PAYMENT: "Чака плащане", PAID: "Платено", CLOSED: "Излязла" };
export const DIRECTION = { ENTRY: "Вход", EXIT: "Изход" };
export const CAMERA_STATE = { OFF: "Изключена", CONNECTING: "Свързва се", WATCHING: "Гледа", FAILED: "Не работи", ENDED: "Видеото свърши" };
export const MATCH = { EXACT: "Точно", CLOSEST: "Най-близък", NONE: "Няма съвпадение" };
export const TARIFF = { HOURLY: "На започнат час", DAILY: "На започнато денонощие", FLAT_RATE: "За целия престой" };
export const BILLING = { FREE: "Безплатно", SUBSCRIPTION: "С абонамент" };
export const ROLE = { DRIVER: "Шофьор", OPERATOR: "Оператор", ADMIN: "Администратор" };
export const SOURCE = {
  WEBCAM: { name: "Уеб камера", address: "Номер на камерата (0 е първата)", example: "0" },
  STREAM: { name: "Телефон или мрежова камера", address: "Връзка към камерата", example: "http://192.168.1.20:8080/video" },
  FILE: { name: "Видео файл", address: "Път до файла на сървъра", example: "C:\\video\\vhod.mp4" },
  YOUTUBE: { name: "YouTube", address: "Връзка към видеото", example: "https://www.youtube.com/watch?v=..." }
};
export const EXIT_RESULT = {
  LEFT: "Платено. Бариерата е вдигната.",
  PAYMENT_DECLINED: "Банката отказа плащането. Колата остава вътре.",
  OPERATOR_NEEDED: "Няма сигурно съвпадение. Избери колата от картата или от списъка."
};

const FIELDS = {
  name: "име", email: "имейл", password: "парола", plate: "номер", rate: "цена", timeZone: "часова зона", code: "код",
  start: "начало", end: "край", months: "месеци", validFrom: "начало на цената", "source.address": "адрес на камерата"
};

/** The first that matches wins. A group in the pattern replaces $1, $2. */
const SENTENCES = [
  [/^Wrong email or password$/, "Грешен имейл или парола."],
  [/^Vehicle (\S+) is already inside$/, "Кола $1 вече е вътре."],
  [/^Vehicle (\S+) already has an owner$/, "Кола $1 вече е записана на друг човек."],
  [/^Vehicle (\S+) has entered again since$/, "Кола $1 е влизала отново след този изход."],
  [/^There is no free spot$/, "Няма свободно място от този вид."],
  [/has no tariff yet$/, "Паркингът още няма тарифа. Администраторът я добавя в „Настройки“."],
  [/^Spot (\S+) is reserved for someone else$/, "Място $1 е запазено за друг."],
  [/^Spot (\S+) is out of service$/, "Място $1 е извън употреба."],
  [/^Spot (\S+) is OCCUPIED/, "Място $1 е заето."],
  [/^Spot (\S+) is /, "Място $1 вече е в друго състояние. Обнови и опитай пак."],
  [/^Zone (.+) already has spot (.+)$/, "В зона $1 вече има място $2."],
  [/already has zone (.+)$/, "Вече има зона $1."],
  [/already has a tariff/, "Паркингът вече има тарифа. Обяви нова цена."],
  [/already has a version starting/, "Вече има цена с това начало."],
  [/^There is already an account with that email$/, "Вече има профил с този имейл."],
  [/^Password must have at least/, "Паролата трябва да е поне 10 знака."],
  [/^Reservation cannot start in the past$/, "Резервацията не може да започва в миналото."],
  [/^Two things are on the same place of the map$/, "Две неща са на едно място в картата."],
  [/^The map has at most/, "Картата може да е най-много 60 реда на 40 колони."],
  [/^Reservation must end after it starts$/, "Краят трябва да е след началото."],
  [/^Reservation is /, "Резервацията вече не е активна."],
  [/^A price change cannot start in the past$/, "Новата цена не може да започва в миналото."],
  [/^Unknown time zone/, "Няма такава часова зона."],
  [/^Plate number is empty$/, "Напиши номер."],
  [/^The charged session is not closed$/, "Таксуваният престой още не е приключил."],
  [/^The car that left must still have an open/, "Колата, която е излязла, трябва още да се води вътре и неплатена."],
  [/^The car entered after that exit$/, "Тази кола е влязла след сбъркания изход."],
  [/^Session is /, "Престоят вече е в друго състояние. Обнови и опитай пак."],
  [/^This contradicts something already saved$/, "Това се застъпва с нещо вече записано, например с друга резервация или абонамент."],
  [/^Somebody else changed this/, "Някой друг току-що промени това. Опитай пак."],
  [/^The bank did not answer/, "Банката не отговори. Опитай пак, никой няма да плати два пъти."],
  [/^This is not a picture$|^The picture is empty$/, "Това не е снимка."],
  [/^A webcam is chosen by its number/, "Уеб камерата се избира с номер, като 0 е първата."],
  [/^A stream needs an http/, "Трябва връзка, която започва с http, https или rtsp."],
  [/^A video file needs its path$/, "Напиши пътя до видео файла."],
  [/^This is not an https link to YouTube$/, "Това не е връзка към YouTube."],
  [/^The current password is wrong$/, "Сегашната парола е грешна."],
  // What the cameras report.
  [/^Entered$/, "Влезе"],
  [/^Left$/, "Излезе"],
  [/^The payment was declined$/, "Банката отказа плащането"],
  [/^No matching car/, "Няма такава кола вътре. Изведи я ръчно."],
  [/^Something went wrong, an operator/, "Нещо се обърка. Довърши ръчно."],
  [/^The source stopped sending pictures$/, "Камерата спря да изпраща картина."],
  [/^The source does not answer$/, "Камерата не отговаря."],
  [/^The pictures cannot be read$/, "Картината не може да се прочете."],
  [/^There is no such video file/, "На сървъра няма такъв видео файл."],
  [/^YouTube links need the program yt-dlp/, "За YouTube на сървъра трябва да е инсталирана програмата yt-dlp."],
  [/^YouTube did not give the video/, "YouTube не даде видеото. Може връзката да е грешна или видеото да е скрито."]
];

export function translate(sentence) {
  const known = SENTENCES.find(([pattern]) => pattern.test(sentence));
  if (!known) return sentence;
  const groups = sentence.match(known[0]);
  return known[1].replace(/\$(\d)/g, (whole, number) => groups[number] ?? whole);
}

export function inBulgarian(problem, status) {
  if (problem.fields && Object.keys(problem.fields).length) {
    return `Провери: ${Object.keys(problem.fields).map(field => FIELDS[field] ?? field).join(", ")}.`;
  }
  if (status === 403) return "Това го прави само администратор.";
  if (status === 404) return "Вече няма такъв запис. Обнови и опитай пак.";
  if (status === 413) return "Файлът е твърде голям.";
  if (problem.detail && !/^Failed to /.test(problem.detail)) return translate(problem.detail);
  return status < 500 ? "Попълненото не е разбрано. Провери го и опитай пак." : "Сървърът не се справи. Опитай пак.";
}
