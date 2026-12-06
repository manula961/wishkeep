(function () {
  'use strict';
  var $ = function (id) { return document.getElementById(id); };
  var currentArtwork = '';
  var artGeneration = 0;
  function normalize(value) { return String(value || '').normalize('NFKC').trim().toLowerCase().replace(/[’‘]/g, "'").replace(/\s+/g, ' '); }
  function safeEntry(entry) { return entry && typeof entry.src === 'string' && /^art\/(characters|weapons)\/[A-Za-z0-9_-]+\.(png|webp)$/.test(entry.src) ? entry : null; }
  function decorateWish(avatar, name) {
    var data = window.WishkeepArt;
    var key = normalize(name);
    var entry = data && data.byName && Object.prototype.hasOwnProperty.call(data.byName, key) ? safeEntry(data.byName[key]) : null;
    if (!entry) return;
    var picture = document.createElement('img'); picture.className = 'wish-art ' + (entry.kind === 'weapon' ? 'weapon-art' : 'character-art'); picture.alt = ''; picture.width = 48; picture.height = 48; picture.loading = 'lazy'; picture.decoding = 'async';
    picture.addEventListener('load', function () { if (picture.naturalWidth > 0 && picture.naturalHeight > 0) avatar.classList.add('has-art'); });
    picture.addEventListener('error', function () { avatar.classList.remove('has-art'); picture.remove(); }, { once: true });
    avatar.appendChild(picture); picture.src = entry.src;
  }
  function updatePlannerArt() {
    var selected = document.querySelector('.kind-tab.active');
    var kind = selected && selected.dataset.kind;
    var category = kind === 'weapon' ? 'weapons' : 'characters';
    var data = window.WishkeepArt;
    var id = $('planner-entity').value;
    var entry = kind !== 'artifact' && id && data && data[category] ? safeEntry(data[category][id]) : null;
    $('planner-art-card').hidden = !entry;
    if (!entry) { currentArtwork = ''; artGeneration += 1; return; }
    $('planner-art-category').textContent = kind === 'weapon' ? 'WEAPON' : kind === 'talent' ? 'CHARACTER TALENTS' : 'CHARACTER';
    $('planner-art-name').textContent = String(entry.name || $('planner-entity').selectedOptions[0].textContent);
    $('planner-art-range').textContent = (kind === 'talent' ? 'Talent ' : 'Level ') + $('planner-from').value + ' → ' + $('planner-to').value;
    var rarity = Math.min(5, Math.max(3, Number($('planner-rarity').value) || 5));
    $('planner-art-stars').textContent = '★'.repeat(rarity);
    $('planner-art-card').classList.toggle('rarity-four', rarity === 4);
    var signature = category + ':' + id + ':' + entry.src;
    if (signature === currentArtwork) return;
    currentArtwork = signature; var generation = ++artGeneration;
    var visual = $('planner-art-visual');
    while (visual.firstChild) visual.removeChild(visual.firstChild);
    visual.classList.remove('loaded'); visual.classList.toggle('weapon-picture', kind === 'weapon');
    var fallback = document.createElementNS('http://www.w3.org/2000/svg', 'svg'); fallback.setAttribute('class', 'icon'); var use = document.createElementNS('http://www.w3.org/2000/svg', 'use'); use.setAttribute('href', kind === 'weapon' ? '#i-sword' : '#i-person'); fallback.appendChild(use); visual.appendChild(fallback);
    var picture = document.createElement('img'); picture.className = 'planner-art-image'; picture.alt = ''; picture.width = 88; picture.height = 88; picture.decoding = 'async';
    picture.addEventListener('load', function () { if (generation === artGeneration && picture.isConnected && picture.naturalWidth > 0 && picture.naturalHeight > 0) visual.classList.add('loaded'); });
    picture.addEventListener('error', function () { if (generation === artGeneration) { visual.classList.remove('loaded'); picture.remove(); } }, { once: true });
    visual.appendChild(picture); picture.src = entry.src;
  }
  window.WishkeepImages = { decorateWish: decorateWish, normalizeName: normalize };
  document.addEventListener('wishkeep:plan', updatePlannerArt);
  $('planner-form').addEventListener('change', updatePlannerArt);
  $('planner-form').addEventListener('input', updatePlannerArt);
  document.querySelector('.kind-tabs').addEventListener('click', function () { Promise.resolve().then(updatePlannerArt); });
})();
