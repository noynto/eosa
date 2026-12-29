// La boutique prend les couleurs et la police Material 3 de shell.css ; l'administration garde tailwind.config.js.
// Valeurs en hexadécimal : les opacités de Tailwind (bg-primary/30) ne fonctionnent pas avec des variables CSS.
(function () {
    var config = tailwind.config;
    Object.assign(config.theme.extend.colors, {
        bg: '#FFF8F7',
        'bg-soft': '#FFF0EF',
        'bg-border': '#F1DEDD',
        primary: '#733330',
        'primary-dark': '#571E1B',
        secondary: '#775654',
        accent: '#FFEDEB',
        muted: '#6F5B59',
        outline: '#857371',
        success: '#0B6B4A',
        error: '#BA1A1A',
    });
    Object.assign(config.theme.extend.fontFamily, {
        sans: ['GSF', 'system-ui', 'sans-serif'],
        serif: ['GSF', 'system-ui', 'sans-serif'],
    });
    tailwind.config = config;
})();
