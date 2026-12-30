# Protocole de réduction de bruit du Bose QC35

Bose ne publie pas ce protocole. Ce document rassemble ce que d'autres projets ont observé sur de vrais casques, et précise ce qui reste supposé. Aucun code n'a été repris de ces projets : seuls les faits l'ont été.

**Rien de ce qui suit n'a encore été vérifié avec cette application sur un vrai casque.**

## Transport

L'application parle au casque en Bluetooth classique, sur un canal série RFCOMM. Le casque doit déjà être appairé avec le téléphone.

Le canal de contrôle est le plus souvent le 8, parfois le 9. Le choix de la méthode de connexion est expliqué dans [l'ADR 0001](adr/0001-connexion-rfcomm.md).

## Format des paquets

Le protocole est connu sous le nom de BMAP. Chaque paquet a quatre octets d'en-tête, suivis des données :

| Octet | Contenu |
| --- | --- |
| 0 | Bloc |
| 1 | Fonction |
| 2 | Opérateur, dans les 4 bits de poids faible |
| 3 | Longueur des données |
| 4 et suivants | Données |

Opérateurs utilisés ici : `01` lire, `02` écrire puis lire, `03` état, `04` erreur.

Un paquet peut arriver en plusieurs morceaux, et plusieurs paquets peuvent arriver d'un coup. Le casque envoie aussi des paquets que personne n'a demandés (volume, changement de source, appui sur son bouton).

## Échanges

| But | Envoyé | Réponse | Source |
| --- | --- | --- | --- |
| Ouvrir la conversation | `00 01 01 00` | `00 01 03 05 31 2e 30 2e 34` | [1], [2] |
| Lire le niveau | `01 06 01 00` | `01 06 03 02 <niveau> 0b` | [1], [2], [3] |
| Changer le niveau | `01 06 02 01 <niveau>` | `01 06 03 02 <niveau> 0b` | [2], [3], [4] |
| Fonction absente | l'un des deux précédents | `01 06 04 01 04` | [2] |

| Niveau | Code |
| --- | --- |
| Élevée | `01` |
| Faible | `03` |
| Arrêt | `00` |

## Ce qui est établi et ce qui est supposé

- **Établi par des captures :** les échanges du tableau, sur des QC35 et des QC35 II.
- **Établi pour un seul casque :** l'erreur `04` vient d'un QC35 en firmware 1.0.6. La même commande y fonctionne après la mise à jour en 3.0.3 [2]. Les notes de version de Bose, lues dans une copie [7], datent l'ajout de ces niveaux au firmware 1.3.2.
- **Supposé :** le dernier octet, `0b`, serait la liste des niveaux acceptés (bits 0, 1 et 3). L'application l'ignore.
- **Contesté :** l'ouverture `00 01 01 00` est obligatoire selon [5], mais [6] s'en passe. L'application l'envoie toujours et s'en sert pour reconnaître le bon canal.
- **Écarté :** le code `02`, nommé « wind », n'a produit aucun effet sur un QC35 [6].
- **Source indirecte :** le casque revient au niveau Élevée quand on le rallume, selon un extrait de l'assistance Bose et [6]. L'application oublie donc le niveau à la déconnexion.

## Sources

1. [zuorizhijin/BoseSwitch](https://github.com/zuorizhijin/BoseSwitch), captures d'un QC35 II
2. [AlxLifanov/bose-utility-python](https://github.com/AlxLifanov/bose-utility-python), notes prises sur un QC35
3. [jvermillard/unbased](https://github.com/jvermillard/unbased), QC35
4. [airvzxf/bose-connect-app-linux](https://github.com/airvzxf/bose-connect-app-linux), QC35 II
5. [aaronsb/bosectl](https://github.com/aaronsb/bosectl)
6. [danielgjackson/noisecancel](https://github.com/danielgjackson/noisecancel), application Android
7. [bosefirmware/ced](https://github.com/bosefirmware/ced), copie des notes de version

[1]: https://github.com/zuorizhijin/BoseSwitch
[2]: https://github.com/AlxLifanov/bose-utility-python
[3]: https://github.com/jvermillard/unbased
[4]: https://github.com/airvzxf/bose-connect-app-linux
[5]: https://github.com/aaronsb/bosectl
[6]: https://github.com/danielgjackson/noisecancel
[7]: https://github.com/bosefirmware/ced
