# DESIGN.md — Mes séances

Base commune : [`../golf/DESIGN.md`](../golf/DESIGN.md) (SwingLog). S'applique à la PWA (`seances/`) et à l'app Android (`seances-android/`), qui gardent les mêmes écrans. Tout ce qui y est écrit s'applique ici :
tokens (couleurs, polices, espacements, rayons), interdits, boutons, champs, segmenté, contenu, accessibilité.
Ce fichier ne liste que ce qui change pour une appli de suivi de musculation.

## Identité

- Carnet d'entraînement précis : on note vite entre deux séries, souvent d'une main.
- Clair par défaut. Sombre automatiquement quand le téléphone est en sombre (palette sombre de la base).
- Polices : `fonts/bricolage.woff2` et `fonts/instrument-sans.woff2`, tirées des polices de l'appli golf (latin seulement).

## Exception validée : fond personnalisé + verre

Demandé avant l'adoption de cette base (fond photo ou dégradé, réglage du verre). Équivalent de l'exception « vidéo » de SwingLog :
- Sans fond choisi (« Uni ») : aucun verre, aucune ombre, aucun dégradé.
- Avec un fond choisi : on passe en « mode vidéo ». Le fond est assombri par un voile de la couleur scrim, les textes et neutres suivent la palette sombre, et les blocs, la barre d'onglets et le minuteur deviennent du verre réglable (flou, opacité, reflets).
- Les réglages du verre ne s'affichent que quand un fond est choisi.
- Fonds proposés : Uni, Golf (redemandé le 17/12/2026), Sable, Océan, Photo. Pas de violet.

## Exceptions demandées le 17/12/2026

- **Barres en verre liquide, dans tous les modes.** La barre d'onglets, le minuteur et l'alerte de synchro flottent, en verre, avec une ombre douce. Cela prime sur « pas de glassmorphism » et « pas d'ombre » pour ces barres seulement : les blocs de contenu restent plats sans fond choisi. Sur Android, c'est le même verre que l'appli golf (lentille AGSL), avec repli flou puis teinte unie sur les vieux Android.
- **Ovale qui glisse dans la barre d'onglets** (comme Instagram) d'un onglet à l'autre, 320 ms.
- **Transitions de page** : la page arrive par la droite si l'onglet est à droite, par la gauche sinon (280 ms). Le titre glisse aussi et les blocs montent l'un après l'autre. Même principe pour changer de semaine, pour Séances / Progression et pour l'éditeur d'une séance. Tout est coupé si le téléphone demande de réduire les animations.
- **Pas de barre du haut** : l'onglet actif en bas suffit pour savoir où l'on est. Les pages commencent directement par leur contenu.
- **Synchro : alerte seulement si elle ne marche pas.** Pastille en verre en haut (« Synchro inactive », « Synchro en erreur », « Hors ligne » après 4 s), qui ouvre Paramètres › Synchronisation. Rien quand tout va bien, jamais sur l'onglet Paramètres.
- **Paramètres en sous-pages** : la page principale est une liste (titre + état en une ligne + chevron) : Programme par IA, Entraînement, Apparence, Synchronisation, Exporter et sauvegarder. Chaque sous-page a un retour « ‹ Paramètres » et arrive par la droite. Toucher l'onglet déjà actif ramène à la liste (et ferme l'éditeur sur À faire).
- **Lisibilité en clair** : encres plus foncées que la base (ink #1B1C19, ink-2 #3A3C37, ink-3 #575950, line #DDDAD3), texte en graisse 450.

## Adaptations de la base

| Base SwingLog | Ici |
|---|---|
| Un seul bouton primaire par écran | À faire : « Commencer » de la prochaine séance (ou « Reprendre »). Séance : « Terminer la séance ». Paramètres › Programme par IA : « Importer » quand un import est prêt ; Synchronisation : « Connecter ». |
| Pas de cartes | Les blocs restent quand ils contiennent des saisies ou des actions : exercice en cours, séance prévue, semaine, réglages. Bordure 1 px line, rayon 12, aucune ombre. |
| Métrique 48 px | Historique : nombre de séances de la semaine en 48 px, le reste en texte. Pas de grille de tuiles. |
| Statuts ok / warn | Semaine : faite = disque ink, prévue = cercle, sautée = tiret warn, en cours = disque accent. La forme porte l'info, pas seulement la couleur. |
| Segmenté | Ressenti par exercice (Facile / OK / Dur) et Séances / Progression. |
| Série validée | Rond 48 px rempli en ink avec coche, jamais de vert brillant. |
| Pas d'emoji | Records et ressenti affichés en labels majuscules 12 px (« RECORD », « DUR »). Aucune félicitation automatique. |
| Icônes Lucide | Onglets : calendar, dumbbell, chart-line, settings-2. Actions : check, x, arrow-up/down, chevron, play. |

## Exportés / IA

Les textes exportés pour l'IA (prompt, JSON, CSV) ne suivent pas ces règles d'UI : ils restent complets et explicites.
