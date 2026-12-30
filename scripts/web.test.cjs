const {test} = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const vm = require('node:vm');

const read = name => fs.readFileSync(path.join(__dirname, '..', 'web', name), 'utf8');
const context = vm.createContext({});
const [S,D] = vm.runInContext(read('resources.js')+'\n'+read('diary.js')+'\n[Scholar,Diary]',context);
const winter = D.calendar(D.day(2026,12,30));

test('School breaks and the grade 10 camp use inclusive local dates', () => {
  assert.equal(winter.phase,'winter');
  assert.equal(winter.remaining,12);
  assert.equal(winter.q,1);
  for (const [y,m,d,phase,q] of [[2026,1,8,'quarter',2],[2026,5,25,'quarter',3],
    [2026,6,5,'camp',3],[2026,6,6,'summer',3],[2026,11,8,'autumn',0],
    [2026,11,9,'quarter',1],[2027,1,10,'winter',1],[2027,1,11,'quarter',2],
    [2027,3,21,'spring',2],[2027,3,29,'quarter',3]]) {
    const cal=D.calendar(D.day(y,m,d));
    assert.equal(cal.phase,phase);
    assert.equal(cal.q,q);
  }
});

test('All demo weeks fall within the chosen quarter; holidays never claim lessons today', () => {
  for(let current=D.day(2025,9,1);current<D.day(2028,9,1);current++) {
    const cal=D.calendar(current);
    for(const [q,[start,end]] of cal.terms.entries()) {
      const weeks=D.weeks(cal,q);
      assert.ok(weeks.length>=1 && weeks.length<=4);
      const days=weeks.flat();
      assert.ok(days.every(x=>x.day>=start && x.day<=end && x.lessons.length>0));
      assert.ok(days.every(x=>x.day<=current || x.lessons.every(row=>row.mark===null)));
      assert.equal(new Set(days.map(x=>x.day)).size,days.length);
      if(cal.phase!=='quarter') assert.ok(days.every(x=>x.day!==current));
    }
  }
  const weeks=D.weeks(winter,1);
  assert.equal(weeks[0][0].day,D.day(2026,12,21));
  assert.equal(weeks[2][0].day,D.day(2026,12,7));
  assert.notEqual(weeks[0][0].lessons[0].id,weeks[1][0].lessons[0].id);
});

test('Weekday homework keeps the same ID but marks and absences start on the lesson date', () => {
  const monday=D.calendar(D.day(2026,11,9));
  const tuesday=D.calendar(monday.current+1);
  const data=D.summary(D.weeks(monday,monday.q));
  const next=D.nextSchoolDay(monday,data.days);
  const actual=D.weeks(tuesday,tuesday.q)[0][1];
  assert.equal(next.day,tuesday.current);
  assert.deepEqual(structuredClone(next.lessons),structuredClone(actual.lessons).map(r=>({...r,mark:null})));
  assert.ok(next.lessons.some(row=>row.test && row.hw));
  assert.equal(actual.lessons.map(row=>row.mark).join(','),'8,,7,н,');
  assert.equal(data.feed.map(row=>row.mark).join(','),'8,7,8,9,7');
  assert.equal(data.gpa,7.8);
  assert.equal(data.points.length,1);
  assert.equal(data.points[0].day,monday.current);
  const future=D.summary(D.weeks(monday,2));
  assert.equal(future.feed.length+future.points.length+future.gpa,0);
});

test('First-term forecasts use only available grades until the last day of the term', () => {
  const report = day => {
    const cal=D.calendar(day);
    return D.report(D.summary(D.weeks(cal,cal.q)),cal);
  };
  const start=report(D.day(2025,9,1));
  assert.equal(start.forecastQuarter,0);
  assert.equal(start.rows.filter(r=>r.year).length,5);
  assert.equal(start.gpa,7.8);
  assert.equal(start.rows.find(r=>r.subject==='Математика').quarter[0],8);
  for(const end of [D.day(2025,11,1),D.day(2026,10,31)]) {
    assert.equal(report(end-1).forecastQuarter,0);
    assert.equal(report(end).forecastQuarter,null);
    assert.ok(report(end).rows.every(r=>r.quarter[0]===Number(S.demo.terms[r.subject])));
    assert.deepEqual(report(end),report(end+1));
  }
});

test('Weekend homework previews Monday without future marks or crossing holidays', () => {
  const next = current => {
    const cal = D.calendar(current);
    return D.nextSchoolDay(cal, D.summary(D.weeks(cal,cal.q)).days);
  };
  const monday = D.day(2026,12,21);
  const actual = D.weeks(D.calendar(monday),1)[0][0];
  for (const offset of [1,2,3]) {
    const preview = next(monday-offset);
    assert.equal(preview.day,monday);
    assert.deepEqual(structuredClone(preview.lessons), structuredClone(actual.lessons).map(r=>({...r,mark:null})));
  }
  assert.equal(next(monday-4).day,monday-3);
  for (const day of [D.day(2026,10,30),D.day(2026,12,26),D.day(2027,1,10),D.day(2027,5,28)]) {
    assert.equal(next(day),null);
  }
});

test('Subject averages, double marks, annual forecasts and graph agree', () => {
  const data=D.summary(D.weeks(winter,1));
  assert.equal(data.rows.length,15);
  assert.equal(data.rows.find(x=>x.subject==='Русский язык').grades.join(','),'9,9,8,7');
  assert.equal(data.risk.find(x=>x.subject==='Биология').grades.length,2);
  assert.ok(!data.feed.some(x=>x.mark==='н'));
  assert.ok(data.feed.every((x,i,feed)=>!i || feed[i-1].day>x.day || feed[i-1].n<x.n));
  const weeks=D.weeks(winter,1);
  assert.deepEqual([1,2,3,4].map(n=>D.summary(weeks.slice(0,n)).gpa.toFixed(2)),['7.75','8.71','8.82','8.88']);
  assert.equal(data.gpa.toFixed(2),'8.88');
  assert.equal(data.points.at(-1).average,data.gpa);
  const report=D.report(data,winter);
  assert.equal(report.forecastQuarter,1);
  assert.equal(report.gpa.toFixed(2),'8.87');
  assert.equal(report.rows.find(x=>x.subject==='Английский язык').quarter.join(','),'9,9,0,0');
  assert.equal(D.grades('н').length,0);
  assert.equal(D.tens([9,10],10),0);
  assert.equal(D.tens([9],10),1);
  assert.equal(D.tens([8],10),3);
  assert.equal(D.tens([],10),1);
});

test('The site ships local resources and both links use the same release', () => {
  const html=read('index.html');
  for(const [,file] of html.matchAll(/(?:src|href)="([^"#:]+)"/g)) assert.ok(read(file).length>0);
  for(const icon of JSON.parse(read('manifest.webmanifest')).icons) assert.ok(read(icon.src));
  assert.equal(S.palettes.length,8);
  assert.equal(S.demo.news.length,3);
  const app=read('app.js');
  assert.match(app,/releases\/download\/v\$\{Scholar\.version\}\/Scholar-v\$\{Scholar\.version\}\.apk/);
  assert.match(app,/releases\/latest/);
  assert.equal(app.match(/href="\$\{downloadUrl\}"/g).length,2);
  assert.ok(!html.includes('password'));
});

test('Small text and grade colors are legible on light and dark surfaces', () => {
  function luminance(hex) {
    const rgb=hex.match(/../g).map(x=>parseInt(x,16)/255).map(x=>x<=.04045?x/12.92:((x+.055)/1.055)**2.4);
    return .2126*rgb[0]+.7152*rgb[1]+.0722*rgb[2];
  }
  function check(a,b) {
    const x=luminance(a), y=luminance(b);
    assert.ok((Math.max(x,y)+.05)/(Math.min(x,y)+.05)>=4.5,`${a} on ${b}`);
  }
  for(const p of S.palettes) {
    check(p.lightPrimary,'ffffff');
    check(p.darkPrimary,'1c1c1e');
    check(p.lightPrimary,p.lightContainer);
    check(p.darkPrimary,p.darkContainer);
    check('d7e7ff',p.darkContainer);
    check(p.darkPrimary,p.darkOnPrimary||'06111e');
  }
  const css=read('styles.css');
  const selected = css.match(/--selected:#([a-f0-9]{6});/)[1];
  check('ffffff',selected);
  check('606064','e5e5ea');
  check('b4b4bc','2c2c2e');
  const fills = [...css.matchAll(/^\.g\d \{ --badge-fill:#(\w{6});/gm)];
  assert.equal(fills.length,5);
  for(const [,ink] of fills) check(ink,'ffffff');
  const darkMarks = [...css.matchAll(/^\[data-theme=dark\] [^\n{]*\.g\d[^\n{]*\{ --ink:#(\w{6});/gm)];
  assert.equal(darkMarks.length,4);
  for(const [,ink] of darkMarks) check(ink,'1c1c1e');
  for(const [ink,surface] of [['155f2a','ffffff'],['a60015','ffffff'],['64d988','1c1c1e'],
      ['7f1d1d','ffe6e5'],['ffd6d3','3d161a']]) {
    check(ink,surface);
  }
});
