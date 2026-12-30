# QC35 Tuner

Une application Android et son widget pour régler la réduction de bruit d'un casque Bose QC35 : élevée, faible ou arrêt.

<p>
  <img src="docs/screenshots/high.png" width="200" alt="Écran de l'application, réduction de bruit élevée">
  <img src="docs/screenshots/off-dark.png" width="200" alt="Écran de l'application en thème sombre, réduction de bruit à l'arrêt">
  <img src="docs/screenshots/unreachable.png" width="200" alt="Écran de l'application quand le casque est injoignable">
</p>
<p><img src="docs/screenshots/widget-tall.png" width="260" alt="Widget avec trois boutons : élevée, faible, arrêt"></p>

> **À savoir :** l'application n'a encore été essayée ni sur un téléphone ni sur un vrai casque. Les tests automatiques vérifient son comportement face à un casque simulé, à partir d'échanges que d'autres projets ont enregistrés sur de vrais QC35.

## Utiliser l'application

Il faut un téléphone sous Android 8.0 ou plus récent, et un QC35 ou QC35 II déjà associé dans les réglages Bluetooth.

1. Ouvrez l'application et autorisez l'accès aux appareils à proximité (demandé à partir d'Android 12).
2. Choisissez un niveau.
3. Touchez « Ajouter le widget » pour retrouver les trois boutons sur l'écran d'accueil.

Si le casque est injoignable, vérifiez qu'il est allumé et fermez l'application Bose : il n'accepte qu'une connexion de contrôle à la fois. Un QC35 de première génération doit avoir un logiciel en version 1.3.2 ou plus récente.

## Construire

Il faut un JDK 21 et le SDK Android 37.2. Android Studio installe les deux.

```sh
./gradlew :app:installDebug    # installe sur le téléphone branché
./gradlew :app:assembleRelease # version optimisée, non signée
```

## Vérifier

```sh
./gradlew ktlintCheck :protocol:test :app:testDebugUnitTest :app:lintDebug
./gradlew :app:testDebugUnitTest -Pscreenshots # redessine docs/screenshots
```

Les tests s'exécutent sans téléphone ni casque. L'intégration continue lance les mêmes vérifications sur chaque pull request, et construit la version optimisée.

## Organisation du code

| Emplacement | Rôle |
| --- | --- |
| `:protocol` | Format des paquets et conversation avec le casque. Kotlin pur, sans Android |
| `:app` `headphones` | Règles de l'application : quel casque, quel niveau, quel problème. Définit les interfaces dont elle a besoin |
| `:app` `bluetooth` | Connexion au casque et liste des casques associés |
| `:app` `storage` | Casque choisi et dernier niveau connu |
| `:app` `ui` | Écran en Jetpack Compose |
| `:app` `widget` | Widget en Jetpack Glance |

`AppContainer` assemble le tout. `NoiseController` est le seul point de passage vers le casque, commun à l'écran et au widget : un seul échange a lieu à la fois, et le dernier niveau demandé l'emporte.

Pour aller plus loin :

- [le protocole](docs/PROTOCOL.md), avec ce qui est prouvé et ce qui est supposé ;
- [le choix de la méthode de connexion](docs/adr/0001-connexion-rfcomm.md).

## Sécurité et vie privée

- Une seule autorisation est demandée à l'utilisateur : parler aux appareils Bluetooth déjà associés. L'application n'a accès ni à Internet, ni à la position, ni à la recherche d'appareils. Un test échoue si une autorisation s'ajoute.
- L'adresse du casque reste sur le téléphone, hors des sauvegardes, et n'est jamais écrite dans les journaux.
- Seuls des paquets de lecture et de réglage du niveau sont envoyés au casque.
- La distribution Gradle est vérifiée par somme de contrôle, et les actions de l'intégration continue sont figées par identifiant de commit.

## Limites connues

- Si le casque ne publie pas son port série, la connexion passe par une méthode privée d'Android, tolérée jusqu'à Android 17 mais sans garantie pour la suite.
- Un changement fait avec le bouton du casque n'apparaît qu'à la prochaine ouverture de l'application.
- Le casque revient au niveau élevé quand on le rallume. L'application oublie alors le niveau affiché, sans réappliquer le précédent.

## Mentions

Projet indépendant, sans lien avec Bose. « Bose », « QC » et « QuietComfort » sont des marques de Bose Corporation.
