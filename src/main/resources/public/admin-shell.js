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
        // data-fill : « {champ} » dans la question reprend ce qui est saisi dans le formulaire.
        var question = event.detail.question;
        if (elt.hasAttribute('data-fill')) {
            question = question.replace(/\{(\w+)\}/g, function (all, name) { return elt.elements[name].value.trim(); });
        }
        document.getElementById('confirm-dialog-question').textContent = question;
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

    // Filtre une liste à la saisie ; un code complet retrouve sa carte par ses derniers caractères.
    all('[data-find]').forEach(function (input) {
        var list = document.getElementById(input.getAttribute('data-find'));
        var none = document.getElementById(list.id + '-none');
        input.addEventListener('input', function () {
            var query = input.value.trim().toLowerCase();
            var found = 0;
            Array.prototype.forEach.call(list.children, function (row) {
                var end = (row.dataset.codeEnd || '').toLowerCase();
                var match = row.textContent.toLowerCase().indexOf(query) >= 0
                    || (end !== '' && query.length > end.length && query.slice(-end.length) === end);
                row.hidden = !match;
                if (match) found++;
            });
            none.hidden = found > 0;
        });
    });

    // Création en étapes : une à la fois ; sans JavaScript, tout reste visible.
    all('[data-wizard]').forEach(function (form) {
        var steps = Array.prototype.slice.call(form.querySelectorAll('.wizard-step'));
        var current = 0;
        function show(index) {
            current = index;
            steps.forEach(function (step, i) { step.hidden = i !== index; });
            window.scrollTo(0, 0);
        }
        function next() {
            var valid = Array.prototype.every.call(steps[current].querySelectorAll('input, select, textarea'),
                function (input) { return input.reportValidity(); });
            if (!valid) return;
            show(current + 1);
            steps[current].querySelector('h2').focus();
        }
        steps.forEach(function (step) {
            var button = step.querySelector('[data-next]');
            if (button) button.addEventListener('click', next);
        });
        // « Entrée » passe à l'étape suivante au lieu d'envoyer un formulaire incomplet.
        form.addEventListener('keydown', function (event) {
            if (event.key === 'Enter' && event.target.tagName === 'INPUT' && current < steps.length - 1) {
                event.preventDefault();
                next();
            }
        });
        all('[data-wizard-back]').forEach(function (back) {
            back.addEventListener('click', function (event) {
                if (current === 0) return;
                event.preventDefault();
                show(current - 1);
            });
        });
        show(0);
    });

    // Le collaborateur choisi pré-remplit les places, la durée et l'acompte.
    all('select[data-defaults]').forEach(function (select) {
        select.addEventListener('change', function () {
            var option = select.selectedOptions[0];
            select.form.capacity.value = option.dataset.capacity;
            select.form.durationMinutes.value = option.dataset.duration;
            select.form.bookingAmount.value = option.dataset.amount;
        });
    });

    document.addEventListener('click', function (event) {
        var button = event.target.closest('[data-copy]');
        if (!button) return;
        navigator.clipboard.writeText(document.getElementById(button.getAttribute('data-copy')).textContent.trim())
            .then(function () { button.textContent = button.getAttribute('data-copied') || 'Lien copié'; });
    });

    // Le champ de fichier est invisible : le nom choisi s'écrit dans sa zone, pour les envois en plusieurs champs.
    document.addEventListener('change', function (event) {
        var zone = event.target.type === 'file' && event.target.closest('.file.drop');
        if (!zone) return;
        var note = zone.querySelector('[data-picked]');
        var file = event.target.files[0];
        note.textContent = file ? file.name : note.getAttribute('data-picked');
    });

    // Message de réussite (data-done) : gardé le temps du changement de page, ou montré tout de suite.
    var timer;
    function snack(text) {
        var bar = document.getElementById('snack');
        if (!bar) return;
        bar.textContent = text;
        clearTimeout(timer);
        timer = setTimeout(function () { bar.textContent = ''; }, 4000);
    }

    document.addEventListener('htmx:beforeOnLoad', function (event) {
        var elt = event.detail.requestConfig.elt;
        var xhr = event.detail.xhr;
        if (xhr.status >= 300 || !elt.hasAttribute('data-done')) return;
        var done = elt.getAttribute('data-done');
        if (xhr.getResponseHeader('HX-Redirect') || xhr.getResponseHeader('HX-Refresh')) {
            sessionStorage.setItem('done', done);
        } else {
            var error = document.getElementById('form-error');
            if (error) error.textContent = '';
            snack(done);
        }
    });

    // Un envoi de fichier part au choix : le champ est vidé pour pouvoir choisir à nouveau le même.
    document.addEventListener('htmx:afterRequest', function (event) {
        var elt = event.detail.requestConfig.elt;
        if (elt.classList.contains('upload')) elt.reset();
    });

    var done = sessionStorage.getItem('done');
    if (done) {
        sessionStorage.removeItem('done');
        snack(done);
    }

    if ('serviceWorker' in navigator) navigator.serviceWorker.register('/sw.js');
})();
