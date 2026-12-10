# Spécification fonctionnelle — Gestion du processus d'achat

> Document de travail destiné à l'équipe de développement. Il décrit le processus métier, les acteurs, les écrans, les règles de gestion et les cas particuliers à implémenter.
>
> **Périmètre :** demande d'achat, validation hiérarchique, contrôle du stock, consultation des fournisseurs, comparaison des offres, décision, commande, livraison, réception, reliquat à livrer (RLA), surplus, réclamation après réception, retour, facture, avoir et paiement.

---

## 1. Organisation des utilisateurs et des rôles

L'application utilise les tables GRH existantes `role`, `responsable` et `departement`.

### 1.1 Rôles existants

| ID rôle | Libellé | Utilisation dans le processus achat |
|---:|---|---|
| 1 | Manager | Crée les demandes d'achat de son département. |
| 2 | Directeur | Valide les demandes de son département. Le directeur Achat pilote les achats. |
| 3 | Administrateur RH | Aucun droit achat particulier par défaut. |
| 4 | Financier | Contrôle budgétaire et/ou opérations de paiement selon délégation. |
| 5 | Direction générale | Décision finale de sélection du fournisseur et arbitrages importants. |
| 11 | Fournisseur | Accède uniquement à son propre espace fournisseur. |

**Important — compte fournisseur :** aucun compte fournisseur séparé n'est créé dans une table `fournisseur`. Le fournisseur est déjà un utilisateur de la table GRH `responsable`, avec le rôle `Fournisseur` (rôle 11). Il se connecte avec l'unique email et l'unique mot de passe de ce compte. Dans les tables achat, la colonne `id_fournisseur` désigne directement `responsable.id_responsable` et non une entreprise. Pour le moment, l'application ne stocke donc pas de fiche entreprise (NIF, adresse, téléphone, etc.).

**Rôle complémentaire recommandé :** ajouter `Magasinier` (ou `Responsable stock`) pour l'utilisateur qui effectue physiquement la réception, les contrôles de quantité et les mouvements de stock. Si ce rôle n'est pas ajouté, il faudra attribuer explicitement ces permissions à un rôle existant. Ne pas confondre le rôle « Manager » et le magasinier.

### 1.2 Responsables et départements connus

| Département | Responsable (créateur possible de DA) | Directeur validateur |
|---|---|---|
| Achat | `directeur.achat@entreprise.mg` (responsable 12) | responsable 12 |
| Marketing | `manager.marketing@entreprise.mg` (responsable 4) | `directeur.marketing@entreprise.mg` (responsable 15) |
| Production | `manager.production@entreprise.mg` (responsable 5) | `directeur.production@entreprise.mg` (responsable 16) |
| Finance | `manager.finance@entreprise.mg` (responsable 3) | `directeur.finance@entreprise.mg` (responsable 2) |

La table `departement` est la source de vérité pour déterminer le directeur validateur : `departement.id_responsable` et `departement.id_directeur`. Pour une DA, le créateur doit appartenir au département indiqué et le valideur doit être le directeur de ce département (ou une personne déléguée explicitement).

Le directeur Achat (responsable 12) prend en charge la consultation et le suivi des achats. La DG (responsable 8) prend la décision finale sur le fournisseur dans le processus décrit ici. La Finance intervient pour le budget, le contrôle de facture et le paiement.

### 1.3 Contrôle des accès

- Un Manager ne voit et ne modifie que les DA de son département qu'il est autorisé à gérer.
- Un Directeur ne valide que les DA de son département.
- Le Directeur Achat voit les DA approuvées, contrôle le stock, lance les consultations et prépare les commandes.
- La DG voit les comparatifs et enregistre sa décision.
- Le Magasinier gère les réceptions physiques et les mouvements de stock, mais ne choisit pas le fournisseur.
- Le Financier gère le contrôle budgétaire, les factures et les paiements selon les droits attribués.
- Un Fournisseur ne voit que ses propres consultations, commandes, livraisons et réclamations. Il ne doit jamais voir les devis ni les prix des concurrents.
- L'identité du fournisseur connecté est obtenue depuis la session authentifiée (`responsable.id_responsable`). Le backend vérifie que son rôle est `Fournisseur` et filtre toutes les données avec cet identifiant ; il ne doit jamais faire confiance à un `id_fournisseur` librement envoyé par le navigateur.

Les contrôles doivent être faits côté serveur, pas seulement en masquant les boutons dans l'interface.

---

## 2. Vue générale du processus

```text
Manager du département
    |
    | 1. Crée et soumet une demande d'achat
    v
Directeur du département
    |
    | 2. Approuve ou rejette
    v
Directeur Achat
    |
    | 3. Vérifie le stock
    |       |-- Stock suffisant : sortie / distribution interne
    |       `-- Stock insuffisant : quantité à acheter
    |
    | 4. Consulte les fournisseurs et saisit leurs devis reçus
    v
Direction générale
    |
    | 5. Compare les offres et décide du fournisseur
    v
Directeur Achat
    |
    | 6. Prépare et envoie le bon de commande
    v
Fournisseur
    |
    | 7. Confirme la commande puis livre
    v
Magasinier
    |
    | 8. Enregistre BL et bon(s) de réception
    |       |-- Quantité exacte
    |       |-- Surplus à faire approuver
    |       `-- Quantité manquante => RLA
    |
    | 9. Contrôle technique éventuel après départ du livreur
    |       `-- Défaut découvert => réclamation
    v
Fournisseur / Directeur Achat
    |
    | 10. Remplacement, avoir, retour ou refus motivé
    v
Financier
    |
    | 11. Enregistre la facture officielle du fournisseur
    | 12. Rapproche commande + réceptions + facture + avoirs
    | 13. Valide et effectue le paiement
    v
Fin du processus
```

**Important :** le bon de commande est émis par l'entreprise acheteuse. Le bon de livraison et la facture sont normalement émis par le fournisseur. Le bon de réception, le bon de retour et les demandes de réclamation sont des documents internes de l'entreprise.

---

## 3. Étape 1 — Création d'une demande d'achat (DA)

**Utilisateur connecté :** Manager du département demandeur.

### Écran
Menu : `Achats > Mes demandes > Nouvelle demande`.

Le Manager saisit :
- département demandeur (déduit de son compte, non librement choisi) ;
- justification du besoin ;
- date souhaitée ;
- priorité ;
- articles demandés ;
- quantité et unité ;
- spécifications/commentaires ;
- centre de coût ou budget, si cette notion est utilisée dans l'entreprise.

### Règles
1. Une DA peut contenir plusieurs lignes.
2. Une ligne indique l'article, la quantité demandée et les spécifications.
3. Le créateur ne peut pas approuver sa propre demande.
4. La DA peut être enregistrée en brouillon puis soumise.
5. À la soumission, elle est envoyée au directeur du même département.
6. Une DA soumise ne doit plus être modifiée librement. Une demande de correction ou un retour au brouillon doit être tracé.

### Statuts suggérés
`BROUILLON`, `SOUMISE`, `A_CORRIGER`, `APPROUVEE`, `REJETEE`, `EN_TRAITEMENT_ACHAT`, `CLOTUREE`, `ANNULEE`.

---

## 4. Étape 2 — Validation hiérarchique de la DA

**Utilisateur connecté :** Directeur du département concerné.

### Écran
Menu : `Achats > Demandes à valider`.

Le directeur consulte :
- le demandeur et son département ;
- la justification ;
- les lignes et quantités ;
- la date souhaitée ;
- les commentaires et pièces jointes éventuelles.

Il choisit :
- **Approuver** : la DA passe à `APPROUVEE` et devient visible au Directeur Achat.
- **Rejeter** : motif obligatoire ; la DA passe à `REJETEE`.
- **Demander une correction** : commentaire obligatoire ; la DA retourne au demandeur.

La décision, son auteur, sa date et son motif sont conservés dans l'historique.

---

## 5. Étape 3 — Vérification du stock et distribution interne

**Utilisateur connecté :** Directeur Achat pour piloter/valider l'opération ; Magasinier pour confirmer le stock physique et exécuter la sortie.

Le Directeur Achat ouvre une DA approuvée et demande une vérification du stock pour chaque ligne.

### Exemple : besoin de 15 chaises

| Quantité demandée | Stock disponible | Servie par stock | À acheter |
|---:|---:|---:|---:|
| 15 | 6 | 6 | 9 |

Formule :

`quantite_a_acheter = quantite_demandee - quantite_servie_stock`

- Si le stock couvre tout le besoin, aucun achat fournisseur n'est nécessaire pour cette ligne.
- Si le stock ne couvre qu'une partie, seule la quantité manquante est mise en consultation.
- Si aucun stock n'est disponible, toute la quantité est à acheter.

Le Magasinier confirme la disponibilité puis enregistre une sortie/distribution interne vers le département. La sortie doit être tracée par un mouvement de stock et, si souhaité, un bon de sortie interne.

**Ne pas déduire le stock uniquement d'une valeur saisie dans la DA.** Le stock disponible doit provenir des mouvements de stock (entrées, sorties, retours, ajustements) ou d'un solde fiable.

---

## 6. Étape 4 — Consultation des fournisseurs et saisie des devis

**Utilisateur connecté :** Directeur Achat (ou acheteur désigné).

### Fonctionnement
1. Il ouvre une DA approuvée dont la quantité à acheter est supérieure à zéro.
2. Il crée une consultation liée à cette DA.
3. Il sélectionne les comptes existants de la table `responsable` dont le rôle est `Fournisseur` (rôle 11).
4. Il demande leurs offres par email, téléphone ou via le portail fournisseur.
5. À réception d'un devis, il enregistre les informations et joint le fichier PDF reçu.
6. Il répète l'opération pour les fournisseurs consultés.

### Informations d'un devis
- fournisseur ;
- numéro et date du devis/pro forma ;
- durée de validité ;
- lignes proposées, quantités, prix unitaires ;
- taxes et frais éventuels ;
- délai de livraison ;
- délai de paiement ;
- conditions et observations ;
- fichier PDF original.

**Règle importante :** le Directeur Achat retranscrit un devis réellement reçu. Il ne doit pas inventer ou modifier l'offre du fournisseur. Le PDF original est conservé.

Le nombre minimal de fournisseurs (par exemple trois) dépend de la politique interne et peut avoir des exceptions documentées. Si moins de trois offres sont disponibles, enregistrer la justification au lieu de bloquer systématiquement le processus.

### Espace fournisseur
Si le portail est utilisé, chaque fournisseur peut :
- voir uniquement les consultations qui lui sont adressées ;
- déposer son devis et son PDF ;
- consulter ses propres commandes ;
- confirmer ou refuser une commande ;
- répondre aux réclamations qui lui sont adressées.

---

## 7. Étape 5 — Comparaison des devis et analyse des écarts

**Utilisateur connecté :** le Directeur Achat prépare l'analyse ; la DG consulte le comparatif et prend la décision. Un service technique ou le demandeur peut confirmer la conformité technique.

### 7.1 Données comparées

Pour une même consultation, comparer des offres portant sur le même besoin et les mêmes quantités. Le montant de référence doit être calculé de manière homogène pour chaque devis : lignes du devis, taxes et frais obligatoires (transport, installation, etc.). Si les offres ne couvrent pas exactement le même périmètre, le comparatif doit le signaler et ne pas présenter les montants comme directement équivalents.

Les trois critères chiffrés suivis sont :
- montant total du devis ;
- délai de livraison en jours ;
- délai de paiement en jours.

La conformité technique, la garantie et le service après-vente peuvent être affichés comme critères complémentaires ou éliminatoires, selon la politique de l'entreprise.

### 7.2 Indicateurs d'écart (ce que l'application affiche)

Ces indicateurs mesurent les différences entre les offres de la consultation. Ce sont des indicateurs de comparaison des devis, pas des KPI historiques de performance fournisseur.

**A. Écart de prix** — le prix le plus bas sert de référence :

`ecart_prix = montant_total_fournisseur - montant_total_minimum`

`ecart_prix_pct = (ecart_prix / montant_total_minimum) * 100`

Un résultat de `+500 000 Ar` et `+5,26 %` signifie que l'offre coûte 500 000 Ar, soit 5,26 %, de plus que l'offre la moins chère.

**B. Écart de délai de livraison** — le délai le plus court sert de référence :

`ecart_livraison_jours = delai_fournisseur - delai_minimum`

Un résultat de `+2 jours` signifie que le fournisseur livre deux jours plus tard que le plus rapide.

**C. Écart de délai de paiement** — le délai le plus long sert de référence, car il est généralement plus favorable à l'acheteur :

`ecart_paiement_jours = delai_maximum - delai_paiement_fournisseur`

Un résultat de `30 jours` signifie que le fournisseur accorde 30 jours de paiement de moins que l'offre la plus avantageuse. Un écart de 0 signifie qu'il propose le délai le plus long.

### 7.3 Seuils de tolérance

Les seuils sont des limites métier configurées par l'entreprise. Ils ne sont ni des pondérations ni des notes :

| Critère | Seuil d'exemple | Règle de dépassement |
|---|---:|---|
| Écart de prix | 10 % | Écart de prix (%) > 10 % |
| Écart de livraison | 5 jours | Écart livraison > 5 jours |
| Écart de paiement | 30 jours | Écart paiement > 30 jours |

Ces valeurs sont illustratives et doivent être validées par l'entreprise. L'application compare chaque écart défavorable au seuil correspondant et affiche `DANS_LE_SEUIL` ou `DEPASSEMENT`. L'égalité au seuil est considérée comme acceptable ; seul un écart strictement supérieur le dépasse.

Un dépassement n'élimine pas automatiquement le fournisseur, sauf si l'entreprise a expressément configuré ce seuil comme éliminatoire. Par défaut, il déclenche une alerte visible dans le comparatif. La DG peut retenir une offre malgré un dépassement si les règles internes l'autorisent et si elle enregistre une justification.

### 7.4 Score multicritère (distinct des seuils)

Les pondérations servent à calculer un score global d'aide à la décision. Exemple illustratif : prix 50 %, livraison 30 %, paiement 20 %. Elles sont définies par l'entreprise, pas par le demandeur.

Notes normalisées possibles :
- Note prix = `(montant minimum / montant du fournisseur) × 100`.
- Note livraison = `(délai minimum / délai du fournisseur) × 100`.
- Note paiement = `(délai de paiement du fournisseur / délai maximum observé) × 100`.

`score_final = note_prix × 0,50 + note_livraison × 0,30 + note_paiement × 0,20`

Les cas où toutes les offres ont la même valeur doivent être traités comme une note identique (par exemple 100 pour toutes). Si le délai maximum de paiement est nul, toutes les offres reçoivent une note identique pour ce critère. Le système doit éviter toute division par zéro. Les formules et pondérations sont à valider avec l'entreprise.

### 7.5 Exemple de tableau comparatif

Données illustratives : A = 10 000 000 Ar, livraison 5 jours, paiement 30 jours ; B = 9 500 000 Ar, livraison 10 jours, paiement comptant (0 jour) ; C = 10 500 000 Ar, livraison 3 jours, paiement 60 jours.

| Indicateur | Fournisseur A | Fournisseur B | Fournisseur C |
|---|---:|---:|---:|
| Montant total | 10 000 000 Ar | 9 500 000 Ar | 10 500 000 Ar |
| Écart de prix | +500 000 Ar | 0 Ar | +1 000 000 Ar |
| Écart de prix (%) | +5,26 % | 0 % | +10,53 % |
| Seuil prix (10 %) | Conforme | Conforme | Dépassement |
| Délai livraison | 5 jours | 10 jours | 3 jours |
| Écart livraison | +2 jours | +7 jours | 0 jour |
| Seuil livraison (5 j) | Conforme | Dépassement | Conforme |
| Délai paiement | 30 jours | 0 jour | 60 jours |
| Écart paiement défavorable | 30 jours | 60 jours | 0 jour |
| Seuil paiement (30 j) | Conforme | Dépassement | Conforme |
| Score multicritère | 75,50 | 59,00 | 95,24 |

Le fournisseur C a le meilleur score dans cet exemple, mais dépasse le seuil de prix. Le fournisseur B dépasse les seuils de livraison et de paiement. Ces alertes sont présentées à la DG avec le score ; elles ne remplacent pas sa décision.

### 7.6 Conservation pour audit

Chaque analyse comparative doit conserver une photographie des données utilisées au moment du calcul : montants, délais, valeurs de référence, écarts, seuils appliqués, pondérations, notes, scores et date de l'analyse. Une modification ultérieure des paramètres ne doit pas changer les résultats d'une ancienne consultation. Le meilleur score est une recommandation, pas une décision automatique.

---

## 8. Étape 6 — Décision de la Direction générale

**Utilisateur connecté :** Direction générale.

La DG consulte :
- la DA ;
- les fournisseurs consultés ;
- les devis et documents originaux ;
- le tableau comparatif ;
- les notes et pondérations ;
- les observations du Directeur Achat et du service technique.

Elle peut :
1. retenir le fournisseur recommandé ;
2. retenir un autre fournisseur avec un motif obligatoire ;
3. rejeter la consultation et demander une nouvelle consultation ;
4. demander des précisions.

La décision est historisée : décideur, date, fournisseur retenu, motif.

**La notification de sélection n'est pas encore le bon de commande.** Elle annonce le résultat de la sélection, mais l'engagement officiel est matérialisé par le BC.

---

## 9. Étape 7 — Création et envoi du bon de commande (BC)

**Utilisateur connecté :** Directeur Achat (préparation et envoi). Approbation supplémentaire selon les délégations internes, si nécessaire. Fournisseur pour confirmation.

Le BC reprend :
- fournisseur retenu ;
- référence de la DA ;
- articles, quantités réellement à acheter ;
- prix unitaires, taxes, montants ;
- délais et conditions de livraison ;
- délais et conditions de paiement ;
- adresse de livraison ;
- conditions particulières.

Le BC est généré en PDF et envoyé au fournisseur (email et/ou portail).

Le fournisseur peut :
- confirmer ;
- refuser avec motif ;
- demander une modification.

Toute modification après émission doit être tracée par une version/avenant du BC. Ne pas écraser silencieusement une commande déjà envoyée.

Le modèle SQL fourni permet plusieurs BC pour une même DA afin de ne pas imposer artificiellement une relation un-à-un. Chaque ligne de BC est liée à la ligne de DA d'origine.

---

## 10. Étape 8 — Livraison et réception physique

**Utilisateur connecté :** Fournisseur pour préparer/livrer et fournir le BL ; Magasinier pour enregistrer la réception.

Le fournisseur livre les marchandises avec son bon de livraison (BL). Le BL est un document fournisseur.

Le Magasinier :
1. sélectionne le BC ;
2. saisit le numéro du BL et la date ;
3. vérifie les articles et les quantités ;
4. crée le bon de réception (BR) interne ;
5. enregistre les quantités réellement reçues ;
6. valide le BR.

### Exemple de lignes de réception

| Produit | Qté commandée | Qté reçue | Observation |
|---|---:|---:|---|
| Souris | 10 | 10 | État apparent correct |

La réception physique et le contrôle technique approfondi peuvent être séparés. Si le défaut ne peut être découvert qu'après le départ du livreur, il ne faut pas déclarer à tort le produit défectueux lors de la réception initiale.

Le BR validé reste conservé. Une réclamation ultérieure ne doit pas modifier ou supprimer l'historique de la réception.

---

## 11. Étape 9 — Gestion des surplus

**Utilisateur connecté :** Magasinier constate et signale le surplus ; Directeur Achat décide de l'accepter ou de le refuser. Le fournisseur est informé si nécessaire.

Exemple : 10 souris commandées, 12 livrées.

| Qté commandée | Qté reçue | Surplus |
|---:|---:|---:|
| 10 | 12 | 2 |

Le Magasinier enregistre les 12 reçues et signale un surplus de 2. Les 2 unités supplémentaires sont mises en attente (zone/quarantaine) et ne deviennent pas automatiquement du stock disponible.

Le Directeur Achat décide :
- **Accepter le surplus** : documenter l'accord, le prix et, si nécessaire, un avenant au BC. Le stock n'est libéré qu'après autorisation et validation des conditions commerciales.
- **Refuser le surplus** : les unités supplémentaires sont isolées et retournées au fournisseur avec un document de retour.

La quantité du BC ne doit pas être modifiée silencieusement. L'acceptation d'un surplus doit être justifiée et approuvée.

---

## 12. Étape 10 — Reste à livrer (RLA)

**Utilisateur connecté :** Magasinier enregistre la quantité reçue ; Directeur Achat suit le reliquat et relance le fournisseur.

Exemple : 10 souris commandées, 7 livrées.

| Qté commandée | Qté reçue conforme | RLA |
|---:|---:|---:|
| 10 | 7 | 3 |

Formule indicative :

`RLA = quantité commandée - quantité cumulée reçue conforme - quantité annulée officiellement`

Le RLA est un solde calculé à partir des lignes de commande et de toutes les réceptions validées. Il ne faut pas créer un nouveau BC pour les 3 unités si elles font déjà partie du BC initial.

Le fournisseur effectue une livraison complémentaire. Le Magasinier crée un nouveau BR lié au même BC. Le système recalcule le RLA.

Une quantité refusée ou en quarantaine ne doit pas être considérée comme reçue conforme pour clôturer le reliquat.

---

## 13. Étape 11 — Réclamation après réception (défaut découvert plus tard)

**Utilisateur connecté :** service demandeur ou utilisateur autorisé qui constate le défaut ; Directeur Achat suit et transmet ; Fournisseur répond dans son espace ou par email.

### Cas concret
10 souris sont réceptionnées. Le livreur repart. Lors des tests effectués plus tard, 2 souris ne fonctionnent pas.

La réception initiale reste : 10 souris reçues. Le contrôle après réception enregistre : 8 fonctionnelles et 2 défectueuses.

L'utilisateur ouvre le BR ou la ligne concernée et clique sur **« Créer une réclamation »**.

### Types de réclamation
- `DETERIORATION` : produit cassé, abîmé ou endommagé ;
- `MAUVAISE_QUALITE` : qualité insuffisante ou produit qui fonctionne mal ;
- `NON_CONFORMITE` : caractéristiques différentes de la commande ;
- `QUANTITE_MANQUANTE` : quantité livrée inférieure au document attendu ;
- `DEFAUT_FONCTIONNEMENT` : produit qui ne fonctionne pas après les tests ;
- `AUTRE` : autre problème à décrire.

Les trois premiers types initialement souhaités (détérioration, mauvaise qualité, autre) sont conservés et complétés par des catégories utiles au suivi.

### Formulaire
- commande et ligne de commande ;
- bon de réception et ligne reçue ;
- produit ;
- quantité concernée ;
- type de réclamation ;
- date de constatation ;
- description détaillée ;
- photos, vidéo ou rapport de test ;
- solution demandée.

### Transmission et réponse
Le Directeur Achat vérifie puis envoie la réclamation au fournisseur. Celui-ci reçoit une notification dans son espace et/ou un email. Le fournisseur ne voit que ses propres réclamations.

Le fournisseur peut répondre :
- remplacement accepté ;
- avoir accepté ;
- réparation proposée ;
- réclamation refusée avec justification ;
- autre solution à négocier.

Statuts possibles :
`BROUILLON`, `ENVOYEE`, `EN_ATTENTE_REPONSE`, `ACCEPTEE`, `REFUSEE`, `REMPLACEMENT_EN_ATTENTE`, `RESOLUE`, `ANNULEE`.

Une réclamation doit être liée à la ligne de commande **et** à la ligne de réception concernée. Cela permet de savoir quelle livraison est en cause.

### Remplacement
Si le fournisseur accepte de remplacer 2 souris, il livre 2 nouvelles souris. Le Magasinier crée un nouveau BR de remplacement lié à la commande et à la réclamation. Ces 2 unités remplacent les 2 défectueuses : elles ne doivent pas augmenter la quantité commandée.

Les articles défectueux sont isolés et ne doivent pas être disponibles dans le stock utilisable. Si les articles avaient déjà été mis en stock, un mouvement de sortie/quarantaine doit être enregistré.

---

## 14. Étape 12 — Bon de retour fournisseur

**Utilisateur connecté :** Directeur Achat autorise le retour ; Magasinier prépare et enregistre la sortie physique ; Fournisseur reçoit le retour.

Le bon de retour est utilisé lorsque des articles doivent être renvoyés au fournisseur : mauvais produit, détérioration, défaut, surplus refusé, etc.

Il contient :
- numéro du bon de retour ;
- fournisseur ;
- BC d'origine ;
- BR d'origine et ligne concernée ;
- article et quantité retournée ;
- motif ;
- date ;
- responsable ;
- preuve de remise au transporteur/fournisseur.

Le retour physique et la résolution commerciale sont deux choses distinctes :
- remplacement ;
- avoir ;
- remboursement ;
- réparation ;
- autre accord.

Un retour doit diminuer le stock uniquement si les articles avaient déjà été comptabilisés dans un stock. Les articles en quarantaine qui n'ont jamais été intégrés au stock disponible ne doivent pas provoquer une seconde sortie de stock.

---

## 15. Étape 13 — Facture fournisseur et rapprochement

**Utilisateur connecté :** Fournisseur émet et transmet sa facture officielle ; Financier/Comptable l'enregistre et la contrôle.

L'entreprise ne fabrique pas une facture au nom du fournisseur. Le fournisseur transmet sa facture (PDF ou document électronique) avec son numéro, sa date, ses lignes, quantités, prix, taxes et total. L'application enregistre les données et conserve le document original.

### Rapprochement à trois pièces
La comptabilité compare :
1. BC : ce qui a été commandé ;
2. BR : ce qui a réellement été réceptionné et accepté ;
3. facture fournisseur : ce qui est facturé.

Le BL du fournisseur est une pièce justificative complémentaire.

### Exemple normal
- BC : 10 souris à 100 000 Ar ;
- BR : 10 souris conformes ;
- facture : 10 souris à 100 000 Ar.

La facture peut être déclarée conforme après vérification des prix, taxes et autres conditions.

### Exemple avec défaut découvert après réception
- BC : 10 souris ;
- BR initial : 10 souris reçues ;
- contrôle ultérieur : 2 défectueuses ;
- réclamation : remplacement de 2 accepté.

La facture peut être enregistrée, mais la partie contestée peut être mise en attente selon le contrat et la procédure comptable. Après remplacement conforme, le dossier est régularisé. Si un avoir est émis, il est enregistré et déduit du montant dû.

### Cas de quantité facturée supérieure
Une facture de 10 unités ne doit pas être validée automatiquement si seulement 7 unités sont réceptionnées conformes et que le reliquat de 3 n'a pas été livré. Le Financier bloque ou met en attente l'écart et demande une régularisation.

---

## 16. Étape 14 — Paiement

**Utilisateur connecté :** Financier/Comptable autorisé.

Le paiement intervient après contrôle de la facture et validation selon la politique interne. Des acomptes ou paiements anticipés peuvent exister si le contrat le prévoit.

L'utilisateur enregistre :
- facture(s) réglée(s) ;
- montant ;
- date ;
- mode de paiement ;
- référence de virement/chèque ;
- justificatif ;
- responsable ayant enregistré le paiement.

Un paiement peut être partiel. Le système calcule le reste dû et le statut : `A_PAYER`, `PARTIELLEMENT_PAYEE`, `SOLDEE`.

Les avoirs fournisseur doivent être pris en compte dans le solde dû.

---

## 17. Règles transversales à respecter

1. Ne jamais supprimer un document métier validé ; utiliser annulation avec motif et conserver l'historique.
2. Conserver l'auteur et la date de chaque action importante.
3. Un fournisseur ne consulte jamais les informations d'un concurrent.
4. Une réclamation après réception ne modifie pas le BR initial.
5. Une livraison complémentaire pour RLA est rattachée au BC initial.
6. Une livraison de remplacement est rattachée à la réclamation et au BC initial ; elle ne gonfle pas la quantité commandée.
7. Un surplus ne rentre pas automatiquement dans le stock disponible.
8. Les articles défectueux ou non contrôlés sont isolés du stock disponible.
9. Les quantités commandées, reçues, acceptées, refusées, en quarantaine, retournées et remplacées doivent être distinguées.
10. Le RLA doit être calculé à partir des réceptions validées, et non saisi manuellement comme une vérité indépendante.
11. Les prix et conditions du devis original doivent rester consultables après la sélection.
12. La facture fournisseur et l'avoir sont des documents émis par le fournisseur ; l'application les enregistre.
13. Les autorisations doivent être vérifiées côté serveur et dans les requêtes SQL.
14. Prévoir des notifications internes et email pour les validations, décisions, commandes et réclamations.

---

## 18. Répartition de travail suggérée pour les binômes

| Module | Travail principal | Acteur principal |
|---|---|---|
| Authentification / droits | Connexion, session, contrôle des rôles et départements | Tous |
| Demande d'achat | CRUD DA, lignes, soumission | Manager |
| Validation hiérarchique | Liste des demandes à valider, approbation/rejet | Directeur département |
| Stock / distribution | Consultation du stock, sortie interne | Directeur Achat + Magasinier |
| Consultation / devis | Fournisseurs consultés, saisie devis, PDF | Directeur Achat |
| Comparatif / décision | Calcul des notes, affichage, décision motivée | Directeur Achat + DG |
| Bon de commande | Génération PDF, envoi, confirmation fournisseur | Directeur Achat + Fournisseur |
| Livraison / réception | BL, BR, réceptions multiples | Magasinier |
| Surplus / RLA | Décision surplus, suivi des reliquats | Directeur Achat + Magasinier |
| Réclamations / retours | Réclamation après réception, réponse, remplacement, retour | Demandeur + Directeur Achat + Fournisseur |
| Factures / avoirs | Saisie facture officielle, rapprochement, avoir | Financier |
| Paiements | Paiements partiels/totaux, justificatifs | Financier |

### Ordre conseillé de développement
1. Authentification et autorisations.
2. DA et validation départementale.
3. Articles, stock et contrôle des quantités à acheter.
4. Consultation, devis et comparatif.
5. Décision DG et BC.
6. BL et BR avec réceptions multiples.
7. Surplus, RLA, réclamations et retours.
8. Factures, avoirs et rapprochement.
9. Paiements et notifications.

---

## 19. Hypothèses et décisions à confirmer avec l'entreprise

- Le processus décrit utilise le Manager comme demandeur et le Directeur du département comme valideur, conformément à l'organisation fournie.
- Le Directeur Achat (responsable 12) gère la consultation et la préparation des commandes.
- La DG (responsable 8) choisit le fournisseur final. Si la délégation réelle donne ce pouvoir au Directeur Achat sous certains seuils, prévoir des règles de délégation.
- La fonction Magasinier n'apparaît pas dans les rôles fournis : créer le rôle ou désigner explicitement les utilisateurs qui feront la réception.
- Les seuils de comparaison (prix, livraison, paiement), les pondérations, les seuils d’approbation, le nombre minimal de devis et les tolérances de facture sont des paramètres métier à valider. Les seuils et pondérations appliqués à une analyse doivent être historisés.
- Le SQL associé est une base de départ relationnelle. Il ne remplace pas les contrôles transactionnels, les permissions applicatives, les calculs de soldes ni les validations métier dans le code.
- Aucun enregistrement de fiche entreprise fournisseur n'est prévu à ce stade : seul le compte `responsable` ayant le rôle `Fournisseur` est utilisé. Le fournisseur possède donc un seul email et un seul mot de passe de connexion.

## 20. Mise à jour de la base de données

Le fichier SQL principal fourni avec cette version est `schema_achat_final_postgresql.sql`.

- Il crée les tables du module achat après le schéma GRH.
- Il ne crée aucune table `fournisseur`.
- Chaque colonne `id_fournisseur` du module achat référence directement `responsable.id_responsable`.
- Seuls les comptes de `responsable` ayant le rôle `Fournisseur` (rôle 11 dans les données actuelles) peuvent être utilisés comme fournisseurs.
- L'email et le mot de passe restent ceux du compte GRH existant : aucun deuxième compte ni deuxième jeu d'identifiants n'est créé.

**Installation neuve du module achat :** exécuter le schéma GRH, vérifier les rôles et les comptes `responsable`, puis exécuter `schema_achat_final_postgresql.sql`.

**Si un ancien schéma achat avec une table `fournisseur` a déjà été exécuté :** ne pas exécuter ce nouveau schéma comme une migration et ne pas supprimer directement l'ancienne table. Il faut d'abord transférer les correspondances entre anciens `fournisseur.id_fournisseur` et les comptes `responsable.id_responsable`, puis modifier les clés étrangères des consultations, commandes, réclamations, retours, factures, avoirs, paiements et notifications. Cette migration doit être préparée à partir des données réellement présentes dans PostgreSQL.

Faire une sauvegarde avant toute migration et tester sur une copie. `CREATE TABLE IF NOT EXISTS` ne modifie pas la structure d'une table déjà créée.


---

## 21. Tables de référence pour les valeurs fermées (PostgreSQL)

Dans la version finale, aucune liste fermée n'est codée directement dans une colonne au moyen de `VARCHAR(...) CHECK (... IN (...))`.

Toutes les valeurs contrôlées sont enregistrées dans des tables de référence. Les tables métier stockent uniquement une clé étrangère `id_...` vers la table correspondante.

Exemples :
- `ref_facture_fournisseur_statut_controle` contient `A_CONTROLER`, `CONFORME`, `BLOQUEE`, `EXCEPTION`, `ANNULEE`.
- `ref_bon_retour_ligne_motif` contient `MAUVAIS_PRODUIT`, `MAUVAISE_QUALITE`, `QUANTITE`, `DETERIORATION`, `SURPLUS_REFUSE`, `AUTRE`.
- `ref_paiement_mode_paiement` contient `VIREMENT`, `CHEQUE`, `ESPECES`, `MOBILE_MONEY`, `AUTRE`.
- `ref_reclamation_type_reclamation` contient les types de réclamation.
- Les priorités, statuts des documents, décisions, solutions, unités et types de mouvements ont également leurs propres tables de référence.

Chaque table de référence possède :
- un identifiant technique (`id_...`) utilisé comme clé primaire ;
- un `code` unique utilisé par le backend ;
- un `libelle` destiné à l'affichage.

### Exemple de récupération d'un identifiant

Pour enregistrer une facture avec le statut `A_CONTROLER`, le backend récupère d'abord l'identifiant :

```sql
SELECT id_statut_controle
FROM ref_facture_fournisseur_statut_controle
WHERE code = 'A_CONTROLER';
```

Puis il insère la facture avec cet identifiant :

```sql
INSERT INTO facture_fournisseur (
    numero_interne, numero_facture, id_fournisseur, id_bc,
    date_facture, id_statut_controle, id_comptable
) VALUES (
    'FAC-001', 'FOUR-2026-001', 15, 3,
    CURRENT_DATE,
    (SELECT id_statut_controle
     FROM ref_facture_fournisseur_statut_controle
     WHERE code = 'A_CONTROLER'),
    8
);
```

Les colonnes de référence n'ont pas de valeur par défaut : l'application doit choisir explicitement l'identifiant correspondant. Cela évite de dépendre d'un numéro d'identifiant supposé fixe.

### Important pour l'installation

Le script `schema_achat_final_postgresql.sql` crée et remplit les tables de référence avant de créer les tables métier qui les utilisent.

Les valeurs présentes dans les tables de référence sont des données initiales du système. Pour ajouter une nouvelle valeur, il faut l'insérer dans la table de référence concernée, puis l'utiliser depuis l'application. Il n'est plus nécessaire de modifier une contrainte `CHECK` dans le SQL.

Les autres contraintes `CHECK` portant sur des règles numériques ou des relations entre quantités restent présentes (par exemple quantité positive, taux entre limites, date de fin postérieure à la date de début). Elles ne représentent pas des listes de valeurs et ne sont donc pas remplacées par des tables.