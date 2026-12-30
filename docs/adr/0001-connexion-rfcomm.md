# ADR 0001 : comment joindre le canal de contrôle du QC35

Date : 30 décembre 2026. Statut : accepté, à confirmer sur un vrai casque.

## Contexte

Android ne documente qu'une façon d'ouvrir un canal RFCOMM : donner l'identifiant d'un service (UUID), que le système cherche dans la liste publiée par le casque. Le service attendu est le port série standard, `00001101-0000-1000-8000-00805F9B34FB`.

Or cette liste varie d'un casque à l'autre :

- deux journaux publics de QC35 II en firmware 4.8.1 contiennent ce service ([bug Debian 1060795](https://bugs.debian.org/1060795), [forum Garuda](https://forum.garudalinux.org/t/22962)) ;
- un autre QC35 II dans la même version ne le publiait pas ([bose-connect-app-linux](https://github.com/airvzxf/bose-connect-app-linux)) ;
- un QC35 ne publiait qu'un service sans nom, sur le canal 9 ([bose-utility-python](https://github.com/AlxLifanov/bose-utility-python)).

## Options étudiées

| Option | Avantage | Inconvénient |
| --- | --- | --- |
| UUID seul | API publique uniquement | Échoue si le casque ne publie pas le service |
| Canal 8 seul | Direct | Méthode privée d'Android, et le canal est parfois le 9 |
| UUID, puis canal 8, puis canal 9 | Couvre tous les cas observés | Une méthode privée en secours |
| Bluetooth Low Energy | API publique | Aucun exemple trouvé de réglage du QC35 par cette voie |
| Passer par l'application Bose | Rien à décoder | Aucune interface publique trouvée |

## Décision

L'application essaie dans l'ordre l'UUID, le canal 8, puis le canal 9. Un canal n'est retenu que si le casque y répond à l'ouverture du protocole.

Les canaux fixes passent par `BluetoothDevice.createRfcommSocket(int)`, appelée par réflexion. Google classe cette méthode « unsupported » d'Android 9 à 17 : elle est absente de la documentation mais autorisée, quelle que soit la version visée par l'application.

Chaque façon de se connecter est une implémentation de `HeadphonesSocketFactory`. En ajouter ou en retirer une ne touche que `AppContainer.waysToReachQc35`.

## Conséquences

- Si une version future d'Android bloque la méthode privée, l'échec devient une `IOException` ordinaire : la voie publique continue de fonctionner, et l'application affiche « casque injoignable » si elle ne suffit pas.
- Le rapport de pré-lancement du Play Store signalera un appel à une interface non publique. C'est un avertissement, pas un refus.
- Un échec rapide fait passer au canal suivant. Un échec lent signifie que le casque est éteint ou absent : l'application s'arrête là, au lieu de répéter une attente de plusieurs secondes.
- Le casque n'accepte qu'une connexion de contrôle à la fois, et son canal reste occupé un court instant après une fermeture. L'application ferme donc la connexion après chaque échange et refait un tour, après une pause d'une seconde, si le premier échoue vite.
