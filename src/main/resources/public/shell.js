// Signale la rubrique courante dans la navigation et le panier.
(function () {
    var path = location.pathname;
    document.querySelectorAll('[data-section]').forEach(function (link) {
        var current = link.dataset.section.split(' ').some(function (section) {
            return section === '/' ? path === '/' : path === section || path.indexOf(section + '/') === 0;
        });
        if (current) link.setAttribute('aria-current', 'page');
    });
})();
