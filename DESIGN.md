# DESIGN.md — Mes séances

Base commune : [`../golf/DESIGN.md`](../golf/DESIGN.md) (SwingLog). Tout ce qui y est écrit s'applique ici :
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
- Fonds proposés : Uni, Sable, Océan, Photo. Pas de violet ni de vert gazon.

## Adaptations de la base

| Base SwingLog | Ici |
|---|---|
| Un seul bouton primaire par écran | À faire : « Commencer » de la prochaine séance (ou « Reprendre »). Séance : « Terminer la séance ». Données : « Importer » quand un import est prêt. |
| Pas de cartes | Les blocs restent quand ils contiennent des saisies ou des actions : exercice en cours, séance prévue, semaine, réglages. Bordure 1 px line, rayon 12, aucune ombre. |
| Métrique 48 px | Historique : nombre de séances de la semaine en 48 px, le reste en texte. Pas de grille de tuiles. |
| Statuts ok / warn | Semaine : faite = disque ink, prévue = cercle, sautée = tiret warn, en cours = disque accent. La forme porte l'info, pas seulement la couleur. |
| Segmenté | Ressenti par exercice (Facile / OK / Dur) et Séances / Progression. |
| Série validée | Rond 48 px rempli en ink avec coche, jamais de vert brillant. |
| Pas d'emoji | Records et ressenti affichés en labels majuscules 12 px (« RECORD », « DUR »). Aucune félicitation automatique. |
| Icônes Lucide | Onglets : calendar, dumbbell, chart-line, arrow-down-up. Actions : check, x, arrow-up/down, chevron, play. |

## Exportés / IA

Les textes exportés pour l'IA (prompt, JSON, CSV) ne suivent pas ces règles d'UI : ils restent complets et explicites.
