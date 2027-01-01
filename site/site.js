// Words rise as they come into view, and the page wears the colours of the village you tap.
(function () {
  var root = document.documentElement, V = window.VILLAGES, all = function (q) { return [].slice.call(document.querySelectorAll(q)); };
  root.classList.add('js');
  all('.big').forEach(function (b) { b.querySelectorAll('.w').forEach(function (w, i) { w.style.setProperty('--n', i); }); });
  if ('IntersectionObserver' in window) {
    var seen = new IntersectionObserver(function (es) { es.forEach(function (e) { if (e.isIntersecting) { e.target.classList.add('in'); seen.unobserve(e.target); } }); }, {threshold: 0.2});
    all('.big').forEach(function (b) { seen.observe(b); });
  } else all('.big').forEach(function (b) { b.classList.add('in'); });

  var hello = document.getElementById('hello');
  function jump(el) { el.classList.remove('jump'); void el.offsetWidth; el.classList.add('jump'); }
  function pick(i, quiet) {
    var v = V[i]; if (!v) return;
    root.dataset.village = i; root.style.setProperty('--p', v.p); root.style.setProperty('--s', v.s); root.style.setProperty('--on', v.on);
    all('.tile[data-v]').forEach(function (t) { t.setAttribute('aria-pressed', String(+t.dataset.v === i)); });
    all('.player').forEach(function (p) { var me = +p.dataset.v === i; p.classList.toggle('me', me); if (me && !quiet) jump(p); });
    hello.textContent = 'Hello, ' + v.n + '! News, ships, prayer times, food and fresh fish, for you and the other ten villages of Maliku.';
    try { localStorage.setItem('village', v.n); } catch (e) {}
  }
  all('.tile[data-v], .player').forEach(function (el) { el.addEventListener('click', function () { pick(+el.dataset.v); }); });
  try { var last = localStorage.getItem('village'); V.forEach(function (v, i) { if (v.n === last) pick(i, true); }); } catch (e) {}

  // now and then somebody in the crowd jumps for joy, but only while the crowd is on screen
  var crowd = document.querySelector('.crowd'), on = false;
  if ('IntersectionObserver' in window && !matchMedia('(prefers-reduced-motion:reduce)').matches) {
    new IntersectionObserver(function (es) { on = es[0].isIntersecting; }).observe(crowd);
    setInterval(function () { if (on && !document.hidden) { var p = all('.player'); jump(p[Math.floor(Math.random() * p.length)]); } }, 1100);
  }
})();
