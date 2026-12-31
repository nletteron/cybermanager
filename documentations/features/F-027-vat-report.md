# F-027 - Consultation et export de la TVA

## Objectif

Permettre au personnel de consulter les achats et leur TVA via **Fonctions > TVA** et de télécharger le compte rendu PDF.

## Périmètre

- Contextes reporting, monitoring, ventes, catalogue, sessions et clients.
- Le rapport et le [Dashboard](F-014-operational-monitoring-financial-summary.md) lisent les mêmes montants de TVA. Cela inclut les ventes mises en dette et le temps de connexion facturé au règlement ou à la clôture de journée.
- Les ventes sont rattachées à la date d'achat. Le temps de connexion d'une session entre dans le rapport une fois la session réglée, y compris par transfert en dette, si le montant facturé pour ce temps est positif.
- Pour un produit, la catégorie affichée provient du catalogue actuel et est recherchée à partir du libellé enregistré lors de la vente. Elle reste vide si le libellé ne permet pas de retrouver une catégorie unique.

## Calcul et historique

- La TVA est calculée sur le montant total de la ligne avec `montant × taux / 100`, puis arrondie au centime. Un achat de 10 € à 20 % produit 2 € de TVA. Les [paliers de connexion](F-011-connection-time-pricing.md) sont regroupés par taux avant l'arrondi.
- Les nouveaux montants sont enregistrés au moment de la vente ou du règlement de la session. Le rapport utilise cette valeur même après un changement de taux dans le catalogue ou la grille.
- Un règlement marqué « Pas de TVA » exclut le temps facturé et les achats compris dans ce règlement du rapport, de son PDF et du calcul TVA du Dashboard. Le choix couvre aussi les abonnements ajoutés pendant le paiement. Ces opérations restent dans l’historique des ventes et des sessions.
- Pour un achat historique sans TVA enregistrée selon cette formule, le rapport applique un taux actuel déterminable au montant d'origine et indique **Taux actuel**. Les produits et offres sont rapprochés par leur libellé enregistré. Le taux doit être unique parmi les correspondances. Pour le temps de connexion, un taux commun à tous les paliers suffit. Si les taux actuels diffèrent, le calcul exige que la durée soit connue et que le prix de la grille actuelle corresponde au prix d'origine.
- Si la TVA ne peut pas être déterminée, la ligne reste visible avec **Non renseignée**. Elle entre dans le compteur des lignes sans TVA. Une TVA enregistrée à 0 € est une valeur renseignée et ne fait pas augmenter ce compteur.
- La date d'achat du temps facturé à une session est la date de règlement ou de transfert en dette à la clôture. Les sessions réglées d'avant l'enregistrement de cette date utilisent leur date de fin.

## Écran

- La page affiche l’historique complet à l’ouverture. Le panneau **Filtres** est replié par défaut. Il combine les dates inclusives, le type d’achat, le libellé de produit ou d’offre, la catégorie et le nom du client.
- **Appliquer** recharge le rapport et revient à la première page. **Réinitialiser** efface les filtres et recharge l'historique complet. Une période inversée affiche une erreur et conserve le dernier résultat chargé.
- Chaque ligne affiche la date, le produit ou l’offre, le type, la catégorie, le client, la quantité, le montant de l’achat et la TVA. La liste est triée par date décroissante. Elle affiche 10 lignes par page par défaut, avec des options de 25 et 50 lignes.
- Les totaux couvrent tous les résultats des filtres appliqués. La page indique combien de lignes ont une TVA non renseignée.
- Le bouton **Générer le rapport PDF** télécharge `rapport-tva.pdf` avec la période, les lignes et les totaux correspondant aux derniers filtres appliqués avec succès. Le serveur relit les données au moment de la génération. Une saisie non appliquée ou un changement de page ne modifie pas les critères exportés. Le bouton est indisponible lorsque le résultat est vide ou pendant le chargement ou l'export.
- Les erreurs de chargement, les erreurs d'export et la confirmation de téléchargement utilisent les [notifications d'opération en haut à droite](F-019-frontend-crud-filter-and-panel-standardization.md).

## Contrats REST

- `GET /api/vat` retourne `rows`, `categories`, `purchaseTotal`, `vatTotal` et `missingVatCount`. La pagination des lignes s'effectue à l'écran. Chaque ligne expose un `vatAmount` nullable et un indicateur `reconstructed`.
- `GET /api/vat/pdf` retourne le même rapport en téléchargement PDF.
- Les deux routes requièrent une session authentifiée et acceptent `startDate`, `endDate`, `type`, `item`, `category` et `customer` en paramètres facultatifs. Les dates suivent le format `YYYY-MM-DD`. Une seule borne limite le résultat à partir de cette date ou jusqu'à cette date, selon le champ renseigné. Une période inversée retourne HTTP 400.
- Les types acceptés sont `PRODUCTS`, `SUBSCRIPTION` et `CONNECTION_TIME`. Les recherches de libellé et de client ignorent la casse et les accents. La catégorie sélectionnée doit correspondre exactement au nom de la catégorie.

## Persistance

- Les migrations Flyway `V9` à `V11` ajoutent les index de période, les taux des offres et paliers, la date de règlement des sessions et les colonnes de TVA. Les valeurs `purchase_vat_amount` et `connection_purchase_vat_amount` de `V11` portent la TVA sur le montant d'achat. `V11` conserve les anciennes colonnes de `V10` et ne remplit pas rétroactivement les nouvelles colonnes.
- La migration `V12` enregistre le choix de la session et identifie les ventes concernées par le règlement. L’exclusion précède toute reconstitution de TVA historique.

## Critères d'acceptation

- Un changement de taux laisse identique la TVA d'une vente déjà enregistrée.
- L'écran distingue une TVA enregistrée à zéro, une TVA reconstituée au taux actuel et une TVA non renseignée.
- Une session commencée la veille et réglée aujourd'hui apparaît sur la période d'aujourd'hui si elle comporte un coût de connexion positif.
- À données identiques, le PDF et l'écran présentent les mêmes lignes et totaux pour les filtres appliqués, quelle que soit la page consultée à l'écran.
