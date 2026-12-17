# Séances — app Android

App native (Kotlin, Jetpack Compose) jumelle de la PWA à la racine du dépôt (`../index.html`) (https://germaindrn.github.io/S-ances-sport/).

## Règle de parité

- Toute fonction ajoutée ou modifiée ici doit l'être aussi dans la PWA, et inversement : mêmes écrans, mêmes textes, même organisation (onglets À faire / Séance / Historique / Paramètres, Paramètres en sous-pages).
- Même format de données Firebase Realtime Database : `seances/<code>/sessions/<id>`, fusion par `updatedAt`, suppressions en tombstones `{id, deleted:true, updatedAt}`. Voir `data/Model.kt` (`sessionFromJson` / `toJson`) et `fixSession` dans `../index.html`.
- Aucune URL de base ni code de synchro dans le code : ils sont saisis sur l'appareil (ou collés depuis le lien copié sur le site, `#db=…&k=…`).
- Design : `../../golf/DESIGN.md` + `../DESIGN.md`.

## Construire et installer

```sh
JAVA_HOME="/c/Program Files/Android/Android Studio/jbr" ./gradlew assembleDebug
"$LOCALAPPDATA/Android/Sdk/platform-tools/adb.exe" install -r app/build/outputs/apk/debug/app-debug.apk
```

## Repères

- `data/` : modèle, logique (charge suggérée, durée estimée…), import/export IA, `Store` (fichiers locaux), `Cloud` (REST + SSE, pas de SDK Firebase).
- `ui/Glass.kt` : verre liquide (shader AGSL repris de l'appli golf) ; `ui/Design.kt` : tokens et composants.
- `AppModel.kt` : état et actions, équivalent de `state` / `actions` dans la PWA.
