# Livraison Docker de production

## Générer la livraison

Sur le poste de build, prévoir Docker Desktop en mode conteneurs Linux, Maven et Java 21. Depuis la racine du dépôt, exécuter dans PowerShell le script de livraison.

```powershell
powershell.exe -NoProfile -ExecutionPolicy RemoteSigned -File configuration/prod/build-release.ps1
```

Git conserve la structure de `packages/cybermanager`, y compris les dossiers vides, les modèles de configuration et les lanceurs. Le script complète ce dossier après un clonage en générant l’archive Docker et son manifeste. Ces deux fichiers, les secrets locaux, les dumps et les journaux restent hors Git. Pour conserver plusieurs livraisons, ajouter `-OutputDirectory` avec un chemin encore libre. Les postes cibles doivent pouvoir exécuter l’architecture des images construites.

| Image | Source du tag | Port interne |
| --- | --- | --- |
| `cybermanager-front` | `version` dans `frontend/package.json` | 80 |
| `cybermanager-auth` | Version Maven effective du module `cm-auth-api` | 8081 |
| `cybermanager-api` | Version Maven effective du module `cm-api` | 8082 |
| `cybermanager-db` | Tag de l’image de base dans `database/Dockerfile` | 5432 |

Le script exporte les quatre images dans une archive Docker. Le manifeste enregistre leur référence et leur identifiant. Le lanceur vérifie ces identifiants avant chaque démarrage et importe l’archive dès qu’une image manque ou diffère.

## Installer sur un poste Windows

1. Installer et initialiser Docker Desktop en mode conteneurs Linux.
2. Copier le dossier complet `packages/cybermanager` sur le Bureau ou dans un autre dossier local accessible à Docker Desktop. Il contient les fichiers nécessaires au lancement.
3. Double-cliquer sur `demarrer.cmd`. Le lanceur ouvre CyberManager dans le navigateur par défaut dès que les services sont prêts. L’adresse par défaut est [http://127.0.0.1:8080](http://127.0.0.1:8080).

```text
cybermanager/
  demarrer.cmd
  demarrer.ps1
  docker-compose.yml
  README.md
  images/
    cybermanager.tar
    manifest.json
  configurations/
    .env.example
    .env                      # créé au premier démarrage
    auth/
    cybermanager/
    database/
    frontend/
  logs/
    auth/auth.log
    cybermanager/api.log
    frontend/access.log
    frontend/error.log
  dumps/
```

Après installation de Docker Desktop, le lanceur peut importer les images et démarrer hors ligne. La première exécution crée `configurations/.env` avec un mot de passe PostgreSQL et un secret JWT aléatoires propres à l’installation. Conserver ce fichier pour les relances et les mises à jour.

La première installation sur un volume neuf active la baseline Flyway à la version 0. Les deux API appliquent leurs migrations dans le schéma `cybermanager`, chacune avec sa propre table d’historique, puis Hibernate valide le schéma. Après le premier démarrage réussi, régler `CM_FLYWAY_BASELINE_ON_MIGRATE=false` dans `.env` et relancer.

Connectez-vous avec le compte initial `admin@cybermanager.local` et le mot de passe `admin123`, puis changez ce mot de passe avant d’ouvrir l’accès aux utilisateurs.

## Modifier les configurations et relancer

Modifier les fichiers dans `configurations/`, puis double-cliquer de nouveau sur `demarrer.cmd`. Le script recrée les conteneurs dans l’ordre PostgreSQL, Auth, API métier, frontend, et attend leurs contrôles de santé. Le volume de données, les dumps et les journaux sont conservés. Les utilisateurs se reconnectent après la relance d’Auth.

| Emplacement | Contenu |
| --- | --- |
| `configurations/.env` | Secrets, port et adresse d’écoute, URL des API, niveaux de logs, emplacement des dumps. |
| `configurations/auth/` | YAML Spring et migrations externes d’Auth. |
| `configurations/cybermanager/` | YAML Spring, migrations externes et catalogue `error.json` de l’API métier. |
| `configurations/database/` | `postgresql.conf`, `pg_hba.conf` et scripts d’initialisation pour un volume neuf. |
| `configurations/frontend/default.conf` | Configuration Nginx et proxy vers les deux API. |

Les configurations sont montées en lecture seule. La variable `CM_DB_MODE` est fixée à `flyway`. Pour modifier le mot de passe d’une base déjà créée, changer le mot de passe du rôle PostgreSQL et adapter `CM_DB_PASSWORD`. Le script PostgreSQL n’applique la valeur initiale qu’à la création du volume.

| Paramètres de `.env` | Valeurs usuelles |
| --- | --- |
| `CM_FRONT_BIND`, `CM_FRONT_PORT` | `127.0.0.1`, `8080`. Sur un réseau, renseigner l’adresse d’écoute du poste serveur. |
| `CM_AUTH_API_URL`, `CM_API_URL` | `/auth-api` et `/api`. Le frontend charge ces valeurs au démarrage. |
| `CM_DB_VOLUME_NAME` | `cybermanager-prod-postgres-data`. Utiliser le même nom lors des mises à jour. |
| `CM_DATABASE_BACKUP_CONTAINER` | `cybermanager-prod-db`. Le service de sauvegarde utilise ce nom. |
| `CM_DATABASE_DUMP_HOST_DIR` | `./dumps`. Pour le déplacer, renseigner le chemin absolu d’un dossier existant. |
| `CM_DOCKER_SOCKET`, `CM_DOCKER_GID` | `/var/run/docker.sock` et groupe numérique du socket, `0` par défaut avec Docker Desktop. L’API métier utilise ce socket pour exécuter les sauvegardes. |
| `CM_AUTH_LOG_LEVEL`, `CM_AUTH_HTTP_LOG_LEVEL`, `CM_LOG_LEVEL`, `CM_HTTP_LOG_LEVEL` | `INFO`. |
| `CM_JAVA_TOOL_OPTIONS` | `-XX:MaxRAMPercentage=75.0`. |
| `CM_DATABASE_DUMP_MAX_SIZE` | `1GB`. En cas de changement, ajuster aussi `client_max_body_size` dans Nginx. |

Les logs Auth et API sont soumis à la rotation Spring Boot. Les journaux Nginx sont écrits directement dans `logs/frontend/` et leur taille est à surveiller. Les journaux Docker restent disponibles, notamment pour PostgreSQL et les erreurs avant le démarrage des serveurs.

Depuis le dossier installé, utiliser ces commandes pour contrôler l’état ou arrêter l’application.

```powershell
.\demarrer.cmd status
.\demarrer.cmd stop
```

Chaque installation complète sur un poste utilise sa propre base. Pour partager les mêmes données entre plusieurs postes, démarrer une seule installation sur un poste serveur, publier son port frontend sur le réseau voulu et ouvrir son URL depuis les autres postes. Le Compose expose HTTP. Pour utiliser HTTPS, placer un frontal TLS devant Nginx.

## Mettre à jour

1. Sauvegarder la base via l’application et conserver le dump, le fichier `.env` et les personnalisations de configuration.
2. Arrêter l’ancienne livraison avec `demarrer.cmd stop`.
3. Installer le nouveau dossier `cybermanager` avec son archive, son manifeste et ses configurations. Reprendre le fichier `.env` précédent et reporter les personnalisations sur les nouvelles configurations. Garder les migrations livrées avec les nouvelles images.
4. Relancer avec `demarrer.cmd`. Flyway applique les nouvelles migrations au démarrage et le volume PostgreSQL existant est réutilisé.

Les migrations Flyway déjà appliquées gardent leur contenu et leur numérotation. Un retour à des images antérieures exige une base compatible avec cette version.
