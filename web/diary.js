"use strict";

// Calendar arithmetic uses civil days, independent of the browser's UTC offset and DST.
const Diary = (() => {
  const day = (year, month, date) => Date.UTC(year, month - 1, date) / 86400000;
  const date = number => new Date(number * 86400000);
  const today = (now = new Date()) => day(now.getFullYear(), now.getMonth() + 1, now.getDate());
  const average = values => values.length ? values.reduce((a, b) => a + b, 0) / values.length : 0;
  const grades = raw => String(raw).split('/').map(Number).filter(n => n >= 1 && n <= 10);

  function calendar(current) {
    const d = date(current);
    const y = d.getUTCFullYear() - (d.getUTCMonth() < 8 ? 1 : 0);
    const previous = y === 2025;
    const terms = [
      [day(y, 9, 1), previous ? day(y, 11, 1) : day(y, 10, 31)],
      [day(y, 11, previous ? 10 : 9), day(y, 12, 24)],
      [day(y + 1, 1, previous ? 8 : 11), day(y + 1, 3, previous ? 21 : 20)],
      [day(y + 1, 3, previous ? 30 : 29), day(y + 1, 5, 25)]
    ];
    const q = terms.findLastIndex(([start]) => start <= current);
    let [start, end] = terms[q];
    let phase = 'quarter';
    if (current > end) {
      start = end + 1;
      end = (terms[q + 1]?.[0] ?? day(y + 1, 9, 1)) - 1;
      phase = ['autumn', 'winter', 'spring', 'summer'][q];
      if (q === 3) {
        const campEnd = day(y + 1, 6, 5);
        if (current <= campEnd) { phase = 'camp'; end = campEnd; }
        else start = campEnd + 1;
      }
    }
    return { terms, q, phase, start, end, current, remaining: end - current + Number(phase !== 'quarter'),
      progress: (current - start + 1) / (end - start + 1) };
  }

  function weeks(cal, q) {
    const [start, end] = cal.terms[q];
    let base = Math.max(start, Math.min(end, cal.current));
    if (base === start && (base + 3) % 7 >= 5) base += 7 - (base + 3) % 7;
    const monday = base - (base + 3) % 7;
    return Scholar.demo.weeks.map((week, offset) => week.map(([weekday, rows]) => {
      const day = monday - offset * 7 + weekday;
      const lessons = rows.map(([subject, hw, mark, test, links], i) => ({
        id: `${day}-${i}`, n: i + 1, day, subject, hw: hw.replace('$qNum', q + 1),
        mark: day <= cal.current ? mark : null, test, links
      }));
      return { day, lessons };
    }).filter(({day}) => day >= start && day <= end)).filter(week => week.length);
  }

  function nextSchoolDay(cal, days) {
    const next = days.find(d => d.day > cal.current && d.lessons.length);
    if (next) return next;
    const weekday = (cal.current + 3) % 7;
    const monday = cal.current + 7 - weekday;
    if (cal.phase !== 'quarter' || weekday < 4 || monday > cal.end) return null;
    // Preview the next timetable, keeping its grades out of the current week's results.
    const [preview] = weeks({...cal, current:monday},cal.q)[0];
    return {day:monday, lessons:preview.lessons.map(row=>({...row, mark:null}))};
  }

  function summary(weeks) {
    const subjects = new Map(), points = [], feed = [];
    const days = weeks.flat().sort((a, b) => a.day - b.day);
    const gpa = () => average(Array.from(subjects.values(), s => average(s.grades)).filter(Boolean));
    for (const { day, lessons } of days) {
      const marks = [];
      for (const lesson of lessons) {
        const { subject, mark } = lesson;
        if (!subjects.has(subject)) subjects.set(subject, { subject, grades: [], raw: [] });
        if (!mark) continue;
        const row = subjects.get(subject);
        const values = grades(mark);
        if (values.length) {
          row.raw.push(mark);
          row.grades.push(...values);
          marks.push(mark);
          feed.push(lesson);
        }
      }
      if (marks.length) points.push({ day, average: gpa(), marks: marks.join(', ') });
    }
    const rows = Array.from(subjects.values(), row => ({...row, average: average(row.grades)}));
    rows.sort((a,b) => a.subject < b.subject ? -1 : a.subject > b.subject ? 1 : 0);
    feed.sort((a,b) => b.day - a.day || a.n - b.n);
    return { rows, points, days, feed, gpa: gpa(), risk: rows.filter(x => x.grades.length < 3) };
  }

  function report(current, cal) {
    const firstTermComplete = cal.current >= cal.terms[0][1];
    const forecastQuarter = cal.q === 0 && firstTermComplete ? null : cal.q;
    const rows = Object.entries(Scholar.demo.terms).map(([subject, mark]) => {
      const quarter = [firstTermComplete ? Number(mark) : 0, 0, 0, 0];
      if (forecastQuarter !== null) {
        quarter[forecastQuarter] = Math.round(current.rows.find(x => x.subject === subject)?.average || 0);
      }
      return { subject, quarter, year: Math.round(average(quarter.filter(Boolean))) };
    });
    return { rows, forecastQuarter, gpa: average(rows.map(r => r.year).filter(Boolean)) };
  }

  function tens(values, goal) {
    const threshold = goal - 0.5;
    if (values.length && average(values) >= threshold) return 0;
    return Math.max(1, Math.ceil((threshold * values.length - values.reduce((x, y) => x + y, 0)) / (10 - threshold)));
  }

  return { day, date, today, calendar, weeks, nextSchoolDay, summary, report, grades, average, tens };
})();
