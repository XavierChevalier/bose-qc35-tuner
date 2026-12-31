# ADR 0002 : un widget réduit à une pastille quand le casque n'est pas là

Date : 30 décembre 2026. Statut : accepté, à confirmer sur de vrais téléphones.

## Contexte

Le widget doit prendre le moins de place possible sans casque connecté, puis se déployer en douceur quand le casque se connecte. Android impose trois contraintes :

- une application ne peut pas changer le nombre de cases occupées par son widget ;
- c'est le lanceur qui dessine le widget, dans son propre processus : l'application ne peut pas y exécuter une animation ;
- l'application est rarement en mémoire quand le casque se connecte.

## Dessiner et animer

Le widget est transparent, à l'exception d'un panneau : une pastille de 40 dp sans casque, toute la surface avec. L'utilisateur place la pastille à gauche, au centre ou à droite. La racine est un `LinearLayout`, car `RemoteViews` peut changer sa gravité, mais pas celle d'un enfant dans un `FrameLayout`.

Le réglage se trouve dans l'application et vaut pour tous les widgets. Un écran de configuration par widget s'ouvrirait de force à chaque ajout avant Android 12.

| Option | Résultat |
| --- | --- |
| Jetpack Glance | Le lanceur recrée toutes les vues quand la structure change : rien à animer |
| `ViewFlipper` | L'animation rejoue à chaque mise à jour, même sans changement d'état |
| Une suite de mises à jour rapprochées | Dépend du processus de l'application et des délais du lanceur : saccadé |
| `RemoteViews` et une seule mise en page XML | Le lanceur garde les vues et joue lui-même la transition |

La dernière option est retenue. L'ensemble dure moins d'une demi-seconde :

- `animateLayoutChanges` fait grandir le panneau et glisser les dessins ;
- les trois morceaux du casque (écouteur, arceau, écouteur) se transforment en icônes de niveaux, avec un `animated-selector` par morceau. Android ne sait transformer un tracé qu'en un autre fait des mêmes commandes : ceux de `glyphs.xml` ont tous six courbes ;
- `stateListAnimator` fait apparaître les boutons.

Aucun indicateur tournant : l'icône du niveau demandé respire jusqu'à la réponse du casque. Le mouvement commence après 0,2 s, pour ne pas clignoter si la réponse est immédiate, et s'arrête seul au bout de 30 s.

Règles à respecter dans `NoiseWidget` :

- tous les états et toutes les tailles utilisent la même mise en page, sinon le lanceur recrée les vues ;
- chaque dessin fixe à nouveau tout ce qu'un autre a pu modifier ;
- l'application ne modifie jamais la déclaration de ses composants pendant son fonctionnement, car Android redessine alors ses widgets à partir de rien (voir plus bas) ;
- les dessins qui se transforment sont placés sous les boutons par des marges calculées dans `placeGlyphs` : les hauteurs des textes sont donc fixées dans `dimens.xml` ;
- le panneau garde l'identifiant `@android:id/background` et `clipToOutline`, sinon les lanceurs d'Android 12 et suivants rognent le widget dès le début du repli.

`NoiseWidgetTest` vérifie le résultat avec le code d'Android qui reçoit les mises à jour, image par image. Pour les composants, `ManifestTest` ne surveille que le récepteur de WorkManager.

## Savoir si le casque est connecté

« Connecté » signifie que le téléphone peut lui envoyer du son (profil A2DP). Une connexion Bluetooth quelconque ne suffit pas : l'application en ouvre elle-même une pour régler le niveau.

Trois annonces d'Android réveillent l'application :

- `BluetoothA2dp.ACTION_CONNECTION_STATE_CHANGED` ;
- `BluetoothDevice.ACTION_ACL_DISCONNECTED` ;
- `android.bluetooth.a2dp.profile.action.ACTIVE_DEVICE_CHANGED`, absente de la documentation, mais souvent la seule envoyée quand on coupe le Bluetooth.

Selon les versions, Android en omet certaines. Leur contenu n'est donc pas utilisé : chacune est une occasion de redemander l'état au système. Cet état n'est jamais écrit sur le disque, où il deviendrait faux sans que rien ne le signale.

Quand le casque arrive, l'application lit son niveau deux secondes plus tard, le temps que le téléphone finisse d'ouvrir ses propres canaux. Un échec de cette lecture reste silencieux, puisque personne ne l'a demandée.

## WorkManager, sans son récepteur de redémarrage

Une conversation avec le casque peut durer plus longtemps que ce qu'Android accorde à un récepteur : WorkManager prend le relais. Or il active son composant `RescheduleReceiver` quand un travail attend, puis le désactive. À chaque fois, Android considère que l'application a changé : il efface le contenu de ses widgets, puis lui demande de les redessiner. Le widget clignoterait après chaque appui. Pire, tant que le niveau resterait illisible, chaque dessin provoquerait une nouvelle lecture, donc un nouveau dessin.

Le manifeste retire donc ce récepteur. Il ne sert qu'à reprendre les travaux après un redémarrage du téléphone, ce qui n'a pas de sens pour un appui sur un bouton. `ManifestTest` échoue s'il revient.

## Conséquences

- Le déploiement précède de deux à trois secondes l'affichage du niveau.
- Si une mise à jour arrive pendant que l'utilisateur fait défiler les pages de l'écran d'accueil, le défilement peut se figer environ 0,3 s : la transition d'Android s'étend aux vues du lanceur, et un widget ne peut pas l'en empêcher.
- Chaque lanceur affiche les widgets à sa façon. Au pire, le widget devrait changer de taille sans animation.
