(function (root, factory) {
  'use strict';
  if (typeof module === 'object' && module.exports) module.exports = factory(require('./planner-data.js'));
  else root.WishCompanion = factory(root.WISHKEEP_ENHANCEMENT_DATA);
})(typeof globalThis !== 'undefined' ? globalThis : this, function (data) {
  'use strict';
  var DAY = 86400000;
  var offsets = { asia: 8, europe: 1, america: -5, tw: 8 };
  var regionServers = { os_asia: 'asia', os_euro: 'europe', os_usa: 'america', os_cht: 'tw' };
  var dayNames = ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday'];
  function norm(value) { return String(value || '').normalize('NFKC').trim().toLowerCase().replace(/[’‘]/g, "'").replace(/\s+/g, ' '); }
  function integer(value, min, max) { return Number.isSafeInteger(value) && value >= min && value <= max; }
  function empty() { return { version: 1, revision: 0, updatedAt: 0, teams: [], checklist: [], bookmarks: [], events: [], error: '' }; }
  function gameClock(server, now) {
    server = regionServers[server] || server;
    if (!Object.prototype.hasOwnProperty.call(offsets, server) || !integer(now, 0, 4102444800000)) return null;
    var shifted = now + (offsets[server] - 4) * 3600000;
    var dayStart = Math.floor(shifted / DAY) * DAY;
    var weekday = (new Date(dayStart).getUTCDay() + 6) % 7;
    return { server: server, dayKey: new Date(dayStart).toISOString().slice(0, 10), weekKey: new Date(dayStart - weekday * DAY).toISOString().slice(0, 10), weekday: weekday + 1, dayName: dayNames[weekday], resetAt: dayStart + DAY - (offsets[server] - 4) * 3600000 };
  }
  function completionKey(task, clock) {
    if (!task) return null;
    if (task.recurrence === 'once') return 'once';
    if (!clock) return null;
    return task.recurrence === 'daily' ? clock.dayKey : task.recurrence === 'weekly' ? clock.weekKey : null;
  }
  function taskDone(task, clock) { var key = completionKey(task, clock); return key !== null && task.doneKey === key; }
  function toggleTask(task, clock) {
    var key = completionKey(task, clock);
    if (!key) throw new Error('Choose a game server in Reminders before completing a recurring task.');
    return Object.assign({}, task, { doneKey: taskDone(task, clock) ? '' : key });
  }
  function safeUrl(value) {
    if (typeof value !== 'string' || value.length > 2048 || /[\u0000-\u0020\u007f]/.test(value)) return null;
    try {
      var url = new URL(value);
      if (url.protocol !== 'https:' || !url.hostname || url.username || url.password || url.port && url.port !== '443') return null;
      var decoded = value;
      for (var i = 0; i < 4; i++) {
        if (/(authkey|auth_key|access_token|refresh_token|id_token|api_key|apikey|cookie_token|ltoken|stoken|password|passwd|session_token|secret_key)/i.test(decoded)
          || /[?&#;][^?&#;=]*(token|auth|cookie|password|passwd|secret|session|ticket|signature)[^?&#;=]*=/i.test(decoded)
          || /[?&#;](uid|account_id|account_mid|ltuid|ltmid)(_v[0-9]+)?=/i.test(decoded)
          || /[\u0000-\u001f\u007f-\u009f]/.test(decoded)) return null;
        var next = decodeURIComponent(decoded.replace(/%(?![0-9a-fA-F]{2})/g, '%25').replace(/\+/g, ' '));
        if (next === decoded) break;
        decoded = next;
        if (i === 3) return null;
      }
      return url.href;
    } catch (_) { return null; }
  }
  function eventStatus(event, now) {
    if (!event || !integer(event.startAt, 0, 4102444800000) || !integer(event.endAt, 1, 4102444800000) || event.endAt <= event.startAt || !integer(now, 0, 4102444800000)) return { status: 'unknown', remaining: null };
    if (now < event.startAt) return { status: 'upcoming', remaining: event.startAt - now };
    if (now >= event.endAt) return { status: 'ended', remaining: 0 };
    return { status: 'active', remaining: event.endAt - now };
  }
  function catalog(kind, query, filter) {
    filter = filter || {};
    var list = data && data[kind === 'weapon' ? 'weapons' : 'characters'] || [];
    var q = norm(query);
    return list.filter(function (item) {
      return (!q || norm(item.name + ' ' + item.id).includes(q)) && (!filter.element || item.element === filter.element)
        && (!filter.rarity || item.rarity === Number(filter.rarity)) && (!filter.type || item.type === filter.type || item.weapon === filter.type)
        && (!filter.owned || filter.owned.has(item.id));
    }).slice().sort(function (a, b) { return a.name.localeCompare(b.name); });
  }
  function materials(kind, id) {
    var item = catalog(kind).find(function (entry) { return entry.id === id; });
    if (!item) return [];
    var ids = new Set();
    (item.ascensions || []).forEach(function (phase) { (phase.items || []).forEach(function (row) { ids.add(row.id); }); });
    if (item.talents) {
      (item.talents.books || []).concat(item.talents.enemy || [], item.talents.boss || []).forEach(function (key) { if (key) ids.add(key); });
    }
    return Array.from(ids).map(function (key) { return data.materials[key]; }).filter(Boolean);
  }
  function farmDays(material) {
    var result = (material.days || []).map(function (day) { return dayNames.map(function (x) { return x.toLowerCase(); }).indexOf(day) + 1; }).filter(function (day) { return day > 0; });
    if (result.length && !result.includes(7)) result.push(7);
    return Array.from(new Set(result)).sort(function (a, b) { return a - b; });
  }
  function teamSummary(ids) {
    if (!Array.isArray(ids) || ids.length > 4 || ids.some(function (id) { return typeof id !== 'string' || !id; })) throw new Error('Choose up to four valid character selections.');
    var selected = new Set(), counts = Object.create(null), unknown = [], members = [];
    (ids || []).forEach(function (id) {
      if (selected.has(id)) throw new Error('Choose each character only once in a team.');
      selected.add(id);
      var item = (data.characters || []).find(function (row) { return row.id === id; });
      if (!item) { unknown.push(id); return; }
      members.push(item); if (item.element) counts[item.element] = (counts[item.element] || 0) + 1;
    });
    return { members: members, elements: counts, unknown: unknown, complete: members.length === 4 && !unknown.length };
  }
  var tools = [
    { id: 'checkin', name: 'Daily check-in', group: 'Rewards', description: 'Claim the official daily reward and view your check-in calendar.', url: 'https://act.hoyolab.com/ys/event/signin-sea-v3/index.html?act_id=e202102251931481&lang=en-us' },
    { id: 'redeem', name: 'Redeem a code', group: 'Rewards', description: 'Use HoYoverse’s official redemption page for your account.', url: 'https://genshin.hoyoverse.com/en/gift' },
    { id: 'map', name: 'Teyvat interactive map', group: 'Explore', description: 'Find resources, use official map pins and discover farming routes.', url: 'https://act.hoyolab.com/ys/app/interactive-map/index.html?lang=en-us' },
    { id: 'wiki', name: 'HoYoWiki', group: 'Explore', description: 'Read the official community wiki, character entries and guides.', url: 'https://wiki.hoyolab.com/pc/genshin/home' },
    { id: 'chronicle', name: 'Battle Chronicle', group: 'Account', description: 'Open official account records and their privacy settings.', url: 'https://act.hoyolab.com/app/community-game-records-sea/index.html' },
    { id: 'calculator', name: 'Official calculator', group: 'Account', description: 'Check official upgrade calculations and inventory permission.', url: 'https://act.hoyolab.com/ys/event/calculator-sea/index.html' },
    { id: 'lineup', name: 'Lineup simulator', group: 'Build', description: 'Browse and publish lineups on the official service.', url: 'https://act.hoyolab.com/ys/event/bbs-lineup-ys-sea/index.html' },
    { id: 'tcg', name: 'TCG Card Plaza', group: 'Build', description: 'Browse decks, strategies and share codes on HoYoLAB.', url: 'https://act.hoyolab.com/ys/event/bbs-lineup-qskp/index.html' },
    { id: 'sketch', name: 'HoYoSketch', group: 'Create', description: 'Open HoYoLAB’s creative drawing tool.', url: 'https://act.hoyolab.com/ys/event/hoyosketch/' },
    { id: 'news', name: 'Official Genshin news', group: 'Community', description: 'Read announcements and update details from the game publisher.', url: 'https://genshin.hoyoverse.com/en/news' },
    { id: 'events', name: 'HoYoLAB events', group: 'Community', description: 'Find active community campaigns, web events and reward activities.', url: 'https://www.hoyolab.com/home/events-on' },
    { id: 'community', name: 'Genshin community', group: 'Community', description: 'Posts, guides, fan art, discussions and your official social account.', url: 'https://www.hoyolab.com/home/genshi' }
  ];
  return { empty: empty, normalize: norm, integer: integer, gameClock: gameClock, completionKey: completionKey, taskDone: taskDone, toggleTask: toggleTask, safeUrl: safeUrl, eventStatus: eventStatus, catalog: catalog, materials: materials, farmDays: farmDays, teamSummary: teamSummary, tools: tools, dayNames: dayNames, catalogDate: data.meta.catalogCommitted.slice(0, 10) };
});
