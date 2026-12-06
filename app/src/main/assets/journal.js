(function () {
  'use strict';
  var ui = window.WishkeepUI;
  if (!ui) return;
  var $ = function (id) { return document.getElementById(id); };
  var imageKey = '', generation = 0;
  function artwork(entry) {
    return entry && typeof entry.src === 'string' && /^art\/(characters|weapons)\/[A-Za-z0-9_-]+\.(png|webp)$/.test(entry.src) ? entry : null;
  }
  function showGoal(data) {
    var preview = Boolean(data && data.demo), goal = data && data.goal;
    var input = goal && goal.input;
    var kind = input && input.kind;
    var entries = window.WishkeepArt && window.WishkeepArt[kind === 'weapon' ? 'weapons' : 'characters'];
    var entry = input && kind !== 'artifact' && entries ? artwork(entries[input.entityId]) : null;
    if (preview) {
      $('journal-goal-label').textContent = 'DEMO JOURNAL';
      $('journal-goal-title').textContent = 'A new adventure.';
      $('journal-goal-note').textContent = 'Explore sample wishes and try an upgrade plan.';
      entry = window.WishkeepArt && artwork(window.WishkeepArt.characters.venti);
    } else {
      $('journal-goal-label').textContent = goal ? 'SAVED UPGRADE GOAL' : 'YOUR NEXT CHAPTER';
      $('journal-goal-title').textContent = goal ? String(entry && entry.name || goal.name || 'Your upgrade plan') : 'Make room for adventure.';
      $('journal-goal-note').textContent = goal ? String(goal.name || 'Your saved plan') + (input && Number.isFinite(Number(input.fromLevel)) && Number.isFinite(Number(input.toLevel)) ? ' · ' + input.fromLevel + ' → ' + input.toLevel : '') : 'Choose an upgrade goal. Keep every step together.';
    }
    var button = $('journal-goal-open');
    button.firstChild.nodeValue = goal && !preview ? 'View upgrade plans ' : 'Plan an upgrade ';
    var key = (entry && entry.src || '') + ':' + (kind || '') + ':' + preview;
    if (key === imageKey) return;
    imageKey = key; var token = ++generation;
    var visual = $('journal-goal-art');
    visual.querySelectorAll('img').forEach(function (node) { node.remove(); });
    visual.classList.remove('loaded'); visual.classList.toggle('weapon', kind === 'weapon');
    if (!entry) return;
    var img = document.createElement('img'); img.alt = ''; img.decoding = 'async'; img.width = 118; img.height = 130;
    img.addEventListener('load', function () { if (token === generation && img.isConnected && img.naturalWidth > 0) visual.classList.add('loaded'); });
    img.addEventListener('error', function () { if (token === generation) visual.classList.remove('loaded'); img.remove(); });
    visual.appendChild(img); img.src = entry.src;
  }
  $('journal-goal-open').addEventListener('click', function () { ui.go('planner'); });
  document.addEventListener('wishkeep:goals', function (event) { showGoal(event.detail || {}); });
  showGoal({ demo: ui.isDemo(), goal: null });
})();
