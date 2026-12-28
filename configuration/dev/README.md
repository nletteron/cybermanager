# Développement local

Prérequis, compte admin et commandes Windows/Linux des trois serveurs : [README principal](../../README.md#démarrage-windows-et-linux).

Configuration de l'analyse SQL et des templates dans IntelliJ : [inspections IntelliJ](intellij/README.md).

Depuis la racine du dépôt :

```sh
docker compose -f configuration/dev/docker-compose.yml up -d --build
docker compose -f configuration/dev/docker-compose.yml ps
docker compose -f configuration/dev/docker-compose.yml down
```

Ce Compose ne lance que PostgreSQL 16 sur `127.0.0.1:5432`. Base, utilisateur et mot de passe local : `cybermanager`. Il réutilise par défaut le volume existant `cybermanager_cybermanager-postgres-data` ; le déplacement du Compose ne change pas les données.

Les dumps existants ont été déplacés dans `configuration/dev/dumps`. Recréer le conteneur avec la commande `up` ci-dessus pour prendre en compte son nouveau montage ; aucun `down -v` n'est nécessaire. Les identifiants PostgreSQL ne sont appliqués qu'à l'initialisation d'un volume vide : changer une variable ne modifie pas un mot de passe déjà enregistré.

Pour personnaliser le lancement, copier `.env.example` vers `.env`, puis fournir explicitement ce fichier :

```sh
docker compose --env-file configuration/dev/.env -f configuration/dev/docker-compose.yml up -d --build
```

| Variable Compose | Défaut |
| --- | --- |
| `CM_DB_PORT` | `5432` sur l'hôte |
| `CM_DB_PASSWORD` | `cybermanager` |
| `CM_DB_VOLUME_NAME` | `cybermanager_cybermanager-postgres-data` |
| `CM_DATABASE_DUMP_HOST_DIR` | `./dumps`, relatif à `configuration/dev` |

Si le port ou le mot de passe change, fournir aussi `CM_DB_URL` ou `CM_DB_PASSWORD` aux API sur l'hôte. Les variables Compose ne sont pas exportées vers les autres terminaux.

## Scripts Windows

Depuis la racine du dépôt, exécuter les commandes suivantes. Les fichiers `.cmd` peuvent aussi être ouverts depuis l’Explorateur.

```powershell
.\configuration\dev\scripts\windows\setup-dev.cmd
```

Le script réutilise les versions compatibles déjà présentes. Il installe Git, le JDK Temurin 21 et Docker Desktop avec WinGet si nécessaire. Pour Maven et Node.js, il vérifie les empreintes des archives officielles et les déploie dans `%LOCALAPPDATA%\CyberManager\tools`. Il démarre PostgreSQL, installe les modules Maven et prépare les dépendances Angular. Utiliser `setup-dev.cmd -CheckOnly` pour vérifier les prérequis sans installation. [Apache Maven](https://maven.apache.org/install.html) · [Node.js 24 et npm 11.9](https://nodejs.org/en/blog/release/v24.14.0)

Au premier démarrage de Docker Desktop, terminer la configuration demandée par Windows ou Docker. Si Windows demande d’activer WSL 2, exécuter `wsl --install --no-distribution` dans un terminal administrateur, puis redémarrer si Windows le demande. Relancer ensuite le script de préparation. [Prérequis de Docker Desktop sous Windows](https://docs.docker.com/desktop/setup/install/windows-install/) · [Installer avec WinGet](https://learn.microsoft.com/en-us/windows/package-manager/winget/install)

Lancer ensuite les deux commandes dans des terminaux distincts.

```powershell
.\configuration\dev\scripts\windows\start-backends.cmd
.\configuration\dev\scripts\windows\start-frontend.cmd
```

- Le lanceur backend démarre PostgreSQL, construit les deux JAR avec Maven, puis démarre Auth sur `localhost:8081` et CyberManager sur `localhost:8082`. Il attend la disponibilité d’Auth avant de lancer CyberManager et initialise chaque historique Flyway manquant à la version 0 sur la base Docker du projet. Les journaux sont dans `backend/cybermanager-parent/target/dev-logs`. `Ctrl+C` dans ce terminal arrête les deux backends.
- Chaque backend exécute une copie temporaire de son JAR. Les builds suivants peuvent ainsi remplacer les JAR dans `target` pendant que les serveurs tournent. Le lanceur nettoie ses copies à l’arrêt.
- Les lanceurs Windows exécutent le démarrage Docker depuis la racine du dépôt. Ils réutilisent le conteneur PostgreSQL existant, même si son image a changé de nom depuis sa création. Au premier lancement, Compose utilise l’image locale ou la construit à partir du Dockerfile du projet.
- Le lanceur frontend utilise la version de npm indiquée dans `frontend/package.json`, réinstalle les dépendances si nécessaire et ouvre le serveur de développement sur [localhost:4200](http://localhost:4200). `Ctrl+C` dans son terminal arrête Angular.
- Si Windows demande de terminer le programme de commandes après `Ctrl+C`, confirmer avec `O` ou `Y` selon la langue du terminal.
- La configuration Docker de `configuration/dev/.env`, si le fichier existe, est chargée par le lanceur. Pour utiliser une base déjà démarrée ailleurs, fournir `CM_DB_URL`, `CM_DB_USERNAME` et `CM_DB_PASSWORD`. Dans ce cas, gérer les historiques Flyway de cette base avec les [instructions du README principal](../../README.md#initialiser-le-second-historique-flyway).
- Les paramètres `-AuthPort`, `-ApiPort` et `-Port` permettent de changer les ports. Adapter les URL de `frontend/public/runtime-config.js` si les ports des API changent. Le volume PostgreSQL reste disponible entre deux lancements.

## Scripts Linux

Dans trois terminaux distincts :

```bash
bash configuration/dev/scripts/linux/start-auth.sh
```

```bash
bash configuration/dev/scripts/linux/start-cybermanager.sh
```

```bash
bash configuration/dev/scripts/linux/start-frontend.sh
```

Chaque script retrouve la racine du dépôt depuis son emplacement. Les scripts backend installent leurs modules Maven puis lancent l'API en mode `flyway` par défaut ; le script frontend exécute `npm ci` puis `npm start`. Les variables déjà fournies sont conservées. `CM_CONFIG_DIR` permet de choisir un autre répertoire YAML ; les arguments supplémentaires sont transmis au lancement.

Le premier lancement sur le schéma partagé peut nécessiter la [baseline Flyway à 0](../../README.md#initialiser-le-second-historique-flyway). Le mode `hibernate` reste disponible sur une base jetable, sans création du compte administrateur.
