# SalleSync - réservation de salles en temps réel

Mini-projet de *Développement d'applications réparties* (LSI 3, Faculté des Sciences de Sfax, 2026-2027).

**Auteur :** Hamdi Ben Amara (travail individuel)

## L'idée

À la faculté, réserver une salle (amphi, salle de TP, labo...) se fait souvent par mail ou au bureau de la scolarité, et personne ne sait en direct si un créneau vient de se libérer. SalleSync est une petite application client/serveur qui permet de :

- voir le planning de toutes les salles sur 14 jours dans une grille ;
- réserver ou annuler un créneau (jusqu'à 4 h d'affilée, entre 8h et 19h) ;
- **être prévenu en direct** quand quelqu'un réserve ou annule ;
- **rejoindre une liste d'attente** : si le créneau que vous voulez est pris et que l'utilisateur annule, la réservation vous est attribuée automatiquement et vous êtes notifié.

## Technologies utilisées

| Technologie | Rôle dans le projet |
|---|---|
| **RMI** | Appels distants du client vers le serveur : lister les salles, réserver, annuler, liste d'attente. Interface `ReservationService`, registre RMI sur le port 1099. |
| **Socket TCP** | Canal de notifications en temps réel (port 9100). Le serveur garde une connexion ouverte par client (un thread par client) et pousse les événements. |
| **Socket UDP** | Sonde légère (port 9200) : le client envoie un `PING` toutes les 3 s, le serveur répond `PONG`. Ça donne l'état du serveur et le temps de réponse dans la barre de statut. |

Trois technologies sont donc utilisées (RMI, TCP, UDP). L'interface est faite en **Swing**.

## Architecture

```
            +---------------------- SERVEUR ----------------------+
            |  ReservationServiceImpl  (logique + sauvegarde)     |
            |      ^ RMI 1099      |                              |
            |      |               v appelle                      |
            |      |        NotificationHub  (TCP 9100)           |
            |      |        StatusResponder  (UDP 9200)           |
            +------|---------------^-----------------^------------+
                   |               |                 |
          appels   |     notifs    |      PING/PONG  |
          RMI      |     (push)    |                 |
            +------v---------------v-----------------v------------+
            |                  CLIENT (Swing)                      |
            |   MainFrame  <-  NotificationListener  +  ServerProbe|
            +------------------------------------------------------+
```

Les rôles sont séparés :

- **RMI** pour tout ce qui est *demande/réponse* (il faut une réponse ou une erreur précise) ;
- **TCP** pour ce que le serveur doit *pousser* sans qu'on le demande ;
- **UDP** pour une information légère et répétée dont on peut perdre un message sans conséquence.

## Organisation du code

```
src/salles/
  common/   Room, Reservation, WaitingEntry, ReservationException,
            ReservationService (interface RMI), Config (ports, horaires)
  server/   ServerApp, ReservationServiceImpl, NotificationHub, StatusResponder
  client/   ClientApp, MainFrame, NotificationListener, ServerProbe
```

Choix techniques :

- Les méthodes du service sont `synchronized` pour éviter que deux clients réservent le même créneau en même temps.
- Le hub TCP utilise un thread par client et une liste `CopyOnWriteArrayList`.
- Les appels RMI du client se font dans un `SwingWorker`, jamais dans le thread graphique, pour que la fenêtre ne se bloque pas.
- Les réservations sont sauvegardées dans `data/reservations.dat` (sérialisation Java) et rechargées au démarrage du serveur.
- Un utilisateur ne peut pas réserver deux salles en même temps.

## Prérequis

- JDK 8 ou plus récent
- Rien d'autre (aucune bibliothèque externe)

## Compilation et lancement

**Windows :** double-clic ou en ligne de commande

```
build.bat
run-server.bat
run-client.bat
```

**Linux / macOS :**

```
./build.sh
./run-server.sh
./run-client.sh
```

Sans script, depuis la racine du projet :

```
javac -encoding UTF-8 -d out $(find src -name "*.java")
java -cp out salles.server.ServerApp
java -cp out salles.client.ClientApp
```

Lancez `run-client` plusieurs fois (une fenêtre par utilisateur) pour voir les notifications arriver en direct.

### Utilisation sur plusieurs machines

1. Sur la machine serveur : `run-server.bat 192.168.1.20` (en mettant son adresse IP locale).
2. Sur chaque client : `run-client.bat 192.168.1.20 MonNom`, ou lancer sans argument et remplir la fenêtre de connexion.
3. Ouvrir les ports 1099, 9100 (TCP) et 9200 (UDP) dans le pare-feu du serveur.

## Scénario de démonstration

1. Lancer le serveur puis deux clients : `Ali` et `Sarra`.
2. Ali sélectionne B12 de 10h à 12h dans la grille et clique sur *Réserver*. Sarra voit la case se colorer et la notification apparaît chez elle.
3. Sarra essaie de réserver 11h-13h : refus (créneau pris).
4. Sarra clique sur *Liste d'attente*.
5. Ali annule sa réservation : Sarra reçoit une alerte et la salle est automatiquement à son nom.
6. Barre du bas : état du serveur en UDP (temps de réponse en ms).

## Pistes d'amélioration

- Authentification des utilisateurs et chiffrement SSL des sockets.
- Base de données à la place de la sérialisation.
- Dockerisation du serveur.
- Réservations récurrentes (cours hebdomadaire).
