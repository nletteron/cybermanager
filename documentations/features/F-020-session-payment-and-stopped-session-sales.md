# Feature ID: F-020

## Nom

Paiement de session arretee et ventes rattachees a la session

## Contexte

Une session arretee reste un moment critique du flux comptoir : le personnel doit pouvoir vendre un produit ou un abonnement a la session arretee, puis regler la session avec un calcul final coherent. Les erreurs sur cette zone ont un impact direct sur l'encaissement et la lisibilite des achats du client.

## Acteurs

- Employe du cybercafe

## Objectif

Permettre, apres arret d'une session, d'ajouter des ventes rattachees a cette session et de regler la session dans une modale qui recalcule immediatement le montant final.

## Bounded context

- session
- sales
- subscription
- customer
- debt

## Regles metier

- une session arretee mais non payee peut encore recevoir une vente produit rattachee a la session
- une session arretee mais non payee peut encore recevoir une vente d'abonnement rattachee a la session
- une vente rattachee a la session doit apparaitre dans le detail des achats de la session
- une vente rattachee a la session doit recalculer les montants visibles dans `A payer`
- quand le compteur est arrêté et l’état est `A payer`, le personnel peut augmenter ou diminuer le solde réel de crédit et le temps consommé
- le crédit se saisit comme un nouveau solde en minutes. L’enregistrement remplace le solde du client et l’affiche immédiatement. Attribuer un solde positif à un client journalier lui donne un crédit d’abonnement
- le consommé se saisit comme une nouvelle durée totale en minutes et secondes, jusqu’à sept jours. La durée peut être ramenée à zéro. Le tarif et, pour un abonné, les minutes effectivement débitées sont recalculés à l’enregistrement
- la durée corrigée est utilisée pour le règlement, la facture et l’historique. Les heures de début et de fin servent toujours à dater les opérations
- la modale de paiement d'une session arretee peut ajouter un ou plusieurs abonnements
- lorsqu'un abonnement est ajoute pendant le paiement :
  - le prix de l'abonnement s'ajoute au montant final a payer
  - les minutes incluses couvrent d'abord le depassement eventuel
  - le temps de depassement couvert n'est plus facture comme connexion
  - le credit final du client abonne doit retirer le temps deja consomme au-dela de l'ancien credit
- une vente ou un paiement ne doit pas utiliser une liste locale obsolete d'offres ou de produits si le catalogue a ete modifie
- La clôture d'une session payée ou transférée en dette conserve la TVA du temps facturé selon la grille appliquée. La date de l'opération détermine sa période dans le [rapport de TVA](F-027-vat-report.md).
- La case « Pas de TVA » exclut du calcul et du rapport de TVA le temps de connexion, les achats compris dans le règlement et les abonnements ajoutés pendant ce règlement. Les dettes antérieures restent rattachées à leur opération d’origine. Le montant à encaisser suit les tarifs affichés.

## Backend

### Cas d'usage

- CreateProductSale
- CreateSubscriptionSale
- DeleteSubscriptionSale
- DeleteSessionEntry
- PaySession
- AdjustSessionTime
- GetCustomerDetails

### API

- POST /api/sales/products
- POST /api/sales/subscriptions
- DELETE /api/sales/{id}/subscription-session
- DELETE /api/sessions/{id}/purchases/{saleId}
- DELETE /api/sessions/{id}/debts/{debtId}
- POST /api/sessions/{id}/pay
- PATCH /api/sessions/{id}/time

### Contraintes API attendues

- les ventes rattachees a une session portent `customerId` et `sessionId`
- le paiement de session accepte `amountPaid`, `subscriptionOfferIds`, `createSubscriptionDebt`
- le backend reste la source de verite du calcul final et du credit restant
- la correction accepte `creditBalanceMinutes` et/ou `consumedSeconds` sous forme d’entiers positifs ou nuls et renvoie la session recalculée. Une session active, en pause ou réglée ne peut pas être corrigée
- chaque achat expose son identifiant `saleId` et l'identifiant `debtId` de sa dette ouverte eventuelle ; deux achats identiques ne partagent pas une meme dette
- le detail client expose aussi les lignes de chaque achat (`label`, `quantity`, `unitPrice`, `totalPrice`) telles qu'elles sont enregistrees ; cela permet d'afficher les quantites de produits et d'abonnements ainsi qu'un regroupement purement visuel dans les sessions, sans modifier la persistance
- la suppression d'une ligne de session controle le client concerne, cible uniquement les identifiants demandes et recalcule les montants apres rechargement

## Frontend

### Ecrans

- ecran `Sessions`
- modale `Vendre un produit`
- modale `Vendre un abonnement`
- modale `Regler la session`

### Comportements UI

- l'ouverture de la modale produit recharge le catalogue produit actif
- l'ouverture de la modale abonnement recharge les offres actives
- Dans la modale de vente d’abonnement, le bouton d’enregistrement indique que la demande est en cours. Une réponse confirmée ferme la modale et affiche une confirmation. Si la vente ne peut pas être confirmée, la sélection reste disponible et un message indique le problème.
- l'ouverture de la modale de paiement recharge les offres actives
- les valeurs `Crédit` et `Consommé` sont cliquables sur une session à payer. La modale est préremplie avec le solde ou la durée courante. `Enregistrer` applique le nouveau total et ferme la modale. `Annuler` écarte la saisie
- la modale de paiement affiche un recapitulatif de calcul :
  - credit client disponible
  - temps depasse avant ajout
  - minutes ajoutees par les abonnements selectionnes
  - temps depasse apres ajout
  - montant connexion
  - montant achats session
  - montant des abonnements a encaisser
  - total final
- le montant regle conseille est synchronise avec le total final recalcule
- si un abonnement a ete ajoute a la session avant paiement, il doit etre visible dans les achats de la session
- si un abonnement est retire avant paiement, le detail et le total doivent etre recalcules

### Vigilances d'implementation

- ne pas masquer la possibilite d'ajouter un abonnement dans la modale de paiement a cause d'une condition frontend trop restrictive
- ne pas supposer qu'un client est deja `SUBSCRIBER` pour afficher ou recalculer un ajout d'abonnement au paiement
- recharger le detail client apres vente ou suppression pour refleter immediatement les lignes rattachees a la session

## Criteres d'acceptation

- apres arret d'une session, une vente produit peut etre enregistree depuis le detail de session
- apres arret d'une session, une vente d'abonnement peut etre enregistree depuis le detail de session
- toute vente enregistree apparait ensuite dans les achats de la session
- la modale de paiement permet d'ajouter un abonnement
- le choix « Pas de TVA », décoché à l’ouverture, s’applique au paiement avec ou sans facture PDF
- la fenêtre « Regler la session » se déplace en faisant glisser son en-tête, avec les commandes de paiement accessibles
- le total final de la modale de paiement est recalcule immediatement apres ajout ou retrait d'abonnement
- le temps de depassement couvert par l'abonnement n'est plus facture comme connexion
- le prix de l'abonnement reste bien ajoute au montant final a regler

## Persistance

La saisie reste dans la modale jusqu’à validation. L’enregistrement écrit le solde dans `cm_customers.remaining_minutes` ou met à jour la durée, le tarif et les minutes effectivement débitées dans les colonnes existantes de `cm_sessions`. Pour une session arrêtée avant V14, le débit d’origine est inconnu. Si une ancienne session comporte un crédit appliqué uniquement à cette session, l’enregistrement d’un nouveau solde remplace cet ancien réglage.
