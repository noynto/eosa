// Formes Material 3 Expressive ([data-shape]) et jauge ondulée des places (.wavy). Redessinées pour chaque fragment
// htmx inséré : les cartes des évènements arrivent après la page, puis se rechargent.
(function () {
    var SHAPES = {cookie12: [12, .055], flower: [8, .15], clover4: [4, .2], cookie4: [4, .08], pentagon: [5, .07], sunny: [8, .07], circle: [1, 0], cookie9: [9, .06]};

    function polygon(name) {
        var n = SHAPES[name][0], a = SHAPES[name][1], points = [];
        for (var i = 0; i < 144; i++) {
            var t = i / 144 * 2 * Math.PI - Math.PI / 2;
            var r = 50 * (1 - a + a * Math.cos(n * (t + Math.PI / 2)));
            points.push((50 + r * Math.cos(t)).toFixed(2) + '% ' + (50 + r * Math.sin(t)).toFixed(2) + '%');
        }
        return 'polygon(' + points.join(',') + ')';
    }

    function wave(svg) {
        var w = svg.clientWidth, v = +svg.dataset.value;
        if (!w) return;
        // Rien de pris : la piste seule. Sinon la partie prise fait au moins une demi-onde, pour rester lisible.
        if (v <= 0) {
            svg.innerHTML = '<path class="off" d="M3 8H' + (w - 3) + '"/>';
            return;
        }
        var end = v < 1 ? Math.max(23, (w - 6) * v) : w - 3, d = 'M3 8';
        for (var x = 3; x <= end; x += 2) d += ' L' + x + ' ' + (8 + (v < 1 ? 3.5 : 0) * Math.sin((x - 3) / 40 * 2 * Math.PI)).toFixed(2);
        svg.innerHTML = '<path class="on" d="' + d + '"/>' + (v < 1 ? '<path class="off" d="M' + Math.min(end + 12, w - 3) + ' 8H' + (w - 3) + '"/>' : '');
    }

    function all(selector) {
        return Array.prototype.slice.call(document.querySelectorAll(selector));
    }

    function waves() {
        all('.wavy').forEach(wave);
    }

    function draw() {
        all('[data-shape]').forEach(function (e) { e.style.clipPath = polygon(e.dataset.shape); });
        all('.wavy').forEach(wave);
    }

    window.eosaShapes = draw;
    window.eosaWaves = function () { all('.wavy').forEach(wave); };
    addEventListener('resize', window.eosaWaves);
    document.addEventListener('htmx:load', draw);
    draw();
})();
