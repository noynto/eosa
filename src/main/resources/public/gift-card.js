// Achat d'une carte cadeau : l'aperçu suit le montant choisi, et les champs sont vérifiés avant l'envoi. Sans JavaScript,
// le navigateur et le serveur vérifient.
(function () {
    var form = document.getElementById('gift-form');
    var other = document.getElementById('amount');
    var title = document.title;
    // Le montant coché à l'arrivée : il revient si l'on vide le champ « autre montant ».
    var initial = form.querySelector('input[name=preset]:checked');
    form.noValidate = true;

    function chosen() {
        var preset = form.querySelector('input[name=preset]:checked');
        return other.value.trim() || (preset ? preset.value : '');
    }

    function preview() {
        var value = chosen();
        document.getElementById('preview').textContent = value ? value + ' €' : '—';
        document.getElementById('pay').textContent = value ? ' · ' + value + ' €' : '';
    }

    function message(input) {
        if (input === other) {
            var value = chosen();
            var number = +value.replace(',', '.');
            if (!value) return 'Choisissez un montant';
            if (!(number >= +other.dataset.min && number <= +other.dataset.max)) {
                return 'Indiquez un montant de ' + other.dataset.min + ' à ' + other.dataset.max + ' €';
            }
            return '';
        }
        if (input.id === 'firstName') return input.value.trim() ? '' : 'Indiquez votre prénom';
        if (!input.value.trim()) return 'Indiquez votre adresse e-mail';
        return input.checkValidity() ? '' : 'Indiquez une adresse e-mail valide, par exemple nom@exemple.fr';
    }

    form.addEventListener('change', function (event) {
        if (event.target.name === 'preset') other.value = '';
        preview();
    });
    // Un montant saisi décoche les montants proposés : un seul choix reste visible.
    other.addEventListener('input', function () {
        if (other.value.trim()) {
            form.querySelectorAll('input[name=preset]').forEach(function (radio) { radio.checked = false; });
        } else if (initial) {
            initial.checked = true;
        }
        preview();
    });
    form.addEventListener('submit', function (event) {
        var summary = document.getElementById('errors');
        var list = summary.querySelector('ul');
        list.innerHTML = '';
        [other, form.elements.firstName, form.elements.email].forEach(function (input) {
            var text = message(input);
            var field = input.closest('.field');
            var error = field.nextElementSibling;
            field.classList.toggle('err', !!text);
            input.setAttribute('aria-invalid', String(!!text));
            error.textContent = text;
            error.hidden = !text;
            if (!text) return;
            var item = document.createElement('li');
            var link = document.createElement('a');
            link.href = '#' + input.id;
            link.textContent = text;
            link.onclick = function (click) { click.preventDefault(); input.focus(); };
            item.appendChild(link);
            list.appendChild(item);
        });
        var invalid = list.children.length > 0;
        summary.hidden = !invalid;
        document.title = invalid ? 'Erreur : ' + title : title;
        if (invalid) {
            event.preventDefault();
            summary.focus();
        }
    });
    preview();
})();
