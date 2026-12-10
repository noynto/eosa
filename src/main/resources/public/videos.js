// Vidéos de la boutique (fiche d'un bijou et grilles) : elles se lisent seules quand elles sont à l'écran et se
// mettent en pause en le quittant. Rien n'est chargé avant. Qui demande moins de mouvement ou économise ses données
// ne voit que l'affiche, avec le bouton pour lancer la vidéo.
(function () {
    var calm = window.matchMedia('(prefers-reduced-motion: reduce)').matches
        || (navigator.connection && navigator.connection.saveData);
    var ready = new WeakSet();

    function init(box) {
        if (ready.has(box)) return;
        ready.add(box);
        var video = box.querySelector('video');
        var toggle = box.querySelector('[data-video-toggle]');
        var pausedByVisitor = false;

        function show() {
            var playing = !video.paused;
            toggle.querySelector('[data-icon-play]').classList.toggle('hidden', playing);
            toggle.querySelector('[data-icon-pause]').classList.toggle('hidden', !playing);
            toggle.setAttribute('aria-label', (playing ? 'Mettre en pause la vidéo ' : 'Lire la vidéo ') + toggle.dataset.name);
        }

        video.addEventListener('play', show);
        video.addEventListener('pause', show);
        toggle.addEventListener('click', function () {
            pausedByVisitor = !video.paused;
            if (video.paused) { video.play().catch(show); } else { video.pause(); }
        });
        new IntersectionObserver(function (entries) {
            var visible = entries[entries.length - 1].isIntersecting;
            if (!visible) {
                video.pause();
            } else if (!calm && !pausedByVisitor) {
                video.play().catch(show);
            }
        }, {threshold: 0.5}).observe(video);
        show();
    }

    // htmx:load couvre le chargement de la page et chaque fragment inséré (les cartes des grilles).
    document.addEventListener('htmx:load', function (event) {
        var root = event.detail.elt;
        if (root.matches && root.matches('[data-video-box]')) init(root);
        root.querySelectorAll('[data-video-box]').forEach(init);
    });
})();
