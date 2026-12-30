"use strict";

const $ = (selector, parent = document) => parent.querySelector(selector);
const all = (selector, parent = document) => [...parent.querySelectorAll(selector)];
const root = document.documentElement;
const dialog = $('dialog');
const main = $('main');
const repo = 'https://github.com/MaKZPRoYouTube/schoolsby-pro';
// The site can go live before its APK. Only Pages can confirm the public release at build time.
const apkPublished = root.dataset.apk === Scholar.version;
const downloadUrl = apkPublished
  ? `${repo}/releases/download/v${Scholar.version}/Scholar-v${Scholar.version}.apk`
  : `${repo}/releases/latest`;
const tabs = ['home', 'diary', 'report', 'subjects', 'profile'];
const tabIcons = ['Home', 'CalendarMonth', 'TableChart', 'Assessment', 'Person'];
const languages = ['system', 'ru', 'be', 'en'];
const themes = ['system', 'light', 'dark'];
const media = {
  dark: matchMedia('(prefers-color-scheme: dark)'),
  motion: matchMedia('(prefers-reduced-motion: reduce)'),
  solid: matchMedia('(prefers-reduced-transparency: reduce)'),
  contrast: matchMedia('(prefers-contrast: more)')
};
const copy = {
  ru: ['Перейти к содержимому','Разделы','Скачать для Android','Четверть','Сортировка','Задание','Уменьшить движение','Снег зимой','Сбросить демо','Удалить отметки о выполнении заданий и вернуть исходное оформление?','Демоданные обновлены','О приложении'],
  be: ['Перайсці да змесціва','Раздзелы','Спампаваць для Android','Чвэрць','Сартаванне','Заданне','Паменшыць рух','Снег зімой','Скінуць дэма','Выдаліць пазнакі выкананых заданняў і аднавіць зыходнае афармленне?','Дэмаданыя абноўлены','Пра праграму'],
  en: ['Skip to content','Sections','Download for Android','Quarter','Sort by','Homework','Reduce motion','Winter snow','Reset demo','Clear completed homework and restore the original appearance?','Demo data refreshed','About Scholar']
};
const storage = {
  read(key, fallback) { try { return JSON.parse(localStorage.getItem(key)) ?? fallback; } catch { return fallback; } },
  save(key, value) { try { localStorage.setItem(key, JSON.stringify(value)); } catch { /* Private browsing */ } }
};
const defaults = { theme:'system', lang:'system', accent:0, style:0, clarity:50, snow:true,
  reduceMotion:false, power:false, highContrast:false, solid:false };
// Durations of 0 → 1 Float transitions from rest, measured with Compose TargetBasedAnimation.
const motion = {pill:296, press:266, travel:340};
const settingsKey = 'scholar-web-settings-v1', hwKey = 'scholar-web-homework-v1';
const prefs = {...defaults, ...storage.read(settingsKey, {})};
if (!themes.includes(prefs.theme)) prefs.theme = 'system';
if (!languages.includes(prefs.lang)) prefs.lang = 'system';
if (!Number.isInteger(prefs.accent) || !Scholar.palettes[prefs.accent]) prefs.accent = 0;
if (![0,1,2,3].includes(prefs.style)) prefs.style = 0;
prefs.clarity = Math.max(0, Math.min(100, Number(prefs.clarity) || 0));
const cached = storage.read(hwKey, []);
const completed = new Set(Array.isArray(cached) ? cached : []);
let cal = Diary.calendar(Diary.today());
const state = { tab:'home', diary:cal.q, subjects:cal.q, week:0, sort:0, expanded:false, offsets:{} };
let lang, text, reduced, dark, sim, toastTimer;
const t = (key, ...args) => {
  const resource = Scholar.strings[lang][key];
  const value = typeof resource === 'string' ? resource :
    resource[new Intl.PluralRules(lang).select(args.at(-1))] || resource.other;
  return value.replace(/%(?:(\d+)\$)?[ds]/g, (_, i) => args[(i || 1) - 1]);
};
const fmt = n => n ? n.toLocaleString(lang, {minimumFractionDigits:2, maximumFractionDigits:2}) : '—';
const short = day => Diary.date(day).toISOString().slice(5,10).split('-').reverse().join('.');
const long = day => {
  const s = Diary.date(day).toLocaleDateString(lang, {weekday:'long', day:'numeric', month:'long', timeZone:'UTC'});
  return s[0].toLocaleUpperCase(lang) + s.slice(1);
};
const icon = name => `<svg aria-hidden="true" viewBox="0 0 24 24">${Scholar.icons[name].map(d => `<path d="${d}"/>`).join('')}</svg>`;
const attrs = value => String(value).replaceAll('&','&amp;').replaceAll('"','&quot;').replaceAll('<','&lt;');
const button = (action, label, cls = 'tinted', extra = '') => `<button type="button" data-do="${action}" class="${cls}" ${extra}>${label}</button>`;
const round = (action, name, label, disabled = false) => button(action,icon(name),'round',
  `aria-label="${attrs(label)}" title="${attrs(label)}" ${disabled ? 'disabled' : ''}`);
const download = () => `<a class="primary" href="${downloadUrl}">${text[2]}${apkPublished ? ' · '+Scholar.version : ''}</a>`;
const isWinter = () => (Diary.date(cal.current).getUTCMonth() === 11 && Diary.date(cal.current).getUTCDate() >= 20) ||
  (Diary.date(cal.current).getUTCMonth() === 0 && Diary.date(cal.current).getUTCDate() <= 10);

function appearance() {
  const systemLanguage = navigator.languages.map(locale=>locale.split('-')[0]).find(code=>Object.hasOwn(copy,code));
  lang = prefs.lang === 'system' ? (systemLanguage || 'ru') : prefs.lang;
  text = copy[lang];
  root.lang = lang;
  dark = prefs.theme === 'system' ? media.dark.matches : prefs.theme === 'dark';
  reduced = prefs.power || prefs.reduceMotion || media.motion.matches;
  root.dataset.theme = dark ? 'dark' : 'light';
  root.dataset.style = prefs.style;
  root.classList.toggle('reduced', reduced);
  root.classList.toggle('contrast', prefs.highContrast || media.contrast.matches);
  root.classList.toggle('solid', prefs.solid || reduced || media.solid.matches || root.classList.contains('contrast'));
  $('meta[name=theme-color]').content = dark ? '#000000' : '#f2f2f7';
  const p = Scholar.palettes[prefs.accent];
  const mode = root.dataset.theme;
  root.style.setProperty('--primary','#' + p[mode+'Primary']);
  root.style.setProperty('--container','#' + p[mode+'Container']);
  root.style.setProperty('--inverse', '#' + (p[mode+'OnPrimary'] || (dark?'06111E':'FFFFFF')));
  root.style.setProperty('--clarity', prefs.clarity / 100);
  const snow = $('.snow');
  const show = prefs.snow && !reduced && isWinter();
  if (!show) snow.replaceChildren();
  else if (!snow.childElementCount) snow.innerHTML = Array.from({length:28},(_,i) =>
    `<i style="left:${(i*37)%100}%;--size:${2.8+i%9*.55}px;--drift:${1.2+i%6*.44}vw;opacity:${.14+i%8*.025};animation-delay:-${i*2.3}s;animation-duration:${18/(.55+i%11*.075)}s"></i>`).join('');
  if (reduced) document.getAnimations().forEach(anim => anim.cancel());
}

const gradeBand = n => n >= 9 ? 9 : n >= 7 ? 7 : n >= 5 ? 5 : n >= 3 ? 3 : n ? 1 : 0;
function grade(raw, forecast = false) {
  if (!raw) return '<span class="mark blank">—</span>';
  const n = Math.round(Diary.average(Diary.grades(raw)));
  const name = n ? raw : t('mark_absent_short');
  return `<span class="mark g${gradeBand(n)}${forecast ? ' forecast' : ''}">${forecast ? `<span class="sr">${t('report_forecast_hint')} </span>` : ''}${name}</span>`;
}
function segments(key, label, options, selected, values = options.map((_,i) => i)) {
  return `<div class="segments" role="group" aria-label="${attrs(label)}" style="--count:${options.length};--slot:${values.indexOf(selected)}">
    ${options.map((name,i) => button(`pick:${key}:${values[i]}`,name,'segment',`aria-pressed="${values[i] === selected}"`)).join('')}</div>`;
}
const quarters = () => segments(state.tab, text[3], [1,2,3,4].map(n => `<span class="full">${t('cal_quarter_label', n)}</span><span class="digit" aria-hidden="true">${n}</span>`),state[state.tab]);

function calendarCard() {
  const { phase, start, end, progress, q, remaining } = cal;
  const quarter = phase === 'quarter', camp = phase === 'camp';
  const title = quarter ? t('cal_quarter_label',q+1) : camp ? t('cal_camp_10_title') : t('cal_holiday_'+phase);
  const detail = quarter ? (remaining ? t('cal_days_to_quarter_end',q+1,remaining) : t('cal_quarter_last_day',q+1)) :
    camp ? t('cal_camp_10_desc',short(end)) : t('cal_days_to_new_quarter',(q+1)%4+1,remaining);
  const january = Diary.date(cal.current).getUTCMonth() === 0;
  return `<section class="card accent calendar"><div class="spread"><div class="inline"><span class="tile">${icon(camp?'School':'CalendarToday')}</span>
    <div><h2>${title}</h2><small>${detail}</small></div></div><span class="chip">${short(start)}–${short(end)}</span></div>
    <progress aria-label="${attrs(title)}" value="${progress}"></progress>
    ${quarter && q===3?`<small class="camp">${t('cal_camp_10_upcoming')}</small>`:''}</section>` +
    (isWinter() ? `<section class="card accent winter"><div class="garland" aria-hidden="true">${'<i></i>'.repeat(14)}</div>
    <div class="inline"><span class="tile" aria-hidden="true"><svg viewBox="0 0 20 20">${Array.from({length:6},(_,i)=>`<path transform="rotate(${i*60} 10 10)" d="M10 10H18.4 M17.1 8.6L15.2 10L17.1 11.4"/>`).join('')}</svg></span><div>
    <h3>${t(january ? 'new_year_title_arrived' : phase === 'winter' ? 'winter_break_title' : 'new_year_title_upcoming')}</h3>
    <small>${phase === 'winter' ? t('winter_break_remaining',remaining) : january ? t('new_year_subtitle') : t('new_year_countdown',32-Diary.date(cal.current).getUTCDate())}</small></div></div></section>` : '');
}

function chart(points) {
  const name = t('chart_quarter_trend');
  if (points.length < 2) return `<h3>${name}</h3><small class="chart empty">${t('chart_need_more_points')}</small>`;
  const delta = points.at(-1).average - points.at(-2).average;
  const data = points.map(p => p.average);
  const min = Math.max(1,Math.min(...data)-.35), max = Math.min(10,Math.max(...data)+.35);
  const coords = data.map((n,i) => [10+280*i/(data.length-1),92-84*(n-min)/Math.max(.5,max-min)]);
  const curve = coords.reduce((d,[x,y],i) => {
    if (!i) return `M${x} ${y}`;
    const [a,b] = coords[i-1], mid = (x+a)/2;
    return `${d}C${mid} ${b} ${mid} ${y} ${x} ${y}`;
  },'');
  const index = points.length-1;
  return `<div class="spread"><h3>${name}</h3>${Math.abs(delta)>=.005 ? `<b class="chip ${delta>0?'ok':'error'}">${delta>0?'+':''}${fmt(delta)}</b>`:''}</div>
    <div class="chart"><output for="point"></output><div class="plot">
    <svg aria-hidden="true" viewBox="0 0 300 100" preserveAspectRatio="none">
      <defs><linearGradient id="wash" x2="0" y2="1"><stop stop-color="currentColor" stop-opacity=".23"/><stop offset="1" stop-color="currentColor" stop-opacity="0"/></linearGradient></defs>
      <path d="M10 29H290M10 50H290M10 71H290" stroke="var(--line)" stroke-width="1" opacity=".45" stroke-dasharray="6 6"/>
      <path d="${curve}L290 100H10Z" fill="url(#wash)" stroke="none"/><path d="${curve}" stroke-width="2.5" vector-effect="non-scaling-stroke"/>
      ${coords.map(([x,y])=>`<circle cx="${x}" cy="${y}" r="2"/>`).join('')}</svg>
      <input id="point" type="range" min="0" max="${index}" value="${index}" aria-label="${name}"></div>
      <div class="spread"><small>${short(points[0].day)}</small><small>${short(points[index].day)}</small></div></div>`;
}
function highlightPoint() {
  const input = $('#point');
  if (!input) return;
  const p = currentSummary().points[Number(input.value)];
  const label = t('chart_point_tooltip',short(p.day),fmt(p.average),p.marks);
  $('.chart output').textContent = label;
  input.setAttribute('aria-valuetext',label);
  all('.plot circle').forEach((el,i) => el.classList.toggle('selected',i === Number(input.value)));
}
const currentSummary = () => Diary.summary(Diary.weeks(cal,state.tab === 'subjects' ? state.subjects : cal.q));
function overview(data, home) {
  const badge = data.gpa ? grade(Math.round(data.gpa)) : '';
  const trailing = home ? button('tab:subjects',badge+icon('KeyboardArrowRight'),'inline jump',`aria-label="${t('tab_subjects')}"`) :
    badge && `<div class="jump">${badge}</div>`;
  return `<section class="card overview ${home?'':'accent'}"><div class="spread">
    <div><small>${t('home_quarter_gpa')}</small>${gpa(data.gpa)}
      ${home?'':`<small>${t('report_subjects_count',data.rows.length)}</small>${button('refresh',icon('Refresh')+t('subjects_sync_all'))}`}</div>
    ${trailing}</div>
    ${data.points.length ? '<hr>'+chart(data.points) : ''}</section>` + (data.risk.length ? `<section class="card warning"><h3 class="inline">${icon('WarningAmber')}${t('home_at_risk_title')}</h3>
    <small>${t('home_at_risk_subtitle')}</small><ul>${data.risk.map(x=>`<li>${x.subject}: ${x.grades.length}/3</li>`).join('')}</ul></section>` : '');
}

function lessons(rows, progress = false) {
  const done = rows.filter(r => completed.has(r.id)).length;
  return `<section class="card list">${progress?`<small class="progress">${t('home_hw_progress',done,rows.length)}</small>`:''}${rows.map(row => {
    const label = attrs(`${text[5]}: ${row.subject}, ${long(row.day)}, ${row.hw}`);
    return `<div class="lesson"><b class="number">${row.n}</b><div class="description"><h3>${row.subject}</h3>
      <small class="hw">${icon('MenuBook')}${row.hw}</small>${row.test?`<small class="error">${t('diary_test_badge')}</small>`:''}
      ${row.links.map(link=>`<a href="${link}" target="_blank" rel="noreferrer">${t('diary_link')} ${icon('OpenInNew')}</a>`).join('')}</div>
      ${button('hw:'+row.id,icon('Check'),'check',`role="checkbox" aria-checked="${completed.has(row.id)}" aria-label="${label}"`)}${row.mark?grade(row.mark):''}</div>`;
  }).join('')}</section>`;
}
function home() {
  const data = currentSummary();
  const day = data.days.find(x => x.day === cal.current);
  const next = Diary.nextSchoolDay(cal,data.days);
  const heading = (key,entry) => `<h2>${button('tab:diary',`<span>${t(key)}</span>
    <small class="inline">${entry?long(entry.day):''}${icon('KeyboardArrowRight')}</small>`,'spread day-link')}</h2>`;
  return calendarCard()+overview(data,true)+heading('home_today_title',day)+
    (day ? lessons(day.lessons,true) : `<small class="card">${t('home_no_lessons_today')}</small>`) + heading('home_tomorrow_title',next)+
    (next ? lessons(next.lessons,true) : `<small class="card">${t('home_no_hw_tomorrow')}</small>`) +
    `<h2>${t('home_marks_title')}</h2><section class="card list">
      ${data.feed.length ? '' : `<small>${t('home_no_marks_yet')}</small>`}
      ${data.feed.slice(0,state.expanded?undefined:5).map(r =>
      `<div class="lesson"><div class="description"><h3>${r.subject}</h3><small>${long(r.day)}</small></div>${grade(r.mark)}</div>`).join('')}
      ${data.feed.length>5?button('expand',state.expanded?t('home_marks_hide'):t('home_marks_show_rest',data.feed.length-5),'link',`aria-expanded="${state.expanded}"`):''}</section>`;
}
function diary() {
  const weeks = Diary.weeks(cal,state.diary);
  state.week = Math.min(state.week, weeks.length-1);
  const week = weeks[state.week];
  const back = state.week || state.diary !== cal.q;
  const range = `${short(week[0].day)} – ${short(week.at(-1).day)}`;
  const rows = week.flatMap(d=>d.lessons);
  const tests = rows.filter(r=>r.test&&!r.mark);
  const absences = rows.filter(r=>/^[нn]$/i.test(r.mark)).length;
  return quarters()+`<div class="week glass">${round('prev','KeyboardArrowLeft',t('diary_prev_week'),state.week === weeks.length-1)}
    ${back ? button('current',range+`<small>${t('diary_back_to_current')}</small>`) : `<strong>${range}</strong>`}
    ${round('next','KeyboardArrowRight',t('diary_next_week'),!state.week)}</div>
    <div class="spread card meta"><span class="inline ${state.week?'ok':''}">${icon(state.week?'CheckCircle':'Schedule')}${t(state.week?'diary_signed':'diary_not_signed')}</span>
    <span>${t('diary_absences',absences,0)}</span></div>` +
    (tests.length?`<div class="card warning inline">${icon('WarningAmber')}<div><h3>${t('diary_upcoming_tests')}</h3><small>${tests.map(r=>r.subject).join(', ')}</small></div></div>`:'')+
    week.map(d=>`<div class="spread day"><h2>${long(d.day)}</h2><small>${t('diary_lessons_count',d.lessons.length)}</small></div>${lessons(d.lessons)}`).join('');
}
function report() {
  const data = Diary.report(currentSummary(),cal);
  const cell = (key,n,forecast) => `<div class="cell"><small>${t(key)}</small>${grade(n,forecast)}</div>`;
  return `<section class="card accent spread annual"><div><small>${t(data.gpa?'report_avg':'home_quarter_gpa')}</small>${gpa(data.gpa)}
    <small>${t('report_subjects_count',data.rows.length)}</small></div><span class="chip inline">${grade(9,true)}${t('report_forecast_legend')}</span></section>`+
    data.rows.sort((a,b)=>a.subject.localeCompare(b.subject,lang)).map(r=>`<section class="card"><h3>${r.subject}</h3><div class="cells">${r.quarter.map((n,i)=>cell('report_q'+(i+1),n,i===data.forecastQuarter)).join('')}
      ${cell(r.year?'report_year_forecast':'report_year',r.year,true)}</div>${r.subject.includes('ДПЮ')?`<small>${t('report_dpy_camp_note')}</small>`:''}</section>`).join('');
}
function subjects() {
  const data = currentSummary();
  const rows = [...data.rows].sort([(a,b)=>a.subject.localeCompare(b.subject,lang),
    (a,b)=>(a.average||11)-(b.average||11), (a,b)=>Math.min(3,a.grades.length)-Math.min(3,b.grades.length)][state.sort]);
  return quarters()+segments('sort',text[4],['alpha','gpa_asc','risk'].map(k=>t('subjects_sort_'+k)),state.sort)+overview(data,false)+
    rows.map(r => `<section class="card subject"><div class="spread"><h2>${r.subject}</h2>${r.average ? `<small class="inline">${t('report_forecast_hint')}${r.grades.length<3?` (${t('mark_not_attested')})`:''} ${grade(Math.round(r.average),true)}</small>`:''}</div>
    <div class="status"><b>${fmt(r.average)}</b>${r.grades.length>=3?`<small class="inline ok">${icon('CheckCircle')}${t('subjects_attested')}</small>`:
      `<small class="error">${t('subjects_need_marks',3-r.grades.length)}</small>`}${Math.abs(r.average%1-.5)<=.06?`<small class="chip">${t('subjects_borderline')}</small>`:''}</div>
    <div class="marks">${r.raw.map(n=>grade(n)).join('')}</div>
    ${button('simulate:'+data.rows.indexOf(r),icon('Calculate')+t('subjects_open_simulator'),'tinted wide')}</section>`).join('');
}

function profile() {
  const user = Scholar.demo.profile;
  const toggle = (key, label, detail, name) => `<div class="setting"><span class="tile">${icon(name)}</span><div><h3>${label}</h3>${detail?`<small>${detail}</small>`:''}</div>
    ${button('toggle:'+key,'','switch',`role="switch" aria-checked="${Boolean(prefs[key])}" aria-label="${attrs(label)}"`)}</div>`;
  const p = Scholar.palettes[prefs.accent];
  const local = lang[0].toUpperCase()+lang[1];
  return `<section class="card user"><div class="inline"><span class="avatar">${user.PUPIL_NAME[0]}</span><div><h2>${user.PUPIL_NAME}</h2>
    <b>${user.CLASS_NAME}</b><small>${t('profile_id_label',user.PUPIL_ID)}</small></div>${round('refresh','Refresh',t('common_refresh'))}</div><hr>
    <div class="inline"><span class="tile">${icon('School')}</span><div>${user.SCHOOL_NAME}<small>demo.schools.by</small></div></div>
    <small class="notice">${t('cal_camp_10_upcoming')}</small></section>
    ${button('news',`<span class="tile">${icon('Newspaper')}</span>${t('home_news_btn')}${icon('KeyboardArrowRight')}`,'card news')}
    <h2>${t('settings_appearance')}</h2><section class="card settings">
    <div class="spread preview"><div><small>${t('settings_preview')}</small><b>${p[local]} ’${p.year%100}</b></div>
    <div class="marks">${[10,'9/7',6,'н'].map(n=>grade(n)).join('')}</div></div>
    <h3>${t('settings_theme')}</h3>${segments('theme',t('settings_theme'),themes.map(k=>t('theme_'+k)),prefs.theme,themes)}
    <div class="spread accents"><h3>${t('settings_accent')}</h3><small>${t('settings_accent_pantone')}</small></div>
    <div class="swatches" role="group" aria-label="${t('settings_accent')}">${Scholar.palettes.map((palette,i) =>
      button('pick:accent:'+i,`<span style="--light:#${palette.lightPrimary};--dark:#${palette.darkPrimary}">${i===prefs.accent?icon('Check'):''}</span>${palette[local]}<small>${palette.year}</small>`,
        'swatch',`aria-pressed="${i===prefs.accent}"`)).join('')}</div>
    <h3>${t('settings_mark_style')}</h3>${segments('style',t('settings_mark_style'),['glass','vivid','ring','classic'].map(s=>t('mark_style_'+s)),prefs.style)}
    ${toggle('power',t('settings_power_saving'),t('settings_power_saving_desc'),'BatterySaver')}
    <label class="slider">${t('settings_glass_clarity')}<small>${t('settings_glass_clarity_desc')}</small>
    <input id="clarity" type="range" value="${prefs.clarity}" min="0" max="100" aria-label="${t('settings_glass_clarity')}"></label>
    ${toggle('solid',t('settings_reduce_transparency'),t('settings_reduce_transparency_desc'),'VisibilityOff')}
    ${toggle('highContrast',t('settings_increase_contrast'),t('settings_increase_contrast_desc'),'LightMode')}
    ${toggle('reduceMotion',text[6],'','PlayArrow')}${toggle('snow',text[7],'','CalendarToday')}</section>
    <h2>${t('settings_language')}</h2><section class="card">${segments('lang',t('settings_language'),[t('settings_language_system'),'Русский','Беларуская','English'],prefs.lang,languages)}</section>
    <section class="card"><h2>${text[11]}</h2><p>${t('demo_mode_active_desc')}</p>${download()}
    <a class="link" href="${repo}">GitHub ${icon('OpenInNew')}</a></section>${button('resetDemo',text[8],'error card')}`;
}

function sheet(title, body) {
  const top = dialog.scrollTop;
  const focus = document.activeElement.dataset.do;
  dialog.innerHTML = `<div class="grabber" aria-hidden="true"></div><div class="sheet-heading spread"><h2 id="sheet-title">${title}</h2>${round('close','Close',t('common_close'))}</div>${body}`;
  if (!dialog.open) {
    dialog.showModal();
    dialog.scrollTop = 0;
    animate(dialog, { transform:'translateY(18%)' });
  } else {
    dialog.scrollTop = top;
    const next = all('button', dialog).find(b=>b.dataset.do === focus && !b.disabled);
    (next || $('[data-do="done"]',dialog) || $('button',dialog)).focus({preventScroll:true});
  }
}
const liveGrades = () => sim.row.grades.filter((_,i) => !sim.excluded.has(i)).concat(sim.added);
function simulation() {
  const { row, added, excluded } = sim;
  const values = liveGrades(), now = Diary.average(values);
  const previous = $('.before-after>div:last-child .gpa',dialog)?.dataset.value;
  const result = (label,n,count) => {
    const changed = label==='sim_becomes', delta = n-row.average, absent=t('mark_not_attested');
    const mark = !n ? absent : count>=3 ? Math.round(n) : `${Math.round(n)} (${absent}${changed?': -'+(3-count):''})`;
    return `<div><small>${t(label)}</small>${gpa(n)}
      ${changed && n && row.average && Math.abs(delta)>=.005 ? `<small class="delta ${delta>0?'ok':'error'}">${delta>0?'+':''}${fmt(delta)}</small>`:''}
      <small class="${changed?(count<3?'error':'outcome g'+gradeBand(Math.round(n))):''}">${t('sim_outcome',mark)}</small></div>`;
  };
  const goals = [...new Set([Math.max(4,Math.min(10,Math.round(row.average)+1)),10])];
  sheet(t('sim_title',row.subject),`<div class="before-after" aria-live="polite">${result('sim_was',row.average,row.grades.length)}${result('sim_becomes',now,values.length)}</div>
    <small>${t('sim_tap_to_toggle')}</small><div class="marks">${row.grades.map((n,i) =>
      button('exclude:'+i,grade(n),'original',`aria-pressed="${!excluded.has(i)}" aria-label="${n} · ${t(excluded.has(i)?'sim_excluded':'sim_included')}"`)).join('')}
    ${added.map((n,i)=>button('remove:'+i,grade('+'+n),'added',`aria-label="${t('sim_remove')} ${n}"`)).join('')}</div>
    <div class="actions">${goals.map(goal=>{
      const count = Diary.tens(values,goal);
      return button('goal:'+goal,`${t('sim_goal_title',goal)} ${count?`(+${count}×10)`:'✓'}`,'tinted',count?'':'disabled');
    }).join('')}</div><h3>${t('sim_add_mark')}</h3><div class="palette">${Array.from({length:10},(_,i)=>
      button('add:'+(10-i),grade(10-i),'add',`aria-label="${t('sim_add_mark')} ${10-i}"`)).join('')}</div>
    <div class="actions">${button('clear',icon('Refresh')+t('common_reset'))}${button('done',icon('Close')+t('common_done'),'primary')}</div>`);
  animateGpa($('.before-after>div:last-child .gpa',dialog),previous);
}

// Announce only the settled value, even while the visible digits are changing.
const gpa = value => `<strong class="gpa" data-value="${value}"><span class="sr">${fmt(value)}</span><span aria-hidden="true">${fmt(value)}</span></strong>`;
function animateGpa(node, previous) {
  if (!node || reduced || !Number(previous)) return;
  const start = Number(previous), goal = Number(node.dataset.value);
  if (start===goal || !goal) return;
  const digits = node.lastElementChild, time = performance.now();
  function tick(now) {
    if (!node.isConnected) return;
    const t = Math.max(0,now-time);
    if (reduced || t>=motion.travel) { digits.textContent=fmt(goal); return; }
    const x = Math.sqrt(380)*t/1000;
    digits.textContent=fmt(goal+(start-goal)*(1+x)*Math.exp(-x));
    requestAnimationFrame(tick);
  }
  tick(time);
}

// Unit-mass spring response, sampled from the same damping and stiffness as Compose.
function spring(ratio, stiffness, duration) {
  const w = Math.sqrt(stiffness), b = Math.sqrt(1-ratio*ratio);
  const values = Array.from({length:41},(_,i)=> {
    const x = w * duration * i / 40000;
    const distance = b ? Math.cos(b*x)+ratio*Math.sin(b*x)/b : 1+x;
    return i===40 ? 1 : +(1-Math.exp(-ratio*x)*distance).toFixed(5);
  });
  return `linear(${values.join(',')})`;
}
for (const [key,ratio,k] of [['travel',1,380],['pill',.84,440],['press',.82,560]]) {
  const easing = spring(ratio,k,motion[key]);
  root.style.setProperty('--'+key+'-time',motion[key]+'ms');
  if (CSS.supports('animation-timing-function', easing)) root.style.setProperty('--'+key,easing);
}
function animate(target, from) {
  if (!reduced) target.animate([{...from,opacity:0},{transform:'none',opacity:1}],
    {duration:motion.travel,easing:getComputedStyle(root).getPropertyValue('--travel').trim()});
}
const views = {home, diary, report, subjects, profile};
function render(transition = '') {
  const previous = $('.gpa',main)?.dataset.value;
  const focused = document.activeElement.dataset.do;
  const swatchScroll = $('.swatches')?.scrollLeft || 0;
  const point = $('#point')?.value;
  const selected = tabs.indexOf(state.tab);
  const title = t('tab_'+state.tab);
  const hour = new Date().getHours();
  const greeting = t('home_greeting_'+(hour>=5&&hour<12?'morning':hour>=12&&hour<18?'day':'evening'));
  const heading = selected ? t(state.tab+'_title') : `${greeting}, ${Scholar.demo.profile.PUPIL_NAME}`;
  document.title = title+' · Scholar';
  $('#skip').textContent = text[0];
  $('#skip').href = location.href.split('#')[0]+'#content';
  const nav = $('nav');
  nav.setAttribute('aria-label',text[1]);
  if (nav.lang !== lang) {
    nav.lang = lang;
    nav.innerHTML = tabs.map((key,i)=>button('tab:'+key,icon(tabIcons[i])+`<span>${t('tab_'+key)}</span>`,'tab',
      `aria-label="${t('tab_'+key)}" data-tab="${key}" title="${t('tab_'+key)}"`)).join('');
  }
  nav.style.setProperty('--slot',selected);
  all('.tab').forEach((item,i)=>i === selected ? item.setAttribute('aria-current','page') : item.removeAttribute('aria-current'));
  $('header').innerHTML = `<a class="brand glass" href="${downloadUrl}" aria-label="${text[2]}" title="${text[2]}"><img src="icon.svg" width="26" height="26" alt=""><b>Scholar</b><small>Android ↓</small></a>
    <strong class="compact-title glass">${title}</strong>${!selected ? round('news','Newspaper',t('home_news_btn')):''}
    ${selected!==4?round('refresh','Refresh',t('common_refresh')):''}`;
  main.dataset.tab = state.tab;
  const badge = !selected || selected === 4 ? `<span class="chip">${t('demo_mode_badge')}</span>` : '';
  const subtitle = !selected ? `${Scholar.demo.profile.CLASS_NAME} • ${t('home_offline_cache')}` : selected===2 ? t('report_subtitle') : '';
  main.innerHTML = `<div class="title"><h1>${heading}</h1>${badge}${subtitle?`<small>${subtitle}</small>`:''}</div>${views[state.tab]()}`;
  $('footer').innerHTML = `<small>${t('demo_mode_active_desc')}</small>${download()}`;
  if ($('.swatches')) $('.swatches').scrollLeft = swatchScroll;
  if ($('#point') && point && !transition) $('#point').value = point;
  highlightPoint();
  if (!transition) animateGpa($('.gpa',main),previous);
  fitLabels();
  if (transition === 'tab') {
    scrollTo(0,state.offsets[state.tab] || 0);
    animate(main,{transform:'scale(.988)'});
  } else {
    const candidate = all('[data-do]').find(b=>b.dataset.do===focused && !b.disabled);
    if (candidate && document.activeElement !== candidate) candidate.focus({preventScroll:true});
    if (transition) animate(main, {transform:`translateX(${transition==='prev'?'-':''}25%)`});
  }
  scrollChrome();
}

function fitLabels() {
  const rem = parseFloat(getComputedStyle(root).fontSize);
  const insets = getComputedStyle($('.layout'));
  const available = innerHeight-parseFloat(getComputedStyle($('header')).paddingTop)-parseFloat(insets.marginBottom);
  root.classList.toggle('rail',innerWidth>=600 && available>=5*Math.max(56,40+.875*rem)+68);
  for (const group of all('.segments')) {
    group.classList.remove('grid','stack','short');
    const options = all('.segment',group);
    const width = Math.max(...options.map(el=>el.scrollWidth));
    if (options.some(el=>el.scrollWidth>el.clientWidth || ($('.full',el) && $('.full',el).scrollWidth>$('.full',el).clientWidth))) {
      if ($('.digit',group)) group.classList.add('short');
      else group.classList.add(options.length%2===0 && width*2+16<=group.clientWidth ? 'grid':'stack');
    }
  }
  const nav = $('nav');
  nav.classList.remove('compact');
  nav.dataset.caption = $('.tab[aria-current]').title;
  nav.classList.toggle('compact',!root.classList.contains('rail') && all('.tab span').some(s=>s.scrollWidth>s.clientWidth || parseFloat(getComputedStyle(s).lineHeight)>22));
}
function scrollChrome() {
  root.classList.toggle('scrolled',$('.title').getBoundingClientRect().bottom<=$('header').getBoundingClientRect().bottom);
}
function notify(value) {
  clearTimeout(toastTimer);
  $('.toast').textContent = value;
  toastTimer = setTimeout(()=>$('.toast').replaceChildren(),2200);
}
function navigate(tab) {
  if (!tabs.includes(tab)) return;
  if (state.tab===tab) { scrollTo({top:0,behavior:reduced?'instant':'smooth'}); return; }
  state.offsets[state.tab] = scrollY;
  state.tab = tab;
  render('tab');
}
function action(el, thumbX) {
  const [command,key,raw] = el.dataset.do.split(':');
  const index = Number(key);
  switch (command) {
    case 'tab':
      if (state.tab!==key) {
        const next = new URL(location.href);
        next.hash = key;
        history.pushState(null,'',next);
      }
      navigate(key); return;
    case 'pick': {
      const selection = ['theme','lang'].includes(key) ? raw : Number(raw);
      if (['subjects','diary','sort'].includes(key)) {
        if (state[key] === selection) return;
        state[key] = selection;
        if (key === 'diary') state.week=0;
      } else prefs[key] = selection;
      break;
    }
    case 'toggle': prefs[key] = !prefs[key]; break;
    case 'hw': {
      if (completed.has(key)) completed.delete(key); else completed.add(key);
      storage.save(hwKey,[...completed]);
      el.setAttribute('aria-checked',String(completed.has(key)));
      const list = el.closest('.list');
      if ($('.progress',list)) $('.progress',list).textContent = t('home_hw_progress',all('[aria-checked=true]',list).length,all('.check',list).length);
      return;
    }
    case 'expand': state.expanded = !state.expanded; break;
    case 'prev': state.week++; render('prev'); return;
    case 'next': state.week--; render('next'); return;
    case 'current': state.diary=cal.q; state.week=0; render(); $('.week strong').tabIndex=-1; $('.week strong').focus({preventScroll:true}); return;
    case 'refresh': cal=Diary.calendar(Diary.today()); notify(text[10]); break;
    case 'news':
      sheet(t('home_news_btn'),Scholar.demo.news.map(([title,date,snippet,url])=>
        `<article class="card"><small>${date}</small><h3>${title}</h3><p>${snippet}</p><a href="${url}" target="_blank" rel="noreferrer">schools.by ${icon('OpenInNew')}</a></article>`).join('')); return;
    case 'simulate': sim={row:currentSummary().rows[index],excluded:new Set(),added:[]}; simulation(); return;
    case 'exclude': if (sim.excluded.has(index)) sim.excluded.delete(index); else sim.excluded.add(index); simulation(); return;
    case 'add': sim.added.push(index); simulation(); return;
    case 'remove': sim.added.splice(index,1); simulation(); return;
    case 'goal': sim.added.push(...Array(Diary.tens(liveGrades(),index)).fill(10)); simulation(); return;
    case 'clear': sim.added=[]; sim.excluded.clear(); simulation(); return;
    case 'done': case 'close': dialog.close(); return;
    case 'resetDemo': sheet(text[8],`<p>${text[9]}</p><div class="actions">${button('close',t('common_cancel'))}${button('confirm',t('common_reset'),'primary')}</div>`); return;
    case 'confirm':
      dialog.close(); completed.clear(); storage.save(hwKey,[]); Object.assign(prefs,defaults);
      Object.assign(state,{ diary:cal.q,subjects:cal.q,sort:0,week:0,expanded:false,offsets:{} }); break;
  }
  storage.save(settingsKey,prefs);
  const oldThumb = el.closest('.segments')?.querySelector('[aria-pressed=true]')?.getBoundingClientRect();
  const oldSwitch = el.getAttribute('role') === 'switch' ? el.getAttribute('aria-checked') : null;
  const oldTrack = oldSwitch === null ? null : getComputedStyle(el,'::before').backgroundColor;
  appearance();
  render();
  const active = all('button').find(b=>b.dataset.do===el.dataset.do);
  if (active && !reduced && oldThumb) {
    const box = active.getBoundingClientRect();
    active.animate([{transform:`translate(${(thumbX??oldThumb.x)-box.x}px,${oldThumb.y-box.y}px)`},{transform:'none'}],
      {duration:motion.pill,pseudoElement:'::before',easing:getComputedStyle(root).getPropertyValue('--pill').trim()});
  }
  if (active && !reduced && oldSwitch !== null) {
    active.animate([{backgroundColor:oldTrack},{backgroundColor:getComputedStyle(active,'::before').backgroundColor}],
      {duration:180,pseudoElement:'::before',easing:'cubic-bezier(.4,0,.2,1)'});
    active.animate([{transform:`translateX(${oldSwitch==='true'?19:0}px)`},{transform:`translateX(${oldSwitch==='true'?0:19}px)`}],
      {duration:motion.pill,pseudoElement:'::after',easing:getComputedStyle(root).getPropertyValue('--pill').trim()});
    const easing = getComputedStyle(root).getPropertyValue('--press').trim();
    const hold = 280, duration = hold + motion.press;
    active.animate([{scale:'1',easing},{scale:'1.18 1.14',offset:motion.press/duration},
      {scale:'1.18 1.14',offset:hold/duration,easing},{scale:'1'}],{duration,pseudoElement:'::after'});
  }
}
document.addEventListener('click',event=>{
  const el = event.target.closest('[data-do]');
  if (el && !el.disabled) action(el);
  else if (!el && !event.target.closest('a,button,input')) event.target.closest('.subject')?.querySelector('[data-do^="simulate:"]').click();
});
document.addEventListener('input',event=>{
  if (event.target.id === 'point') highlightPoint();
  if (event.target.id === 'clarity') {
    prefs.clarity = Number(event.target.value);
    root.style.setProperty('--clarity',prefs.clarity/100);
    storage.save(settingsKey,prefs);
  }
});
document.addEventListener('keydown',event=>{
  if (event.target.id!=='clarity' || event.altKey || event.metaKey || event.ctrlKey) return;
  const direction = {ArrowLeft:-1,ArrowDown:-1,ArrowRight:1,ArrowUp:1}[event.key];
  if (!direction) return;
  event.preventDefault();
  event.target.valueAsNumber += direction*5;
  event.target.dispatchEvent(new Event('input',{bubbles:true}));
});
document.addEventListener('focusin',({target})=>{
  if (!target.matches(':focus-visible') || target.closest('nav,header,dialog')) return;
  requestAnimationFrame(()=>{
    if (!target.isConnected || target!==document.activeElement) return;
    const box = target.getBoundingClientRect(), nav = $('nav').getBoundingClientRect();
    const top = $('header').getBoundingClientRect().bottom+8;
    const bottom = nav.width>nav.height ? nav.top-10 : innerHeight-10;
    if (box.top<top || box.bottom>bottom) target.scrollIntoView({block:'center',inline:'nearest',behavior:'instant'});
  });
});
// A drag must cross the slop threshold on the control's axis. Keep vertical scrolling native.
let drag;
document.addEventListener('pointerdown',e=>{
  const el = e.target.closest('.tab,.segment');
  if (!el || !e.isPrimary || e.button!==0) return;
  const group = el.parentElement;
  if (group.matches('.grid,.stack')) return;
  const vertical = group.matches('.rail nav');
  const buttons = all('button',group);
  const center = item => {
    const b = item.getBoundingClientRect();
    return vertical ? b.y+b.height/2 : b.x+b.width/2;
  };
  if (buttons.length<2) return;
  const first = center(buttons[0]);
  const step = (center(buttons.at(-1))-first)/(buttons.length-1);
  drag={buttons,group,first,step,x:e.clientX,y:e.clientY,id:e.pointerId,vertical};
});
document.addEventListener('pointermove',e=>{
  if (!drag || e.pointerId!==drag.id) return;
  const dx = Math.abs(e.clientX-drag.x), dy = Math.abs(e.clientY-drag.y);
  if (!drag.locked && Math.max(dx,dy)<8) return;
  if (!drag.locked && (drag.vertical ? dx>dy : dy>dx)) { drag=null; return; }
  const {group,buttons,vertical,first,step} = drag;
  if (!group.isConnected || !step) { drag=null; return; }
  if (!drag.locked) { group.setPointerCapture(e.pointerId); drag.locked=true; }
  const b = group.getBoundingClientRect();
  const inside = vertical ? e.clientX>=b.left-40 && e.clientX<=b.right+40 : e.clientY>=b.top-40 && e.clientY<=b.bottom+40;
  const slot = Math.max(0,Math.min(buttons.length-1,((vertical?e.clientY:e.clientX)-first)/step));
  drag.hit = inside ? buttons[Math.round(slot)] : null;
  group.classList.toggle('scrubbing',inside);
  if (inside) group.style.setProperty('--scrub',slot);
  else group.style.removeProperty('--scrub');
  if (group.matches('nav')) group.dataset.caption=(drag.hit || $('.tab[aria-current]')).title;
  else drag.thumbX=first+(slot-.5)*step;
  buttons.forEach(b=>b.classList.toggle('hovered',b===drag.hit));
});
function endDrag(e) {
  if (!drag || drag.id!==e.pointerId) return;
  const {group,locked,hit,thumbX}=drag; drag=null;
  group.classList.remove('scrubbing');
  group.style.removeProperty('--scrub');
  all('.hovered',group).forEach(el=>el.classList.remove('hovered'));
  if (group.matches('nav')) group.dataset.caption=$('.tab[aria-current]').title;
  if (locked && hit?.isConnected && e.type==='pointerup') action(hit,thumbX);
}
document.addEventListener('pointerup',endDrag);
document.addEventListener('pointercancel',endDrag);
document.addEventListener('lostpointercapture',e=>{ if (drag?.group===e.target) endDrag(e); });

// Only the pinned handle and heading dismiss the sheet. Grades scroll natively.
let sheetDrag;
dialog.addEventListener('pointerdown', e=>{
  if (!e.isPrimary || e.button!==0 || e.target.closest('button') || !e.target.closest('.grabber,.sheet-heading') || root.classList.contains('rail')) return;
  sheetDrag = {id:e.pointerId, start:e.clientY};
  dialog.setPointerCapture(e.pointerId);
});
dialog.addEventListener('pointermove', e=>{
  if (sheetDrag?.id!==e.pointerId || reduced) return;
  dialog.style.transform = `translateY(${Math.max(0,e.clientY-sheetDrag.start)}px)`;
});
function endSheetDrag(e) {
  if (sheetDrag?.id!==e.pointerId) return;
  const dy = e.clientY-sheetDrag.start;
  const from = dialog.style.transform;
  sheetDrag = null;
  dialog.style.removeProperty('transform');
  if (e.type==='pointerup' && dy>Math.min(100,dialog.offsetHeight*.25)) dialog.close();
  else if (!reduced && from) dialog.animate([{transform:from},{transform:'none'}],
    {duration:motion.pill,easing:getComputedStyle(root).getPropertyValue('--pill').trim()});
}
for (const type of ['pointerup','pointercancel','lostpointercapture']) dialog.addEventListener(type,endSheetDrag);
dialog.addEventListener('close',()=>{sim=null; sheetDrag=null; dialog.style.removeProperty('transform');});
for (const m of Object.values(media)) m.addEventListener('change',appearance);
window.addEventListener('languagechange',()=>{appearance();render();});
window.addEventListener('resize',fitLabels);
window.addEventListener('scroll',scrollChrome,{passive:true});
window.addEventListener('popstate',()=>navigate(location.hash.slice(1)||'home'));
history.scrollRestoration='manual';
if (tabs.includes(location.hash.slice(1))) state.tab=location.hash.slice(1);
appearance();
render();
document.fonts.ready.then(fitLabels);
