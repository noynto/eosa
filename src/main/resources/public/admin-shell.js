// Navigation et confirmation communes à toutes les pages de l'administration.
(function () {
    // Un refus (422) s'affiche : htmx ne remplace rien sur une erreur sans cette règle.
    htmx.config.responseHandling = [
        {code: '204', swap: false}, {code: '[23]..', swap: true}, {code: '422', swap: true},
        {code: '[45]..', swap: false, error: true}
    ];

    function all(selector) {
        return Array.prototype.slice.call(document.querySelectorAll(selector));
    }

    // La rubrique active : « / » seulement pour l'accueil, sinon la rubrique et ses sous-pages.
    all('.rail a, .bar a, .sheet-nav a').forEach(function (link) {
        var href = link.getAttribute('href');
        if (link.classList.contains('logo')) return;
        if (location.pathname === href || (href !== '/' && location.pathname.indexOf(href + '/') === 0)) {
            link.setAttribute('aria-current', 'page');
        }
    });

    var more = document.getElementById('admin-more');
    all('[data-more]').forEach(function (button) {
        button.addEventListener('click', function () { more.showModal(); });
    });

    // La pastille des commandes est lue une fois, puis recopiée dans chaque navigation.
    document.body.addEventListener('htmx:load', function () {
        var source = document.getElementById('orders-badge');
        if (!source) return;
        all('[data-badge]').forEach(function (badge) {
            badge.textContent = source.textContent;
            badge.title = source.title;
            badge.hidden = false;
        });
    });

    document.addEventListener('htmx:confirm', function (event) {
        if (!event.detail.question) return;
        event.preventDefault();
        var elt = event.detail.elt;
        // Un formulaire incomplet se signale avant de demander confirmation.
        if (elt.tagName === 'FORM' && !elt.reportValidity()) return;
        var dialog = document.getElementById('confirm-dialog');
        var ok = document.getElementById('confirm-dialog-ok');
        document.getElementById('confirm-dialog-question').textContent = event.detail.question;
        ok.textContent = elt.getAttribute('data-ok') || 'Confirmer';
        ok.classList.toggle('danger', elt.hasAttribute('data-danger'));
        dialog.returnValue = '';
        dialog.addEventListener('close', function () {
            if (dialog.returnValue === 'confirm') event.detail.issueRequest(true);
        }, {once: true});
        dialog.showModal();
    });

    // Loupe : montre ou cache le champ de recherche.
    all('[data-search]').forEach(function (button) {
        button.addEventListener('click', function () {
            var form = document.getElementById('search');
            form.hidden = !form.hidden;
            button.setAttribute('aria-expanded', String(!form.hidden));
            if (!form.hidden) form.querySelector('input').focus();
        });
    });

    if ('serviceWorker' in navigator) navigator.serviceWorker.register('/sw.js');
})();
