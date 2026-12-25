"use strict";
/* Scholar Web — demo client mirroring the Android app's information
   architecture (Home / Diary / Report Card / Subjects / Profile).
   schools.by exposes no CORS API, so this web build ships demo data;
   the native Android app performs the real portal login. */

const $ = (s, r) => (r || document).querySelector(s);
const $$ = (s, r) => Array.from((r || document).querySelectorAll(s));

const I18N = {
  ru: {
    skip: "Перейти к содержимому", demo: "Демо-режим", nav_label: "Навигация",
    tab_home: "Главная", tab_diary: "Дневник", tab_report: "Табель",
    tab_subjects: "Предметы", tab_profile: "Профиль",
    sidebar_foot: "Зимнее обновление · iOS 27 Liquid Glass",
    today: "Сегодня", quarter_gpa: "Средний балл четверти",
    marks_feed: "Последние отметки", this_week: "Эта неделя",
    prev_week: "Предыдущая неделя", next_week: "Следующая неделя",
    subject: "Предмет", year: "Год",
    forecast_target: "Цель четверти", forecast_hint: "Сколько десяток понадобится, чтобы достичь цели.",
    appearance: "Оформление", theme: "Тема", theme_system: "Авто",
    theme_light: "Светлая", theme_dark: "Тёмная", language: "Язык",
    snowfall: "Снегопад", reduce_motion: "Уменьшить движение", high_contrast: "Высокий контраст",
    about_web: "О веб-версии",
    about_web_text: "Веб-приложение работает на iPhone, iPad, Mac и ПК. Оно показывает демо-данные: портал schools.by не предоставляет публичный CORS API, поэтому настоящий вход выполняется в Android-приложении Scholar.",
    profile_demo_note: "Демо-ученица · 9 «Б» класс",
    home_subtitle: "9 «Б» класс · гимназия №27, Минск",
    hw_label: "Отметить домашнее задание выполненным",
    hw_done: "Домашнее задание выполнено",
    forecast_reached: "Цель уже достигнута",
    forecast_need: "Понадобится отметок «10»:",
    winter_title_upcoming: "С наступающим Новым годом!",
    winter_title_arrived: "С Новым годом!",
    winter_title_break: "Зимние каникулы!",
    winter_subtitle: "Пусть новый год радует отличными отметками и лёгкой учёбой.",
    lessons_word: "урока"
  },
  be: {
    skip: "Перайсці да зместу", demo: "Дэма-рэжым", nav_label: "Навігацыя",
    tab_home: "Галоўная", tab_diary: "Дзённік", tab_report: "Табель",
    tab_subjects: "Прадметы", tab_profile: "Профіль",
    sidebar_foot: "Зімовае абнаўленне · iOS 27 Liquid Glass",
    today: "Сёння", quarter_gpa: "Сярэдні бал чвэрці",
    marks_feed: "Апошнія адзнакі", this_week: "Гэты тыдзень",
    prev_week: "Папярэдні тыдзень", next_week: "Наступны тыдзень",
    subject: "Прадмет", year: "Год",
    forecast_target: "Мэта чвэрці", forecast_hint: "Колькі дзясятак спатрэбіцца, каб дасягнуць мэты.",
    appearance: "Афармленне", theme: "Тэма", theme_system: "Аута",
    theme_light: "Светлая", theme_dark: "Цёмная", language: "Мова",
    snowfall: "Снегапад", reduce_motion: "Паменшыць рух", high_contrast: "Высокі кантраст",
    about_web: "Пра вэб-версію",
    about_web_text: "Вэб-праграма працуе на iPhone, iPad, Mac і ПК. Яна паказвае дэма-даныя: партал schools.by не прадастаўляе публічны CORS API, таму сапраўдны ўваход выконваецца ў Android-праграме Scholar.",
    profile_demo_note: "Дэма-вучаніца · 9 «Б» клас",
    home_subtitle: "9 «Б» клас · гімназія №27, Мінск",
    hw_label: "Адзначыць дамашняе заданне выкананым",
    hw_done: "Дамашняе заданне выканана",
    forecast_reached: "Мэта ўжо дасягнута",
    forecast_need: "Спатрэбіцца адзнак «10»:",
    winter_title_upcoming: "З надыходзячым Новым годам!",
    winter_title_arrived: "З Новым годам!",
    winter_title_break: "Зімовыя канікулы!",
    winter_subtitle: "Няхай новы год радуе выдатнымі адзнакамі і лёгкай вучобай.",
    lessons_word: "урока"
  },
  en: {
    skip: "Skip to content", demo: "Demo mode", nav_label: "Navigation",
    tab_home: "Home", tab_diary: "Diary", tab_report: "Report Card",
    tab_subjects: "Subjects", tab_profile: "Profile",
    sidebar_foot: "Winter update · iOS 27 Liquid Glass",
    today: "Today", quarter_gpa: "Quarter average",
    marks_feed: "Recent marks", this_week: "This week",
    prev_week: "Previous week", next_week: "Next week",
    subject: "Subject", year: "Year",
    forecast_target: "Quarter target", forecast_hint: "How many 10s you need to reach the target.",
    appearance: "Appearance", theme: "Theme", theme_system: "Auto",
    theme_light: "Light", theme_dark: "Dark", language: "Language",
    snowfall: "Snowfall", reduce_motion: "Reduce Motion", high_contrast: "High Contrast",
    about_web: "About the web app",
    about_web_text: "This web app runs on iPhone, iPad, Mac and PC. It shows demo data: schools.by offers no public CORS API, so the real sign-in happens in the native Android Scholar app.",
    profile_demo_note: "Demo student · Grade 9B",
    home_subtitle: "Grade 9B · Gymnasium №27, Minsk",
    hw_label: "Mark homework as done",
    hw_done: "Homework done",
    forecast_reached: "Target already reached",
    forecast_need: "Marks of 10 needed:",
    winter_title_upcoming: "Happy Holidays!",
    winter_title_arrived: "Happy New Year!",
    winter_title_break: "Winter Break!",
    winter_subtitle: "Wishing you great marks and an inspiring new year.",
    lessons_word: "lessons"
  }
};

const SUBJECTS = [
  { id: "math", names: { ru: "Математика", be: "Матэматыка", en: "Mathematics" }, hw: "§ 12 · № 3–7", marks: [9, 9, 8, 10, 9, 8], q: [9, 9, 8, null, 9] },
  { id: "rus", names: { ru: "Русский язык", be: "Руская мова", en: "Russian" }, hw: "§ 21 · упр. 4", marks: [8, 7, 8, 9, 8], q: [8, 8, 8, null, 8] },
  { id: "bel", names: { ru: "Беларуская мова", be: "Беларуская мова", en: "Belarusian" }, hw: "§ 9 · практыкаванне 2", marks: [9, 10, 9, 9], q: [9, 9, 9, null, 9] },
  { id: "eng", names: { ru: "Английский язык", be: "Англійская мова", en: "English" }, hw: "Unit 5 · Ex. 3", marks: [10, 9, 10, 9, 10], q: [10, 9, 10, null, 10] },
  { id: "hist", names: { ru: "История", be: "Гісторыя", en: "History" }, hw: "§ 14 · карта", marks: [8, 8, 7], q: [8, 8, 8, null, 8] },
  { id: "phys", names: { ru: "Физика", be: "Фізіка", en: "Physics" }, hw: "§ 18 · задача 5", marks: [7, 8, 8, 9], q: [8, 8, 8, null, 8] },
  { id: "chem", names: { ru: "Химия", be: "Хімія", en: "Chemistry" }, hw: "§ 11 · формулы", marks: [9, 8], q: [9, 9, null, null, null] },
  { id: "bio", names: { ru: "Биология", be: "Біялогія", en: "Biology" }, hw: "§ 16 · рисунок", marks: [10, 9, 9, 10], q: [10, 9, 10, null, 10] }
];
const byId = Object.fromEntries(SUBJECTS.map((s) => [s.id, s]));
const WEEK_TEMPLATE = [
  ["math", "rus", "eng", "phys", "hist"],
  ["bel", "math", "chem", "rus", "eng"],
  ["math", "eng", "rus", "bio", "phys"],
  ["hist", "math", "bel", "chem", "rus"],
  ["eng", "phys", "math", "rus", "bio"]
];

const store = {
  get(k, d) { try { const v = localStorage.getItem(k); return v == null ? d : JSON.parse(v); } catch (e) { return d; } },
  set(k, v) { try { localStorage.setItem(k, JSON.stringify(v)); } catch (e) { /* private mode */ } }
};

const settings = Object.assign(
  { theme: "system", lang: "ru", snow: true, reduceMotion: false, highContrast: false },
  store.get("scholar-web-settings-v1", {})
);
let homeworkDone = new Set(store.get("scholar-web-homework-v1", []));
let weekOffset = 0;
let targetMark = 9;

const tr = (k) => (I18N[settings.lang] && I18N[settings.lang][k]) || I18N.ru[k] || k;
const locale = () => ({ ru: "ru-RU", be: "be-BY", en: "en-US" })[settings.lang] || "ru-RU";
const fmtNum = (v) => v.toFixed(1).replace(".", settings.lang === "en" ? "." : ",");

function el(tag, cls, text) {
  const n = document.createElement(tag);
  if (cls) n.className = cls;
  if (text != null) n.textContent = text;
  return n;
}
function hash(s) { let h = 0; for (let i = 0; i < s.length; i++) h = (h * 31 + s.charCodeAt(i)) | 0; return Math.abs(h); }
function mondayOf(d) { const x = new Date(d); x.setHours(0, 0, 0, 0); const day = (x.getDay() + 6) % 7; x.setDate(x.getDate() - day); return x; }
function addDays(d, n) { const x = new Date(d); x.setDate(x.getDate() + n); return x; }
function iso(d) { return d.toISOString().slice(0, 10); }

/* ---------- plural helpers (ru/be/en day-count phrases) ---------- */
function dayForms(n) {
  if (settings.lang === "en") return n === 1 ? "day" : "days";
  if (n % 10 === 1 && n % 100 !== 11) return settings.lang === "be" ? "дзень" : "день";
  if (n % 10 >= 2 && n % 10 <= 4 && (n % 100 < 12 || n % 100 > 14)) return settings.lang === "be" ? "дні" : "дня";
  return settings.lang === "be" ? "дзён" : "дней";
}
function countdownNewYear(n) {
  if (settings.lang === "en") return `${n} ${dayForms(n)} until New Year`;
  if (settings.lang === "be") return `Да Новага года ${n} ${dayForms(n)}`;
  const verb = (n % 10 === 1 && n % 100 !== 11) ? "остался" : "осталось";
  return `До Нового года ${verb} ${n} ${dayForms(n)}`;
}
function breakRemaining(n) {
  if (settings.lang === "en") return `${n} ${dayForms(n)} left of winter break`;
  if (settings.lang === "be") return `Да канца зімовых канікул ${n} ${dayForms(n)}`;
  const verb = (n % 10 === 1 && n % 100 !== 11) ? "остался" : "осталось";
  return `До конца зимних каникул ${verb} ${n} ${dayForms(n)}`;
}

/* ---------- winter season (mirrors Android: Dec 20 – Jan 10) ---------- */
function winterInfo(now) {
  const m = now.getMonth(); const d = now.getDate();
  const season = (m === 11 && d >= 20) || (m === 0 && d <= 10);
  const arrived = m === 0 && d <= 10;
  const onBreak = (m === 11 && d >= 25) || (m === 0 && d <= 10); // РБ winter break
  let ny = new Date(now.getFullYear(), 0, 1); ny.setHours(0, 0, 0, 0);
  if (now > ny) ny = new Date(now.getFullYear() + 1, 0, 1);
  const daysToNY = Math.round((ny - new Date(now.getFullYear(), now.getMonth(), now.getDate())) / 86400000);
  const breakEnd = m === 11 ? new Date(now.getFullYear() + 1, 0, 11) : new Date(now.getFullYear(), 0, 11);
  const breakDays = Math.max(0, Math.round((breakEnd - now.setHours(0, 0, 0, 0)) / 86400000));
  return { season, arrived, onBreak, daysToNY, breakDays };
}

function renderWinter() {
  const card = $("#winter-card");
  const w = winterInfo(new Date());
  card.hidden = !w.season;
  if (!w.season) return;
  $("#winter-title").textContent = w.arrived ? tr("winter_title_arrived")
    : w.onBreak ? tr("winter_title_break") : tr("winter_title_upcoming");
  $("#winter-text").textContent = w.onBreak ? breakRemaining(w.breakDays)
    : (!w.arrived && w.daysToNY >= 1 && w.daysToNY <= 31) ? countdownNewYear(w.daysToNY)
    : tr("winter_subtitle");
}

/* ---------- demo week ---------- */
function lessonsForDay(date) {
  const dow = (date.getDay() + 6) % 7; // Mon=0
  const template = WEEK_TEMPLATE[Math.min(dow, 4)];
  return template.map((sid, i) => {
    const h = hash(iso(date) + sid);
    const mark = h % 3 === 0 ? 7 + (h % 4) : null;
    return { num: i + 1, subject: byId[sid], hw: byId[sid].hw, mark };
  });
}
function markClass(m) { return m >= 9 ? "mark-high" : m >= 7 ? "mark-mid" : m >= 5 ? "mark-low" : "mark-bad"; }

function lessonRow(dateISO, lesson) {
  const li = el("li");
  li.appendChild(el("span", "lesson-num", String(lesson.num)));
  const mid = el("span", "lesson-name");
  mid.appendChild(document.createTextNode(lesson.subject.names[settings.lang] || lesson.subject.names.ru));
  mid.appendChild(el("span", "lesson-homework", lesson.hw));
  li.appendChild(mid);
  if (lesson.mark != null) li.appendChild(el("span", "mark-badge " + markClass(lesson.mark), String(lesson.mark)));
  return { li, mid };
}

function renderHome() {
  $("#home-subtitle").textContent = tr("home_subtitle");
  const today = new Date();
  const dow = (today.getDay() + 6) % 7;
  const effective = dow <= 4 ? today : addDays(mondayOf(today), 4);
  const list = $("#today-lessons");
  list.replaceChildren();
  const lessons = lessonsForDay(effective);
  lessons.forEach((l) => list.appendChild(lessonRow(iso(effective), l).li));
  const all = SUBJECTS.flatMap((s) => s.marks);
  const avg = all.reduce((a, b) => a + b, 0) / all.length;
  $("#home-gpa").textContent = fmtNum(avg);
  const w = winterInfo(new Date());
  $("#home-calendar-status").textContent = w.onBreak ? breakRemaining(w.breakDays)
    : w.season ? countdownNewYear(w.daysToNY) : "";
  const feed = $("#marks-feed");
  feed.replaceChildren();
  SUBJECTS.flatMap((s) => s.marks.map((m) => ({ s, m }))).slice(-6).reverse().forEach(({ s, m }) => {
    const li = el("li");
    li.appendChild(el("span", "lesson-num", ""));
    const name = el("span", "lesson-name", s.names[settings.lang] || s.names.ru);
    li.appendChild(name);
    li.appendChild(el("span", "mark-badge " + markClass(m), String(m)));
    feed.appendChild(li);
  });
  renderWinter();
}

function renderDiary() {
  const monday = addDays(mondayOf(new Date()), weekOffset * 7);
  const sunday = addDays(monday, 6);
  const fmt = new Intl.DateTimeFormat(locale(), { day: "numeric", month: "long" });
  $("#week-label").textContent = `${fmt.format(monday)} — ${fmt.format(sunday)}`;
  const wrap = $("#diary-days");
  wrap.replaceChildren();
  const dayFmt = new Intl.DateTimeFormat(locale(), { weekday: "long", day: "numeric", month: "long" });
  for (let i = 0; i < 5; i++) {
    const date = addDays(monday, i);
    const dateISO = iso(date);
    const card = el("article", "card day-card");
    const h = el("h3");
    const label = dayFmt.format(date);
    h.appendChild(document.createTextNode(label.charAt(0).toUpperCase() + label.slice(1)));
    card.appendChild(h);
    const ul = el("ul", "lesson-list");
    lessonsForDay(date).forEach((lesson, idx) => {
      const key = `${dateISO}-${lesson.subject.id}-${idx}`;
      const { li, mid } = lessonRow(dateISO, lesson);
      const btn = el("button", "hw-check");
      btn.type = "button";
      btn.textContent = homeworkDone.has(key) ? "✓" : "";
      btn.setAttribute("aria-pressed", homeworkDone.has(key) ? "true" : "false");
      btn.setAttribute("aria-label", homeworkDone.has(key) ? tr("hw_done") : tr("hw_label"));
      btn.addEventListener("click", () => {
        if (homeworkDone.has(key)) homeworkDone.delete(key); else homeworkDone.add(key);
        store.set("scholar-web-homework-v1", Array.from(homeworkDone));
        btn.textContent = homeworkDone.has(key) ? "✓" : "";
        btn.setAttribute("aria-pressed", homeworkDone.has(key) ? "true" : "false");
        btn.setAttribute("aria-label", homeworkDone.has(key) ? tr("hw_done") : tr("hw_label"));
      });
      li.insertBefore(btn, mid);
      ul.appendChild(li);
    });
    card.appendChild(ul);
    wrap.appendChild(card);
  }
}

function renderReport() {
  const body = $("#report-body");
  body.replaceChildren();
  SUBJECTS.forEach((s) => {
    const trEl = el("tr");
    trEl.appendChild(el("td", null, s.names[settings.lang] || s.names.ru));
    s.q.forEach((v) => trEl.appendChild(el("td", null, v == null ? "—" : String(v))));
    body.appendChild(trEl);
  });
}

function neededTens(marks, target) {
  const threshold = target - 0.5;
  const n = marks.length; const sum = marks.reduce((a, b) => a + b, 0);
  if (n > 0 && sum / n >= threshold) return 0;
  if (10 <= threshold) return null;
  return Math.max(1, Math.ceil((threshold * n - sum) / (10 - threshold)));
}

function renderSubjects() {
  const wrap = $("#subject-cards");
  wrap.replaceChildren();
  SUBJECTS.forEach((s) => {
    const avg = s.marks.reduce((a, b) => a + b, 0) / s.marks.length;
    const card = el("article", "card subject-card");
    card.appendChild(el("h3", null, s.names[settings.lang] || s.names.ru));
    card.appendChild(el("span", "subject-avg", fmtNum(avg)));
    const meter = el("div", "meter");
    const fill = el("i");
    fill.style.width = `${Math.round((avg / 10) * 100)}%`;
    meter.appendChild(fill);
    card.appendChild(meter);
    const need = neededTens(s.marks, targetMark);
    const advice = need === 0 ? tr("forecast_reached")
      : need == null ? "—" : `${tr("forecast_need")} ${need}×10`;
    card.appendChild(el("p", "muted", advice));
    wrap.appendChild(card);
  });
}

function renderAll() { renderHome(); renderDiary(); renderReport(); renderSubjects(); }

/* ---------- i18n apply ---------- */
function applyI18n() {
  document.documentElement.lang = settings.lang === "be" ? "be" : settings.lang;
  $$("[data-i18n]").forEach((n) => { n.textContent = tr(n.dataset.i18n); });
  $$("[data-i18n-aria]").forEach((n) => { n.setAttribute("aria-label", tr(n.dataset.i18nAria)); });
  $$("#lang-segment button").forEach((b) => b.setAttribute("aria-pressed", b.dataset.langValue === settings.lang ? "true" : "false"));
}

/* ---------- settings ---------- */
function saveSettings() { store.set("scholar-web-settings-v1", settings); }
function applySettings() {
  const root = document.documentElement;
  if (settings.theme === "system") root.removeAttribute("data-theme");
  else root.setAttribute("data-theme", settings.theme);
  $$("#theme-segment button").forEach((b) => b.setAttribute("aria-pressed", b.dataset.themeValue === settings.theme ? "true" : "false"));
  const sysReduce = window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const effReduce = settings.reduceMotion || sysReduce;
  root.classList.toggle("reduce-motion", settings.reduceMotion);
  root.classList.toggle("high-contrast", settings.highContrast);
  $("#snow-switch").setAttribute("aria-checked", settings.snow ? "true" : "false");
  $("#motion-switch").setAttribute("aria-checked", settings.reduceMotion ? "true" : "false");
  $("#contrast-switch").setAttribute("aria-checked", settings.highContrast ? "true" : "false");
  snowEnabled = settings.snow && !effReduce;
}

/* ---------- snowfall (paused under Reduce Motion / hidden tab) ---------- */
let snowEnabled = true;
(function initSnow() {
  const canvas = $("#snow");
  const ctx = canvas.getContext("2d");
  let flakes = [];
  function resize() {
    canvas.width = window.innerWidth; canvas.height = window.innerHeight;
    const count = Math.min(90, Math.round(window.innerWidth / 14));
    flakes = Array.from({ length: count }, () => ({
      x: Math.random() * canvas.width, y: Math.random() * canvas.height,
      r: 1 + Math.random() * 2.1, s: 0.35 + Math.random() * 0.9,
      drift: Math.random() * Math.PI * 2, a: 0.25 + Math.random() * 0.4
    }));
  }
  resize();
  window.addEventListener("resize", resize);
  let last = 0;
  function frame(t) {
    requestAnimationFrame(frame);
    if (!snowEnabled || document.hidden) { ctx.clearRect(0, 0, canvas.width, canvas.height); return; }
    if (t - last < 33) return;
    last = t;
    const dark = window.matchMedia("(prefers-color-scheme: dark)").matches || document.documentElement.getAttribute("data-theme") === "dark";
    ctx.clearRect(0, 0, canvas.width, canvas.height);
    ctx.fillStyle = dark ? "rgba(255,255,255,0.85)" : "rgba(0,102,204,0.55)";
    flakes.forEach((f) => {
      f.y += f.s; f.drift += 0.01; f.x += Math.sin(f.drift) * 0.4;
      if (f.y > canvas.height + 4) { f.y = -4; f.x = Math.random() * canvas.width; }
      ctx.globalAlpha = f.a;
      ctx.beginPath(); ctx.arc(f.x, f.y, f.r, 0, Math.PI * 2); ctx.fill();
    });
    ctx.globalAlpha = 1;
  }
  requestAnimationFrame(frame);
})();

/* ---------- wiring ---------- */
function setSwitch(id, on, apply) {
  $(id).addEventListener("click", () => { apply(!on()); });
}
function bind() {
  $$("[data-tab]").forEach((btn) => btn.addEventListener("click", () => {
    const tab = btn.dataset.tab;
    $$("[data-tab]").forEach((b) => {
      if (b.dataset.tab === tab) b.setAttribute("aria-current", "page");
      else b.removeAttribute("aria-current");
    });
    $$(".view").forEach((v) => { v.hidden = v.id !== `view-${tab}`; });
    window.scrollTo({ top: 0, behavior: "auto" });
  }));
  $("#week-prev").addEventListener("click", () => { weekOffset -= 1; renderDiary(); });
  $("#week-next").addEventListener("click", () => { weekOffset += 1; renderDiary(); });
  $("#week-today").addEventListener("click", () => { weekOffset = 0; renderDiary(); });
  $$("#target-segment button").forEach((b) => b.addEventListener("click", () => {
    targetMark = Number(b.dataset.target);
    $$("#target-segment button").forEach((x) => x.setAttribute("aria-pressed", x === b ? "true" : "false"));
    renderSubjects();
  }));
  $$("#theme-segment button").forEach((b) => b.addEventListener("click", () => {
    settings.theme = b.dataset.themeValue; saveSettings(); applySettings();
  }));
  $$("#lang-segment button").forEach((b) => b.addEventListener("click", () => {
    settings.lang = b.dataset.langValue; saveSettings(); applyI18n(); applySettings(); renderAll();
  }));
  setSwitch("#snow-switch", () => settings.snow, (v) => { settings.snow = v; saveSettings(); applySettings(); });
  setSwitch("#motion-switch", () => settings.reduceMotion, (v) => { settings.reduceMotion = v; saveSettings(); applySettings(); });
  setSwitch("#contrast-switch", () => settings.highContrast, (v) => { settings.highContrast = v; saveSettings(); applySettings(); });
}

applyI18n();
applySettings();
bind();
renderAll();
setInterval(renderWinter, 60000);
