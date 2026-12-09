# Mes séances

Une page web (un seul fichier `index.html`) pour suivre tes séances de muscu : séries, répétitions, poids, minuteur de repos, historique et progression. Pour les programmes, tu importes un JSON généré par une IA, et tu peux exporter ce que tu as fait.

## Les 4 onglets

| Onglet | Ce qu'on y fait |
|---|---|
| **À faire** | Les séances prévues (importées ou « Refaire »). Bouton **Commencer**. Tu peux changer la date ou supprimer une séance. |
| **Séance** | La séance en cours : reps et kg pour chaque série, ✓ pour valider (ça lance le minuteur de repos), ajouter ou retirer des séries et des exercices. Affiche l'objectif et ce que tu as fait la dernière fois. |
| **Historique** | Les séances terminées (volume, durée, détail), et une vue **Progression** par exercice (record, 1RM estimé, courbe). |
| **Données** | Importer un programme, copier le prompt pour l'IA, exporter en JSON ou CSV, faire une sauvegarde ou la restaurer, régler le repos par défaut. |

## Comment ça marche avec l'IA

1. **Données → Demander un programme à une IA** : écris ton objectif, puis clique sur **Copier le prompt**.
   Le prompt contient le format JSON attendu et tes dernières séances.
2. Colle-le dans ChatGPT, Claude, etc.
3. Copie la réponse dans **Données → Importer un programme**, clique sur **Vérifier** puis sur **Importer**.
   L'import retire tout seul les balises ```json et le texte autour du JSON, et accepte aussi les clés en français.
4. Les séances apparaissent dans **À faire**.

Le format est montré dans `exemple-programme.json`. Tu peux aussi le revoir dans l'onglet Données, sous « Format JSON accepté ».

## Mise en place de Firebase

Sans configuration, l'app marche en **mode local** : les données restent dans le navigateur de l'appareil.

1. [Console Firebase](https://console.firebase.google.com) : crée un projet ou réutilise celui de ton autre application.
2. **Paramètres du projet → Vos applications → Web (</>)** : copie l'objet `firebaseConfig` et colle-le dans `FIREBASE_CONFIG`, en haut du `<script>` de `index.html`.
   Cette config n'est pas secrète, tu peux la commiter : ce sont les règles Firestore qui protègent les données.
3. **Authentication → Sign-in method** : active **Google**.
4. **Authentication → Settings → Domaines autorisés** : ajoute `TONPSEUDO.github.io`.
5. **Firestore Database** : crée la base, puis dans **Règles**, colle le contenu de `firestore.rules`.
   ⚠️ Si tu réutilises ton autre projet, **ajoute** juste le bloc `match /seances_users/...` à tes règles existantes, sans les remplacer.
   Les données sont rangées dans `seances_users/{uid}/sessions/{id}`, donc elles ne touchent pas à ton autre application.

Firestore garde aussi une copie hors-ligne : si le réseau coupe à la salle, tu peux continuer, et tout se synchronise quand la connexion revient.

Si tu avais commencé en mode local, un bouton dans **Données → Sauvegarde** envoie tes séances locales vers le cloud une fois que tu es connecté.

## Mise en ligne sur GitHub Pages

```bash
git init
git add index.html firestore.rules exemple-programme.json README.md
git commit -m "Mes séances"
git branch -M main
git remote add origin https://github.com/TONPSEUDO/seances.git
git push -u origin main
```

Ensuite, sur GitHub : **Settings → Pages → Source : Deploy from a branch → `main` / `(root)`**.
Le site sera à l'adresse `https://TONPSEUDO.github.io/seances/`.

Sur ton téléphone, utilise « Ajouter à l'écran d'accueil » pour l'ouvrir comme une app.

## Tester sur ton PC

La connexion Google ne marche pas si tu ouvres le fichier en double-cliquant (`file://`). Lance plutôt un petit serveur :

```bash
python -m http.server 8000
```

puis ouvre http://localhost:8000. `localhost` est autorisé par défaut dans Firebase.
