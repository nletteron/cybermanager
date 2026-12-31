# Cadeaux en session

## Offrir une ligne

Dans le détail d'une session non réglée, le bouton **Offrir cette ligne**, représenté par un paquet cadeau, permet d'offrir un achat ou une dette ouverte du client. Quand plusieurs lignes identiques sont regroupées, le bouton qui affiche leur nombre permet de les séparer et de choisir celle à offrir.

La ligne disparaît du détail de la session et figure dans la rubrique **Cadeaux** de la fiche client. Le montant d'origine reste visible dans cette rubrique. Il est exclu du montant à régler, des dettes ouvertes, des recettes et de la TVA. Une dette existante conserve son identifiant lors du passage à l'état `GIFT`.

## Offrir le règlement

Dans la fenêtre de règlement d'une session arrêtée, le bouton **Offrir le règlement** clôture la session avec un encaissement de 0 €. La connexion, les achats à régler et les abonnements sélectionnés dans cette fenêtre sont offerts. Les abonnements offerts donnent droit à leurs minutes et les dettes déjà ouvertes restent dues. Le cadeau ne génère ni facture, ni recette, ni TVA.

Les opérations utilisent l'identifiant de la session et celui de l'achat ou de la dette. Une opération refusée affiche son message dans la zone de notifications.

## API et données

- `POST /api/sessions/{sessionId}/purchases/{saleId}/gift` offre un achat.
- `POST /api/sessions/{sessionId}/debts/{debtId}/gift` offre une dette.
- `POST /api/sessions/{sessionId}/gift` clôture le règlement et accepte une liste facultative `subscriptionOfferIds`.
- Flyway V13 mémorise les sessions offertes et garantit qu'une vente a au plus une dette ouverte ou offerte. La vente d'origine reste en base pour conserver la trace du cadeau.
