To-do : workflow achats, stock et réclamations

Source : notes du workflow achat (matière première et hors matière première).

1. Paramétrer le seuil de validation des demandes d'achat
[x] Définir le montant seuil (100 000 Ar, paramétrable).
[x] Sous le seuil : validation par le chef comptable.
[x] Au-dessus du seuil : validation obligatoire par le directeur financier.
2. Créer le module de demande d'achat (expression de besoin)
[x] Permettre à chaque service, département ou direction d'exprimer un besoin, par email ou dans le système.
    (Dans le système : formulaire ouvert à tout employé. Par e-mail : le service achats saisit la demande au nom du demandeur, canal « e-mail » ; pas de lecture automatique d'une boîte mail.)
[x] Faire valider la demande par le supérieur hiérarchique.
3. Contrôler le stock en temps réel avant tout achat
[x] Le service achat consulte le stock réel.
[x] Si le produit est en stock : la demande est satisfaite depuis le stock, sans achat.
[x] Si le produit n'est pas en stock : passer à la consultation fournisseurs.
4. Gérer la consultation fournisseurs et la saisie des offres
[x] Consulter au minimum 3 fournisseurs : le service achats les choisit et leur envoie la demande de cotation (e-mail, ou à transmettre à la main).
[x] Saisir les offres (proforma) dans le système, ligne par ligne : prix, délai de livraison, délai de paiement. Le fournisseur répond par e-mail, papier ou autre (canal enregistré).
[x] Le système propose le fournisseur le plus avantageux.
5. Définir les règles de priorité et les écarts entre fournisseurs
[x] Fixer les seuils d'écart : prix, délai de livraison, délai de paiement.
[x] Définir l'ordre de priorité : disponibilité pour le demandeur et le service achat ; marge et paiement pour la finance.
[x] Calculer les KPI d'écart sur le montant total, et non sur le prix unitaire.
[x] Règle de départage : à prix égal, la livraison la plus rapide ; à prix et délai égaux, le délai de paiement le plus long.
6. Mettre en place le circuit de validation final
[x] Transmettre le choix à la direction financière.
[x] Faire valider par la direction générale, qui tranche en dernier ressort.
[x] Émettre le bon de commande (BC) une fois validé.
7. Gérer la réception des marchandises (BR, BL)
[x] Le réceptionnaire établit le bon de réception (BR).
[x] Le livreur fournit le bon de livraison (BL), quand il existe.
[x] Vérifier que BL = BR, en quantité et en qualité.
8. Gérer les écarts : reliquat, surplus, retours et quarantaine
[x] Livraison partielle : enregistrer le reliquat (produits restant à livrer).
[x] Surplus : n'accepter et ne payer que la quantité commandée.
[x] Produits non conformes : établir un bon de retour.
[x] Produit de substitution ou douteux : placer le stock en quarantaine.
[x] Gérer deux types de stock : utilisable et quarantaine.
9. Contrôler facture, commande et réception avant paiement
[x] Vérifier que la marchandise commandée est arrivée.
[x] Vérifier qu'une facture existe.
[x] Vérifier que la facture correspond à ce qui a été commandé et reçu.
[x] Enregistrer toutes les étapes dans le système pour garder l'historique.
10. Créer le module de réclamation lié aux lignes de commande
[x] Déclencher une réclamation depuis la ligne de commande concernée.
[x] Causes possibles : mauvaise qualité, retard de livraison, anomalie.
[x] Une mauvaise qualité déclenche un bon de retour.
[x] Envoyer la réclamation par email.
[x] Bloquer le paiement tant que la réclamation est ouverte (à confirmer avec l'équipe).
11. Distinguer le circuit matière première et hors matière première
[x] Matière première (ex. farine) : lancée directement par le service achat.
[x] Hors matière première : suit le circuit de validation standard, selon le montant.
12. Intégrer le projet au module RH
[x] Relier les demandes d'achat au projet RH existant.
Points à confirmer avec l'équipe
Le blocage du paiement pendant une réclamation (déduction, non explicite dans les notes).
Le seuil de 100 000 Ar : s'applique-t-il à tous les types d'achat ?
Le sens exact du mot « bande » dans les notes (étape ou flux ?).

Choix faits par défaut en attendant les réponses de l'équipe (tous modifiables)
- Blocage du paiement pendant une réclamation : activé, désactivable dans « Paramètres achats ».
- Seuil de 100 000 Ar : appliqué à tous les types d'achat ; « jusqu'au seuil » = chef comptable, strictement au-dessus = directeur financier.
- Matière première : lancée directement par le service achats (pas de validation du supérieur) ; les validations finance et direction restent obligatoires.
- Ordre de priorité par défaut : prix, livraison, paiement (modifiable). Deux offres sont « à égalité » sous les seuils d'écart paramétrés.
- Mot « bande » : non interprété (sens inconnu).
