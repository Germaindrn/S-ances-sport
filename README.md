# Mes séances

Une app Android native est dans [`android/`](android/) : mêmes écrans, même synchro Firebase. Les deux sont toujours mises à jour ensemble.

Une page web (un seul fichier `index.html`) pour suivre tes séances de muscu : séries, répétitions, poids, minuteur de repos, historique et progression. Pour les programmes, tu importes un JSON généré par une IA, et tu peux exporter ce que tu as fait.

## Les 4 onglets

| Onglet | Ce qu'on y fait |
|---|---|
| **À faire** | Les séances prévues (importées ou « Refaire »). Bouton **Commencer**. Tu peux changer la date ou supprimer une séance. |
| **Séance** | La séance en cours : reps et kg pour chaque série, ✓ pour valider (ça lance le minuteur de repos), ajouter ou retirer des séries et des exercices. Affiche l'objectif et ce que tu as fait la dernière fois. |
| **Historique** | Les séances terminées (volume, durée, détail), et une vue **Progression** par exercice (record, 1RM estimé, courbe). |
| **Paramètres** | Une liste de sous-pages : Programme par IA (prompt, import), Entraînement (repos par défaut), Apparence (fond, verre), Synchronisation, Exporter et sauvegarder. |

## Comment ça marche avec l'IA

1. **Paramètres → Programme par IA** : écris ton objectif, puis clique sur **Copier le prompt**.
   Le prompt contient le format JSON attendu et tes dernières séances.
2. Colle-le dans ChatGPT, Claude, etc.
3. Copie la réponse dans **Paramètres → Programme par IA → Importer la réponse**, clique sur **Vérifier** puis sur **Importer**.
   L'import retire tout seul les balises ```json et le texte autour du JSON, et accepte aussi les clés en français.
4. Les séances apparaissent dans **À faire**.

Le format est montré dans `exemple-programme.json`. Tu peux aussi le revoir dans **Paramètres → Programme par IA**, sous « Format JSON accepté ».

## Synchronisation entre appareils (Firebase Realtime Database)

Sans synchro, l'app marche quand même : les séances restent dans le navigateur de l'appareil.

Rien n'est écrit dans le code : l'URL de la base et le code de synchro se saisissent sur chaque appareil, dans **Paramètres → Synchronisation**, et restent dans son navigateur.

### Préparer la base (une seule fois)

1. Dans la [console Firebase](https://console.firebase.google.com), crée un projet.
2. Va dans **Realtime Database**, clique sur **Créer une base de données**, choisis une région (ex. Belgique, `europe-west1`) et le mode verrouillé.
3. Dans l'onglet **Règles**, colle le contenu de `database.rules.json` et clique sur **Publier**.
4. Copie l'URL de la base, affichée en haut de la console Realtime Database, onglet **Données**. Elle ressemble à `https://mon-projet-default-rtdb.europe-west1.firebasedatabase.app`.

### Configurer les appareils

1. Sur le premier appareil, va dans **Paramètres → Synchronisation**. Colle l'URL de la base, clique sur **Générer** pour créer un code de synchro, puis sur **Connecter**.
   Les séances déjà enregistrées sur cet appareil sont envoyées dans la base.
2. Sur ce même appareil, clique sur **Copier le lien pour un autre appareil**, puis ouvre ce lien sur ton autre appareil : la synchro s'y configure toute seule.
   Tu peux aussi saisir à la main la même URL et le même code.

Le code de synchro sert de mot de passe : les règles interdisent de lister la base, donc il faut connaître le code pour lire ou écrire tes séances. Garde-le pour toi.

Les données sont rangées dans `seances/<code>/sessions/<id>`. Si le réseau coupe à la salle, tu peux continuer : tout part dès que la connexion revient. Si une même séance a été modifiée sur deux appareils, c'est la modification la plus récente qui est gardée.

## Mise en ligne

Le site est publié avec GitHub Pages depuis https://github.com/Germaindrn/S-ances-sport (Settings → Pages → `main` / `(root)`).
Il est accessible à l'adresse https://germaindrn.github.io/S-ances-sport/.

Sur ton téléphone, utilise « Ajouter à l'écran d'accueil » pour l'ouvrir comme une app.

## Tester sur ton PC

Lance un petit serveur dans le dossier :

```bash
python -m http.server 8000
```

puis ouvre http://localhost:8000.
