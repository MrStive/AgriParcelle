# AgriParcelle Mobile

Client Flutter Offline-First pour le suivi des parcelles, campagnes, interventions,
récoltes et rappels.

## Prérequis

- Flutter 3.44+ / Dart 3.12+
- Android et/ou iOS sont générés localement; les dossiers de plateforme ne sont pas versionnés.

Générez les plateformes une fois, puis récupérez les dépendances :

```bash
flutter create . --platforms=android,ios --org cm.domeni --project-name agriparcelle_mobile
flutter pub get
```

Le fichier `pubspec.yaml` configure SQLCipher pour l’asset natif `sqlite3`. La clé
SQLCipher est aléatoire et conservée via `flutter_secure_storage`; ne la placez pas
dans les arguments de lancement ou dans le dépôt.

## Permissions de plateforme

Ajoutez à `android/app/src/main/AndroidManifest.xml` (dans `<manifest>`) :

```xml
<uses-permission android:name="android.permission.INTERNET" />
<uses-permission android:name="android.permission.ACCESS_COARSE_LOCATION" />
<uses-permission android:name="android.permission.ACCESS_FINE_LOCATION" />
<uses-permission android:name="android.permission.CAMERA" />
<uses-permission android:name="android.permission.POST_NOTIFICATIONS" />
```

Dans `ios/Runner/Info.plist`, ajoutez les descriptions d’usage :

```xml
<key>NSLocationWhenInUseUsageDescription</key>
<string>La localisation sert à relever les parcelles et géolocaliser les photos d’intervention.</string>
<key>NSCameraUsageDescription</key>
<string>La caméra sert à documenter les interventions culturales.</string>
```

Les notifications locales demandent l’autorisation au premier démarrage. Elles
sont planifiées à 8 h, heure locale, et peuvent être désactivées dans les réglages
du système.

## Démarrage

```bash
flutter run \
  --dart-define=API_BASE_URL=http://10.0.2.2:8080 \
  --dart-define=API_TOKEN=<votre-jwt>
```

`10.0.2.2` correspond à `localhost` de la machine hôte depuis l’émulateur Android.
Sur un appareil physique, utilisez l’adresse IP de votre poste. Le JWT est envoyé
comme bearer token à l’API; les exploitations et parcelles téléchargées sont
ensuite disponibles localement.

## Mode hors-ligne

- Exploitations, parcelles, cycles et étapes sont persistés dans SQLite chiffré.
- Les parcelles dessinées ou relevées sont enregistrées localement et ajoutées à
  `sync_queue` avec un UUID v4 stable dans `X-Idempotency-Key`.
- Le catalogue des cultures est téléchargé à l’actualisation. Il est nécessaire
  pour créer une campagne en mode hors-ligne; sans cache du catalogue, l’application
  signale qu’une connexion est requise plutôt que de créer un identifiant fictif.
- Une campagne locale génère un itinéraire de sept étapes à partir de la durée du
  cycle. Les saisies d’étape et de récolte restent disponibles hors-ligne; photos
  compressées et coordonnées GPS sont conservées dans le stockage de l’application.
- Le bilan calcule localement le poids net, le rendement en kg/ha et t/ha, l’écart
  à l’objectif et le coût par kilogramme. L’humidité est stockée sur l’appareil
  jusqu’à ce que l’API la prenne en charge.
- Les rappels sont planifiés localement. Une étape saisie comme réalisée retire
  son rappel correspondant; la liste des rappels est accessible depuis l’accueil.
- Le service relance la synchronisation lorsque le réseau et l’API redeviennent
  accessibles. Les chevauchements HTTP 409 restent en état `CONFLICT`.
- Les tuiles OpenStreetMap visibles sont conservées dans le cache disque de
  `flutter_cache_manager` et réutilisables hors-ligne. Le cache ne précharge pas
  de zones; l’attribution © OpenStreetMap contributors est affichée sur la carte.
- En mode « Marcher », seuls les points GPS d’une précision de 10 m ou meilleure
  sont pris en compte. La surface affichée localement reste provisoire.

## Validation

```bash
flutter analyze
flutter test
```
