# Feature ID: F-014

## Nom

Monitoring operationnel avec synthese financiere

## Contexte

Le personnel du cybercafe a besoin d'un ecran de pilotage de la journee qui montre a la fois les clients actifs ou passes, l'etat courant de leur session et une synthese financiere exploitable immediatement.

## Acteurs

- Employe du cybercafe
- Administrateur

## Objectif

Afficher une vue operationnelle compacte de la journee avec detail client, etats de session, ventes structurees et agregats financiers consolides.

## Bounded context

- monitoring
- session
- sales
- customer

## Regles metier

- le monitoring ouvre la journee courante et permet de choisir une periode dont les deux dates sont incluses
- le type visible d'un client est `Client` ou `Abonne`
- L'état visible correspond à la dernière session du client démarrée dans la période. Sans session démarrée sur la période, l'état affiché est `Terminee`.
- Les clients affichés ont au moins une vente, un démarrage de session, une dette encore ouverte créée dans la période, un temps de connexion facturé ou un cadeau offert dans la période.
- l'argent encaisse correspond aux ventes de la periode, deduction faite des dettes encore ouvertes rattachees a ces ventes
- les dettes actuelles totalisent les dettes encore ouvertes creees pendant la periode pour les clients correspondant aux filtres
- `Calcul TVA` additionne la TVA des achats de la période et des clients correspondant aux filtres, y compris les achats à crédit. Le calcul applique directement le taux au montant de l'achat (`montant × taux / 100`) et arrondit au centime.
- La TVA des nouveaux achats est conservée au moment de la vente ou du règlement de la session. Le tableau distingue `Taux actuel` pour une TVA historique reconstituée et `Non renseignée` quand elle reste indéterminable. [Règles de consultation de la TVA](F-027-vat-report.md)
- Pour une session facturée à la clôture, la date d'achat correspond au règlement ou au transfert en dette lors de la clôture de journée. Les sessions réglées d'avant l'enregistrement de cette date sont rattachées à leur date de fin.
- le detail affiche les ventes sous forme structuree : nom, quantite, prix
- le detail affiche les manipulations de session en francais avec le format `JJ/MM/AAAA HH:mm`
- le monitoring ne doit pas obliger l'utilisateur a changer de page pour consulter le detail d'un client

## Backend

### Cas d'usage

- GetDailyLiveCafeView
- GetTodayCustomerActivity

### Application

- DailyCustomerView
- DailyCustomerActivityView
- MonitoringApplicationService

### Infrastructure

- MonitoringQueryAdapter

### API

- GET /api/day-monitoring/customers
- GET /api/day-monitoring/customers/{id}
- `GET /api/day-monitoring/customers/vat` retourne les lignes d'achat triées de la plus récente à la plus ancienne. Le champ `vatAmount` peut être nul et `reconstructed` signale une TVA reconstituée.
- Les trois routes acceptent `startDate` et `endDate` au format `YYYY-MM-DD`. Une seule date sélectionne cette journée. Sans date, la journée courante est utilisée. Une plage inversée retourne HTTP 400.

### Contrats API attendus

- La liste retourne `customerId`, `name`, `type`, `remainingMinutes`, `consumedMinutes`, `purchasesTotal`, `debtTotal`, `collectedTotal`, `state`, `vatTotal` et `missingVatCount`.
- Le détail retourne `sales`, `sessions`, `gifts`, `totalCollected` et `totalDebtCreated`.
- Avec `includeCollections=true`, la liste ajoute le détail des ventes, le montant de leur dette ouverte et le montant encaissé calculé à partir de ces mêmes ventes. Les cadeaux sont exclus des recettes et de la TVA.
- chaque ligne de vente du detail retourne aussi si elle est associee a une dette ouverte
- chaque session du detail retourne un libelle, une date de demarrage et une date d'arret
- les montants sont deja calcules cote backend avec des regles metier coherentes pour les dettes ouvertes

## Frontend

### Ecrans

- écran `Dashboard`

### Navigation et comportements UI

- l'ecran affiche en tete un encart `Argent encaissé` et un encart `Dettes actuelles`
- Les encarts du haut portent sur tous les clients qui correspondent aux filtres, sur l'ensemble des pages.
- Un clic sur `Dettes actuelles` ouvre le menu Dettes. Un clic sur `Argent encaissé` affiche chaque vente, sa dette déduite et son encaissement dans le panneau de droite. Les lignes et les totaux suivent les filtres par période, client, état et dette.
- Le détail de `Calcul TVA` s'ouvre au clic ou au glisser-déposer de l'encart dans le panneau de droite. Le tableau affiche le libellé, la date d'achat, le client et la TVA, avec le statut de reconstitution ou d'absence si nécessaire. Son contenu suit les mêmes filtres de clients que l'encart.
- la liste affiche au minimum `Client`, `Type`, `Temps`, `Achats`, `Dette`, `Etat`
- la liste propose des filtres `client`, `etat`, `dette oui/non`, `clients par page`, `Date de début` et `Date de fin`
- L'écran demande deux dates. Le bouton `Appliquer la période` charge la nouvelle plage, revient à la première page et ferme le détail client ou TVA. Le détail des encaissements reste ouvert et affiche la nouvelle période.
- la liste est repliée à l’ouverture du Dashboard. Le bouton `Détail des clients` l’affiche et `Masquer la liste` la replie.
- le compteur et les totaux restent visibles et suivent les filtres même quand la liste est repliée. La liste s’ouvre avec les filtres en cours.
- la liste utilise une pagination classique `Precedent` / `Suivant`
- la colonne de detail a droite reste compacte et ne s'etire pas a la hauteur de la liste
- un bouton `Detail` charge le detail dans la colonne de droite
- Dans le détail client, l'encadré `Cadeaux` se trouve sous l'état, le crédit et le temps consommé. Il indique le libellé, le montant d'origine et la date d'attribution des cadeaux offerts sur la période.
- le detail peut aussi etre ouvert par glisser-deposer d'un client depuis la liste vers le panneau de droite
- le detail affiche au maximum les `10 derniers produits` et les `10 dernieres sessions` par defaut
- un bouton `Historique complet` permet d'afficher tout l'historique de la periode avec pagination independante pour les ventes et les sessions
- les lignes de vente en dette apparaissent en rouge clair
- la section sessions du detail affiche uniquement `Date demarrage` et `Date arret`
- Le Dashboard affiche un état vide si nécessaire. Les erreurs de chargement utilisent les [notifications en haut à droite](F-019-frontend-crud-filter-and-panel-standardization.md).

## Criteres d'acceptation

- l'utilisateur voit le total encaisse de la periode sur la liste filtree
- l'utilisateur voit le total des dettes encore ouvertes creees pendant la periode sur la liste filtree
- il peut ouvrir le detail d'un client sans quitter l'ecran
- Le total de TVA et le compteur de lignes sans TVA suivent les filtres client, état et dette, y compris lorsque la liste de clients est repliée.
- Une période inversée est signalée et les données de la dernière période appliquée restent visibles.
- le detail liste les ventes avec quantite et prix
- le detail liste les evenements de session dans un francais lisible et au bon format de date
