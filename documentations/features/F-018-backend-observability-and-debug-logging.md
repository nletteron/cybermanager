# Feature ID: F-018

## Nom

Journalisation backend des flux API et erreurs de domaine

## Contexte

Le backend doit fournir une observabilite suffisante pour comprendre les jeux de requetes entrants, les erreurs metier et les echecs techniques sans devoir reproduire chaque cas en debug local. La journalisation doit aider au diagnostic tout en respectant les contraintes de securite.

## Acteurs

- Developpeur backend
- Support applicatif
- Administrateur technique

## Objectif

Tracer les appels entrants de l'API, les points d'orchestration importants, les erreurs de domaine et les erreurs techniques avec des messages exploitables et des niveaux de log coherents.

## Bounded context

- auth
- users
- customer
- subscription
- product
- monitoring
- reporting
- sales
- session

## Regles metier

- toute requete API entrante importante doit etre visible en `info` ou `debug` avec un contexte minimal exploitable
- les erreurs de domaine doivent apparaitre dans les logs avec leur code, leur message et le contexte fonctionnel utile
- les erreurs techniques inattendues doivent etre journalisees avec la cause et le point de rupture
- les traitements applicatifs ou de domaine complexes peuvent produire des logs `debug` intermediaires pour faciliter le diagnostic
- aucun log backend ne doit exposer de mot de passe, token, secret, donnees bancaires ou charge utile sensible complete
- la journalisation doit rester centralisee et coherente entre controller, application, domaine et infrastructure

## Backend

### Cas d'usage
- journaliser les entrees et sorties des use cases critiques
- journaliser les erreurs metier attendues et les erreurs techniques inattendues
- enrichir la lecture des requetes API avec les parametres, identifiants fonctionnels et compteurs utiles

### Domain
- exceptions metier explicites
- erreurs de validation et de regles metier visibles en log
- services de domaine complexes eligibles a des traces `debug`

### Application
- use cases avec traces d'entree, de resultat et de contexte
- propagation propre des exceptions metier vers l'API
- correlation des messages de log autour d'une execution applicative

### Infrastructure
- filtres, interceptors ou adapters de journalisation des appels HTTP
- adaptateurs de persistance ou clients externes journalisant les anomalies utiles
- aucune fuite d'information sensible dans les traces techniques
- le cache du corps des requetes HTTP est borne a 1 500 octets ; cette limite concerne uniquement la journalisation, jamais la charge utile transmise au controller
- lorsqu'une requete atteint cette limite, le log du corps est remplace par `<payload truncated>` : une copie partielle de JSON ne doit pas exposer un secret dont la valeur serait coupee avant sa fin
- Le Compose de production utilise le pilote Docker `json-file` pour PostgreSQL, Auth, CyberManager et le frontend, avec une limite de 10 Mo par fichier et de 30 fichiers par conteneur.
- Auth et l'API metier ecrivent aussi dans `logs/auth/auth.log` et `logs/cybermanager/api.log` du [dossier installe](../../configuration/prod/README.md), avec la rotation Spring Boot.

### API
- GET /api/...
- POST /api/...
- PUT /api/...
- DELETE /api/...
- les jeux de requetes entrants doivent etre observables sans journaliser integralement toutes les charges utiles

## Frontend

### Ecrans
- sans impact fonctionnel direct

### Composants
- sans impact obligatoire

### Appels API
- le frontend beneficie d'erreurs backend mieux tracees et plus faciles a rapprocher d'un incident

### Navigation et comportements UI
- sans impact direct sur la navigation

## Criteres d'acceptation

- un appel API entrant peut etre rattache a un log d'entree et a un resultat ou une erreur
- une erreur de domaine attendue laisse une trace exploitable dans les logs backend
- une erreur technique inattendue laisse une trace detaillee sans exposer de donnees sensibles
- les traitements backend complexes disposent de traces `debug` utiles au diagnostic
- la politique de journalisation est suffisamment centralisee pour etre appliquee de facon homogene sur les bounded contexts
