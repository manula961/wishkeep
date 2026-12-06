const assert = require('node:assert/strict');
const Companion = require('../app/src/main/assets/companion-logic.js');
let count = 0;
function eq(actual, expected) { assert.deepEqual(actual, expected); count++; }
function throws(action) { assert.throws(action); count++; }

// A Sunday-to-Monday boundary must reset both recurring periods at server 04:00.
const before = Date.parse('2026-12-06T19:59:59Z');
const asia = Companion.gameClock('os_asia', before);
eq([asia.dayKey, asia.weekKey, asia.weekday, asia.resetAt], ['2026-12-06', '2026-11-30', 7, before + 1000]);
const monday = Companion.gameClock('asia', before + 1000);
eq([monday.dayKey, monday.weekKey, monday.weekday], ['2026-12-07', '2026-12-07', 1]);
eq(Companion.gameClock('os_cht', before), { ...asia, server: 'tw' });
eq(Companion.gameClock('os_euro', Date.parse('2026-12-07T02:59:59Z')).dayKey, '2026-12-06');
eq(Companion.gameClock('os_euro', Date.parse('2026-12-07T03:00:00Z')).dayKey, '2026-12-07');
eq(Companion.gameClock('os_usa', Date.parse('2026-12-07T08:59:59Z')).dayKey, '2026-12-06');
eq(Companion.gameClock('os_usa', Date.parse('2026-12-07T09:00:00Z')).dayKey, '2026-12-07');
eq(Companion.gameClock('europe', Date.parse('2026-07-12T03:00:00Z')).dayKey, '2026-07-12');
for (const server of ['', 'invalid', '__proto__', 'toString']) eq(Companion.gameClock(server, before), null);
for (const now of [null, '1', NaN, Infinity, -1, 1.5, 4102444800001]) eq(Companion.gameClock('asia', now), null);
for (const recurrence of ['daily', 'weekly', 'once']) {
  const task = { recurrence, doneKey: '' };
  const done = Companion.toggleTask(task, asia);
  eq(Companion.taskDone(done, asia), true);
  eq(Companion.taskDone(done, monday), recurrence === 'once');
  eq(Companion.toggleTask(done, asia).doneKey, '');
  eq(task.doneKey, '');
}
eq(Companion.taskDone({ recurrence: 'once', doneKey: 'once' }, null), true);
throws(() => Companion.toggleTask({ recurrence: 'weekly', doneKey: '' }, null));
eq(Companion.taskDone({ recurrence: 'daily', doneKey: '2026-12-07' }, asia), false);
eq(Companion.completionKey({ recurrence: 'unknown' }, asia), null);

// Saved links cannot be used as a credential clipboard or executable URL.
for (const value of ['javascript:alert(1)', 'http://example.com/', 'https://user:password@example.com/', 'https://example.com:444/', 'https://example.com/?authkey=secret', 'https://example.com/?cookie_token=secret', 'https://example.com/?access_token=secret', 'https://example.com/?signature=secret', 'https://example.com/#ltoken=secret', 'https://example.com/?%61uthkey=secret', 'https://example.com/ bad', 'https://example.com/\n', '', null]) eq(Companion.safeUrl(value), null);
eq(Companion.safeUrl('https://example.com/guide?lang=en-us#team'), 'https://example.com/guide?lang=en-us#team');
eq(Companion.safeUrl('https://wiki.hoyolab.com/pc/genshin/home'), 'https://wiki.hoyolab.com/pc/genshin/home');
for (const tool of Companion.tools) eq(Companion.safeUrl(tool.url), tool.url);
const event = { startAt: before, endAt: before + 60000 };
eq(Companion.eventStatus(event, before - 1), { status: 'upcoming', remaining: 1 });
eq(Companion.eventStatus(event, before), { status: 'active', remaining: 60000 });
eq(Companion.eventStatus(event, before + 60000), { status: 'ended', remaining: 0 });
for (const invalid of [{}, { ...event, startAt: null }, { ...event, endAt: String(event.endAt) }, { ...event, endAt: event.startAt }, { ...event, startAt: NaN }]) eq(Companion.eventStatus(invalid, before).status, 'unknown');

const venti = Companion.catalog('character', 'Venti');
eq(venti.length, 1); eq(venti[0].id, 'venti');
eq(Companion.catalog('character', 'Venti', { element: 'pyro' }).length, 0);
eq(Companion.catalog('character', 'Venti', { rarity: '5', element: 'anemo' }).length, 1);
eq(Companion.catalog('character', '', { owned: new Set(['venti']) }).map(x => x.id), ['venti']);
eq(Companion.catalog('weapon', 'The Catch', { rarity: 4 }).some(x => x.id === 'the_catch'), true);
eq(Companion.materials('character', 'venti').some(x => x.id === 'teachings_of_ballad'), true);
eq(Companion.materials('character', 'not-real'), []);
eq(Companion.farmDays({ days: ['wednesday', 'saturday'] }), [3, 6, 7]);
eq(Companion.farmDays({ days: ['sunday', 'monday', 'monday', 'bad'] }), [1, 7]);
eq(Companion.farmDays({}), []);
eq({ ...Companion.teamSummary(['venti']).elements }, { anemo: 1 });
eq(Companion.teamSummary(['future_character']).unknown, ['future_character']);
throws(() => Companion.teamSummary(['venti', 'venti']));
throws(() => Companion.teamSummary('venti'));
throws(() => Companion.teamSummary(['venti', 'a', 'b', 'c', 'd']));
throws(() => Companion.teamSummary([null]));
console.log(`Companion logic tests passed (${count} assertions): server resets, recurrence, URL boundaries, calendar dates, catalog filters, material schedules and teams.`);
