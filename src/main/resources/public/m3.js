// Page d'un évènement : réservation en trois étapes. Les formes et la jauge sont dans shapes.js. Sans JavaScript, tout le
// formulaire reste visible et s'envoie normalement.
(function () {
    function all(selector) {
        return Array.prototype.slice.call(document.querySelectorAll(selector));
    }

    var waves = window.eosaWaves;

    // Un refus (422) s'affiche sous le formulaire : htmx ne remplace rien sur une erreur sans cette règle.
    if (window.htmx) {
        htmx.config.responseHandling = [
            {code: '204', swap: false}, {code: '[23]..', swap: true}, {code: '422', swap: true},
            {code: '[45]..', swap: false, error: true}
        ];
    }

    var form = document.getElementById('booking-form');
    if (!form) {
        waves();
        return;
    }
    var title = document.title;

    function step() {
        var match = /^#etape-([123])$/.exec(location.hash);
        return match ? +match[1] : 0;
    }

    function check(input) {
        var field = input.closest('.field');
        var message = field.parentNode.querySelector('.err-msg');
        var ok = input.checkValidity();
        field.classList.toggle('err', !ok);
        input.setAttribute('aria-invalid', String(!ok));
        message.hidden = ok;
        return ok;
    }

    function checkDetails() {
        var invalid = all('[data-step="2"] input').filter(function (input) { return !check(input); });
        var summary = document.getElementById('error-summary');
        summary.hidden = invalid.length === 0;
        summary.querySelector('ul').innerHTML = '';
        invalid.forEach(function (input) {
            var item = document.createElement('li');
            var link = document.createElement('a');
            link.href = '#' + input.id;
            link.textContent = input.dataset.error;
            link.onclick = function (event) { event.preventDefault(); input.focus(); };
            item.appendChild(link);
            summary.querySelector('ul').appendChild(item);
        });
        document.title = invalid.length ? 'Erreur : ' + title : title;
        if (invalid.length) summary.focus();
        return invalid.length === 0;
    }

    function review() {
        var seats = form.querySelector('input[name=seats]:checked');
        var values = {
            seats: seats ? seats.value : '',
            name: form.elements.firstName.value + ' ' + form.elements.lastName.value,
            email: form.elements.email.value
        };
        all('[data-review]').forEach(function (e) { e.textContent = values[e.dataset.review]; });
    }

    var shown = null;

    function show() {
        // « Aller au contenu » (#main) n'est pas un changement d'étape.
        if (location.hash === '#main') return;
        var current = step();
        // La troisième étape demande des coordonnées valables : sinon on revient à la deuxième.
        if (current === 3 && all('[data-step="2"] input').some(function (input) { return !input.checkValidity(); })) {
            location.replace('#etape-2');
            return;
        }
        all('[data-step]').forEach(function (e) { e.hidden = e.dataset.step.split(' ').indexOf(String(current)) < 0; });
        document.getElementById('main').classList.toggle('wide', current !== 2);
        if (current === 3) review();
        waves();
        scrollTo(0, 0);
        // Le bouton qui avait le focus vient d'être masqué : le titre de la nouvelle étape le reprend et s'annonce.
        if (shown !== null && shown !== current) {
            var heading = all('[data-step] h1, [data-step] h2').filter(function (h) { return h.offsetParent !== null; })[0];
            if (heading) {
                heading.tabIndex = -1;
                heading.focus({preventScroll: true});
            }
        }
        shown = current;
    }

    form.addEventListener('click', function (event) {
        var next = event.target.closest('[data-next]');
        if (!next) return;
        event.preventDefault();
        if (next.dataset.next === '3' && !checkDetails()) return;
        location.hash = 'etape-' + next.dataset.next;
    });
    // La touche Entrée passe à l'étape suivante au lieu d'envoyer un formulaire incomplet.
    form.addEventListener('keydown', function (event) {
        if (event.key !== 'Enter' || event.target.tagName !== 'INPUT' || step() === 3) return;
        event.preventDefault();
        var next = form.querySelector('[data-step="' + step() + '"] [data-next]');
        if (next) next.click();
    });
    // Entrée dans le code de carte cadeau applique le code : elle n'envoie jamais la réservation.
    var giftCard = document.getElementById('giftCard');
    if (giftCard) {
        giftCard.addEventListener('keydown', function (event) {
            if (event.key !== 'Enter') return;
            event.preventDefault();
            document.getElementById('apply-gift-card').click();
        });
    }
    var submit = document.getElementById('submit');
    form.addEventListener('htmx:beforeRequest', function (event) {
        if (event.detail.elt === form) submit.disabled = true;
    });
    form.addEventListener('htmx:afterRequest', function (event) {
        if (event.detail.elt === form && event.detail.xhr.status !== 204) submit.disabled = false;
    });
    addEventListener('pageshow', function () { submit.disabled = false; });
    addEventListener('hashchange', show);
    show();
})();
