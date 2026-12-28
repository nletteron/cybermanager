# Feature ID: F-011

## Nom

Configuration des tarifs d'usage dans le temps

## Contexte

Le cybercafe doit pouvoir faire evoluer le prix du temps de connexion sans modifier le code. Le tarif unique actuel n'est pas suffisant car l'exploitant veut definir plusieurs plages de duree avec un prix associe.

## Acteurs

- Administrateur

## Objectif

Permettre la gestion d'une grille de tarifs de connexion basee sur des plages de duree exprimees en heures, minutes et prix.

## Ameliorations integrees

- ajout d'une API complete de lecture et de mise a jour de la grille active
- factorisation de la grille dans le domaine `sales` via `ConnectionPricingRule`
- reutilisation de la meme grille par la vente de temps et les vues de suivi et d'historique
- ajout d'une page Angular dediee a la saisie et a l'edition des paliers
- ajout recent d'un panneau lateral d'ajout de plage, ouvert via un bouton sous le titre et referme par defaut avec animation legere
- ajout recent d'une modale de calcul de tarif de connexion a partir du temps saisi et de la grille courante
- ajout recent d'une edition explicite par ligne via un bouton `Modifier`, sans champs saisissables en permanence dans la grille active
- ajout recent d'un message visible en haut de page tant que la grille a ete modifiee sans etre encore validee
- alignement recent du libelle d'action sur `Valider la grille`
- affichage conditionnel du bouton `Retour aux ventes` uniquement si l'ecran a ete ouvert depuis `Ventes`

## Bounded context

- sales
- session

## Regles metier

- une plage de tarif contient une duree exprimee en heures et minutes
- une plage de tarif contient un prix
- une duree doit etre strictement positive
- un prix doit etre strictement positif
- une duree ne peut etre definie qu'une seule fois dans la grille
- la grille tarifaire est ordonnee par duree croissante
- une base neuve ne contient aucune grille tarifaire ni aucun palier par defaut
- en l'absence de grille active, l'API de lecture retourne une collection vide
- aucun fallback de tarifs ne doit etre defini dans le backend ou le frontend
- les tarifs ne doivent jamais etre persistes dans `localStorage` ou `sessionStorage`
- une grille ne devient active qu'apres validation explicite par un administrateur
- une seule grille tarifaire peut etre active a un instant donne
- la grille tarifaire est la source de verite pour la vente de temps
- Les paliers ajoutés ou modifiés dans l'écran de configuration exigent un taux de TVA entre 0 et 100 %, avec deux décimales au maximum. Un palier historique peut apparaître avec une TVA non renseignée.
- La grille utilise la combinaison de paliers la moins chère qui couvre la durée. À prix égal, elle privilégie la combinaison avec le moins de paliers. Elle applique `montant × taux / 100` à la somme des prix de chaque groupe de taux, arrondit chaque résultat au centime et additionne les résultats. Si un palier retenu n'a aucun taux, la TVA du temps reste non renseignée.
- la meme grille tarifaire est la source de verite pour la facturation d'une session journaliere
- la facturation doit reutiliser les plages configurees au moment du calcul
- lorsqu'une session est arretee, le montant affiche dans `Sessions du jour` doit additionner le cout du temps de connexion et les achats produits du jour du client

## Backend

### Cas d'usage

- ConfigureConnectionPricing
- GetCurrentConnectionPricing
- CreateConnectionTimeSale
- StopSession

### Domain

- ConnectionPricingRule
- Money

### Application

- ConfigureConnectionPricingCommand
- GetCurrentConnectionPricingQuery
- ConnectionPricingView
- SalesApplicationService
- SessionApplicationService
- SessionView

### Infrastructure

- ConnectionPricingJpaRepository
- ConnectionPricingGridJpaRepository
- ConnectionPricingRepositoryAdapter
- `cm_connection_pricing_grids`
- `cm_connection_pricing_tiers`

### API

- GET /api/pricing/connection-time
- PUT /api/pricing/connection-time

### Contrats API attendus
- `GET /api/pricing/connection-time` retourne une collection `tiers` ordonnée avec `hours`, `minutes`, `durationMinutes`, `price` et `vatRate`. Un palier historique peut retourner `vatRate: null`.
- `PUT /api/pricing/connection-time` remplace la grille active avec des paliers qui exposent `hours`, `minutes`, `price` et `vatRate`.
- les vues session exposees par `/api/sessions/current` et `/api/sessions/day` retournent aussi `calculatedPrice` pour le temps et `totalAmountDue` pour la somme `temps + achats produits du jour`

## Frontend

### Ecrans

- ecran ventes avec resume de la grille active
- ecran dedie de configuration des tarifs temps

### Composants

- connection-pricing-page
- pricing-tier-form
- pricing-tier-table

### Navigation et comportements UI

- l'utilisateur accede a l'ecran dedie depuis le menu principal ou depuis l'ecran ventes
- L'écran permet de saisir Heures, Minutes, Prix et TVA (%) à l'ajout ou à la modification d'un palier. Le taux est enregistré lors de la validation de la grille.
- La confirmation de validation et l'erreur d'enregistrement utilisent la [zone de notifications partagée](F-019-frontend-crud-filter-and-panel-standardization.md).
- chaque champ de saisie possede un label explicite
- apres ajout d'une plage, les champs de saisie sont remis a vide ou a leur valeur par defaut
- la grille active s'affiche immediatement apres chargement
- si aucune grille n'a encore ete configuree, l'ecran affiche un etat vide sans valeurs prechargees
- l'utilisateur peut retirer une plage avant enregistrement
- l'utilisateur peut valider l'ensemble de la grille en une action
- la page affiche aussi le total en minutes de chaque palier pour faciliter le controle
- les messages de succes et d'erreur sont affiches dans l'ecran
- le panneau `Ajouter une plage` est ferme par defaut et son ouverture / fermeture reste fluide
- un bouton `Calculer un tarif de connexion` ouvre une modale de simulation sans modifier la grille
- la simulation frontend doit reprendre la meme logique de couverture minimale que le backend pour une duree non exactement couverte par un palier
- la grille active affiche les durees et prix en lecture seule tant qu'une ligne n'est pas explicitement en mode edition
- lorsqu'une plage est ajoutee, modifiee ou retiree, l'ecran doit indiquer clairement que la grille n'est pas encore validee
- le bouton `Ajouter une plage` disparait tant que le panneau d'ajout est ouvert et un bouton `Fermer` dans le panneau permet de le refermer
- l'action `Retour aux ventes` n'est visible que si la navigation provient de l'ecran `Ventes`
- dans l'ecran `Sessions`, la colonne `A payer` apparait entre `Credit` et `Debut`
- lorsqu'une session en cours est arretee, elle passe dans `Sessions du jour` avec le total calcule a partir du temps de connexion et des achats produits

## Criteres d'acceptation

- un administrateur peut ajouter une plage de 30 minutes avec un prix
- un administrateur peut ajouter une plage de 1 heure avec un prix
- un administrateur peut enregistrer plusieurs plages dans la meme grille
- un administrateur voit immediatement quand la grille a ete modifiee mais pas encore validee
- la vente de temps utilise la grille configuree
- l'arret d'une session journaliere utilise la meme grille configuree
- l'ecran ventes affiche la grille active et renvoie vers l'ecran dedie de configuration
- la lecture de la grille active est possible sans modification
- une base vide affiche `Aucune plage definie pour le moment` et aucun tarif implicite
- un administrateur peut simuler un cout de connexion pour une duree arbitraire sans enregistrer de changement
- l'ecran sessions affiche le total `temps + achats produits` apres arret d'une session
