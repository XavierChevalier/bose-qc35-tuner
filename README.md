# QC35 Tuner

Une application Android et son widget pour régler la réduction de bruit d'un casque Bose QC35 : élevée, faible ou arrêt.

<p>
  <img src="docs/screenshots/high.png" width="200" alt="Écran de l'application, réduction de bruit élevée">
  <img src="docs/screenshots/off-dark.png" width="200" alt="Écran de l'application en thème sombre, réduction de bruit à l'arrêt">
  <img src="docs/screenshots/unreachable.png" width="200" alt="Écran de l'application quand le casque est injoignable">
</p>

Sans casque connecté, le widget se réduit à une petite pastille. Quand le casque se connecte, elle s'étire et le dessin du casque se transforme en trois niveaux :

<p><img src="docs/screenshots/widget-unfolding.png" width="560" alt="Six étapes du déploiement du widget, de la pastille aux trois boutons"></p>

> **À savoir :** l'application n'a encore été essayée ni sur un téléphone ni sur un vrai casque. Les tests automatiques vérifient son comportement face à un casque simulé, à partir d'échanges que d'autres projets ont enregistrés sur de vrais QC35.

## Utiliser l'application

Il faut un téléphone sous Android 8.0 ou plus récent, et un QC35 ou QC35 II déjà associé dans les réglages Bluetooth.

1. Ouvrez l'application et autorisez l'accès aux appareils à proximité (demandé à partir d'Android 12).
2. Choisissez un niveau.
3. Touchez « Ajouter le widget » pour retrouver les trois boutons sur l'écran d'accueil. Un appui long permet d'en changer la taille. Si la place manque, il ne reste que les icônes.

Tant que le casque n'est pas connecté, toucher la pastille ouvre l'application.

Une fois le widget en place, l'application propose de ranger la pastille à gauche, au centre ou à droite de ses cases. Le widget se déploie alors depuis ce côté. Le réglage vaut pour tous les exemplaires du widget.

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
| `:app` `storage` | Casque choisi, dernier niveau connu et position de la pastille |
| `:app` `ui` | Écran en Jetpack Compose |
| `:app` `widget` | Widget, et suivi de la connexion du casque |

`AppContainer` assemble le tout. `NoiseController` est le seul point de passage vers le casque, commun à l'écran et au widget : un seul échange a lieu à la fois, et le dernier niveau demandé l'emporte.

Pour aller plus loin :

- [le protocole](docs/PROTOCOL.md), avec ce qui est prouvé et ce qui est supposé ;
- [le choix de la méthode de connexion](docs/adr/0001-connexion-rfcomm.md) ;
- [le fonctionnement du widget](docs/adr/0002-widget-pastille.md).

## Sécurité et vie privée

- Une seule autorisation est demandée à l'utilisateur : parler aux appareils Bluetooth déjà associés. L'application n'a accès ni à Internet, ni à la position, ni à la recherche d'appareils. Un test échoue si une autorisation s'ajoute.
- L'adresse du casque reste sur le téléphone, hors des sauvegardes, et n'est jamais écrite dans les journaux.
- Seuls des paquets de lecture et de réglage du niveau sont envoyés au casque.
- La distribution Gradle est vérifiée par somme de contrôle, et les actions de l'intégration continue sont figées par identifiant de commit.

## Limites connues

- Si le casque ne publie pas son port série, la connexion passe par une méthode privée d'Android, tolérée jusqu'à Android 17 mais sans garantie pour la suite.
- Un changement fait avec le bouton du casque n'apparaît qu'à la prochaine ouverture de l'application ou à la prochaine connexion.
- Le casque revient au niveau élevé quand on le rallume. L'application lit alors le niveau, sans réappliquer le précédent. Cette lecture occupe brièvement la connexion de contrôle du casque, même si le widget n'est pas installé.
- Le widget réduit garde ses cases sur l'écran d'accueil : Android ne laisse pas une application les libérer. Le reste de leur surface est transparent.
- L'animation n'est visible que si l'écran d'accueil est affiché au moment de la connexion, et si les animations d'Android sont actives. Sinon, le widget est directement dans le bon état.
- Quand on coupe le Bluetooth du téléphone, le widget peut rester déployé sous Android 8, et sous Android 11 à 13 si le son sortait ailleurs que sur le casque. Il se replie au premier appui.
- Si vous fermez l'application en la balayant hors de la liste des applications récentes, juste après avoir choisi un niveau, le widget peut rester sur « réglage en cours » jusqu'à la prochaine connexion ou au prochain appui.
- Un casque dont l'option « Audio multimédia » est désactivée dans les réglages Bluetooth compte comme non connecté.
- Certains téléphones, dont ceux de Xiaomi, peuvent empêcher une application fermée de réagir à une connexion. Il faut alors l'autoriser à démarrer automatiquement.

## Mentions

Projet indépendant, sans lien avec Bose. « Bose », « QC » et « QuietComfort » sont des marques de Bose Corporation.
