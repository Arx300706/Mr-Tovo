# Mr Tovo — Gestion des ressources humaines

Application web de gestion RH : **besoin → offre d'emploi → candidature → proposition → contrat → embauche**.

Le dépôt de candidature comprend aussi un **CV en ligne structuré et responsive** (profil, expériences,
formations, compétences, langues, projets et liens professionnels), imprimable ou enregistrable en PDF.

| Élément       | Choix                                  |
|---------------|----------------------------------------|
| Java          | 21                                     |
| Framework     | Spring Boot 4.1 (Web MVC, Data JPA, Security, Validation) |
| Vues          | Thymeleaf (+ CSS/JS maison, sans dépendance) |
| Base          | PostgreSQL (base `rh`)                 |
| Build         | Maven (wrapper `./mvnw`)               |

Le parcours fonctionnel complet et l'état d'avancement sont dans [`TODO.md`](TODO.md).

---

## 1. Installation

### Base de données

```bash
# Créer la base (une seule fois)
createdb -h localhost -U postgres rh

# Créer les tables puis insérer les données de référence + la démo
# ATTENTION : schema.sql supprime et recrée tout (remise à zéro)
psql -h localhost -U postgres -d rh -f src/main/resources/db/schema.sql
psql -h localhost -U postgres -d rh -f src/main/resources/db/data.sql
```

Pour mettre à jour une base déjà créée sans effacer ses données :

```bash
psql -h localhost -U postgres -d rh -f src/main/resources/db/migration_cv_en_ligne.sql
psql -h localhost -U postgres -d rh -f src/main/resources/db/migration_adresse.sql
psql -h localhost -U postgres -d rh -f src/main/resources/db/migration_achats.sql   # module achats / stock / réclamations
```

> **Base complète en un fichier** : `src/main/resources/db/base_complete.sql` contient le schéma et les données de démo
> (module achats compris) ; il efface et recrée tout. Sur une base existante, utilisez plutôt `migration_achats.sql`,
> qui ne supprime rien et peut être rejoué.

Connexion par défaut : `jdbc:postgresql://localhost:5432/rh`, utilisateur `postgres`, mot de passe `postgres`.
Pour changer, utilisez les variables d'environnement `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.

Hibernate est en mode `validate` : il **ne modifie jamais** la base, il vérifie seulement que les entités
correspondent au schéma. Toute évolution du modèle passe par `schema.sql`.

### Lancer l'application

```bash
./mvnw spring-boot:run      # puis ouvrir http://localhost:8080
./mvnw test                 # tests unitaires
```

---

## 2. Comptes de démonstration

Employés (connexion avec le **matricule**, mot de passe `1234`) :

| Matricule | Personne        | Poste                  | Rôles dans l'application          |
|-----------|-----------------|------------------------|-----------------------------------|
| `DIR001`  | Jean Rakoto     | Directeur général      | Directeur (peut tout voir et tout faire) |
| `RH001`   | Hery Rabe       | Manager RH             | Manager + RH                      |
| `RH002`   | Miora Rasoa     | Chargé de recrutement  | RH                                |
| `FIN001`  | Fara Randria    | Manager Finance        | Manager + Finance                 |
| `FIN002`  | Tiana Rajao     | Comptable              | Finance                           |
| `FIN003`  | Voahirana Razanamahefa | Chef comptable  | Finance + chef comptable (achats sous le seuil) |
| `INF001`  | Andry Rakotobe  | Manager Informatique   | Manager                           |
| `INF002`… | …               | Chef de projet, etc.   | Employé                           |
| `ACH001`  | Soa Andriamanana | Responsable achats    | Manager + Achats                  |
| `ACH002`  | Tahina Rakotoarivelo | Acheteur          | Achats                            |
| `ACH003`  | Hasina Randrianasolo | Magasinier réceptionnaire | Achats + **Magasinier** (seul à enregistrer les réceptions) |

**Fournisseurs** (connexion avec l'**e-mail** du fournisseur, mot de passe `1234`) : `commercial@gmm.example.mg`,
`ventes@agrodistrib.example.mg`, `contact@papeterie-centrale.example.mg`, `devis@infoplus.example.mg`,
`commande@mobilierpro.example.mg`, `devis@techdistribution.example.mg`, `commercial@digitalsolutions.example.mg`. Le fournisseur arrive sur son espace (`/fournisseur`) et ne voit que ses propres données.
Le service achats peut donner un accès à un nouveau fournisseur (e-mail + mot de passe) et fixer ses catégories depuis `/achat/fournisseurs`.
Fournisseurs informatiques : Info Plus, Tech Distribution, Digital Solutions (le dernier couvre aussi papeterie et mobilier).

Candidats : le compte (e-mail + mot de passe) est créé au moment de la candidature.

### Comment les rôles sont calculés

Les droits viennent du **poste actuel** de l'employé :

- `poste.est_directeur = true` → **DIRECTEUR** (reçoit aussi MANAGER, RH et FINANCE) ;
- `poste.est_manager = true` → **MANAGER** de son département ;
- poste dans le département de code `RH` → **RH** ; code `FIN` → **FINANCE** ;
- département `ACH` → **ACHAT** ; manager du département `FIN` → **DAF** (directeur financier) ;
  `poste.est_chef_comptable = true` → **CHEF_COMPTABLE** ; `poste.est_magasinier = true` → **MAGASINIER**.
  Le directeur reçoit aussi ACHAT, DAF, CHEF_COMPTABLE et MAGASINIER.
- un **fournisseur** (table `fournisseur`, e-mail + mot de passe) reçoit uniquement **FOURNISSEUR**.

---

## 3. Structure du projet

```
src/main/java/com/mrtovo/
├── MrTovoApplication.java
├── config/            SecurityConfig (routes par rôle, login), ModeleGlobalAdvice (utilisateur + pastilles du menu)
├── security/          Roles, UtilisateurConnecte, UtilisateurDetailsService (matricule OU e-mail)
├── entity/            Entités JPA (une par table)
│   └── reference/     Tables de statuts et de types (+ constantes des libellés)
├── repository/        Interfaces Spring Data JPA
├── service/           Règles métier, une classe par étape du flux
│   ├── BesoinService        cree → envoie Finance → valide / refuse finance
│   ├── OffreService         enregistre → valide (directeur) → publie → fin
│   ├── CandidatureService   cree → selectionne → teste techniquement → entretien ok → succes / rejete
│   ├── PropositionService   enregistre → valide / refuse / en attente (négociation)
│   ├── ContratService       cree → signe → valide (embauche) / annule
│   ├── DecisionProposition  règle Oui/Non champ par champ
│   ├── BudgetService, BadgeService, NotificationService, TraceService, ReferenceService
├── controller/        Un contrôleur par domaine (public, candidat, besoins, offres, candidatures, propositions, contrats…)
├── dto/               Objets de formulaire (validation Jakarta)
└── exception/         RegleMetierException (message affiché à l'utilisateur), 404, gestionnaire global

src/main/resources/
├── application.properties
├── db/schema.sql      Schéma PostgreSQL (tables, contraintes, triggers date_modification)
├── db/data.sql        Statuts/types + entreprise de démo
├── static/css/style.css, static/js/app.js
└── templates/
    ├── fragments/     layout (head, menu, pastilles, statut, montant, historique), proposition
    ├── public/        accueil (offres), offre, candidater
    ├── auth/          connexion (onglets Employé / Candidat)
    ├── candidat/      espace candidat : candidatures, proposition (réponse Oui/Non), contrat
    ├── espace/        tableau de bord employé
    ├── besoin/ offre/ candidature/ proposition/ contrat/ rh/   écrans métier
    ├── commun/        notifications
    └── error/         403, 404, 500
```

### Conventions

- **Libellés de statut** : stockés dans les tables de référence et utilisés par le code via les constantes
  (`StatutBesoin.CREE`, `StatutOffre.PUBLIE`…). Ne pas les renommer en base.
- **Traçabilité** : chaque changement de statut passe par `TraceService.tracer(...)` (table `historique_statut`)
  et les colonnes `date_modification` sont mises à jour par des triggers PostgreSQL.
- **Règle métier refusée** : lever `RegleMetierException("message")` ; l'utilisateur est renvoyé sur sa page avec le message.
- **Pastilles du menu** : `BadgeService` calcule ce qui attend une action ; une entrée de menu avec quelque chose en attente est marquée.

---

## 3 bis. Module achats, stock et réclamations

Workflow (voir [`TODO2.md`](TODO2.md)) : **demande d'achat → validation du supérieur → contrôle du stock → consultation de
3 fournisseurs → choix → validation finance (selon le seuil) → validation direction → bon de commande → réception
(BR/BL) → facture → paiement**, avec réclamations, retours et quarantaine.

| Étape | Qui | Écran |
|-------|-----|-------|
| Exprimer un besoin d'achat | tout employé (le service achats saisit aussi les demandes reçues par e-mail) | `/espace/achats` |
| Valider la demande | manager du département (la direction si le demandeur est lui-même le manager) | `/manager/achats` |
| Contrôler le stock, **envoyer la demande de cotation** à au moins 3 fournisseurs compatibles, suivre leurs réponses, consulter les offres reçues, retenir un fournisseur | service achats (`ACH`) | `/achat/demandes` |
| Valider l'achat | **chef comptable** jusqu'au seuil, **directeur financier** au-dessus | `/finance/achats` |
| Trancher en dernier ressort, émettre le BC | direction générale | `/directeur/achats` |
| Réceptionner (BR/BL) | **magasinier** | `/achat/commandes/{id}/reception` |
| Quarantaine, surplus, retours, facture, avoir, réclamations | service achats | `/achats/commandes` |
| Déposer sa proforma, confirmer ou refuser un bon de commande, répondre à une réclamation | **fournisseur** (espace `/fournisseur`) | `/fournisseur` |
| Payer la facture contrôlée (en une ou plusieurs fois) | finance | `/finance/achats/factures` |
| Régler seuil, écarts, priorités, blocage du paiement | directeur financier | `/finance/achats/parametres` |
| Catalogue, stock (utilisable / quarantaine), fournisseurs | service achats | `/achat/stock`, `/achat/fournisseurs` |

Règles importantes :

- **Seuil** : 100 000 Ar par défaut, paramétrable ; « jusqu'au seuil » = chef comptable, strictement au-dessus = directeur financier.
- **Stock** : ce qui est disponible est servi sans achat (et sorti du stock) ; si tout l'est, la demande est « satisfaite par le stock ».
  Un refus ultérieur remet les quantités servies en stock.
- **Catégories** : chaque article a une catégorie (informatique, papeterie et fournitures, mobilier, matière première) et chaque
  fournisseur est associé aux catégories qu'il commercialise (`/achat/fournisseurs`). Seuls les fournisseurs **compatibles** avec les
  articles à acheter sont proposés pour une demande de cotation ; un article sans catégorie ne limite pas le choix.
- **Demande de cotation** : le service achats choisit **au moins 3 fournisseurs compatibles** (minimum paramétré par le DAF). Chacun reçoit
  les articles, les quantités à acheter et la date souhaitée, par notification dans son espace et par e-mail si la messagerie est configurée.
- **Offres : saisies par les fournisseurs, jamais par le service achats.** Dans son espace, le fournisseur renseigne la quantité disponible,
  le prix unitaire (le montant total est calculé), la validité de l'offre, les délais de livraison et de paiement, ses conditions et observations.
  Le **numéro de proforma est généré automatiquement** et unique (`PF-année-demande-fournisseur`). Le bouton « Générer la facture proforma PDF »
  affiche un **aperçu** téléchargeable avant l'envoi, sans rien enregistrer. À l'envoi, l'offre est enregistrée, le PDF est régénéré à partir des
  données définitives et associé à l'offre, et le service achats est notifié. L'import manuel d'un PDF reste possible, en option (5 Mo max).
  Le fournisseur peut aussi **refuser** la demande (motif obligatoire). Une offre envoyée n'est plus modifiable ; le service achats ne peut que
  la consulter et télécharger la proforma. La proforma est une offre de prix : ni facture définitive, ni déclencheur de paiement.
  Une offre est **valide** si la quantité disponible couvre la quantité à acheter sur chaque ligne ; les offres non valides sont signalées et ne sont pas comparées.
- **Suivi** : pour chaque fournisseur consulté, le service achats voit « demande envoyée », « en attente de réponse » (le fournisseur a ouvert la
  demande), « offre reçue » ou « demande refusée », avec le nombre d'offres valides reçues sur le minimum requis. Le choix n'est possible qu'à partir du minimum.
- **Meilleure offre** (`SelectionFournisseur`, sur les offres valides reçues) : comparaison sur le **montant total**. Les critères sont examinés dans l'ordre de priorité
  (prix, livraison, paiement par défaut) ; deux offres dont l'écart est sous le seuil paramétré sont « à égalité » et on passe au critère
  suivant. À égalité complète : prix le plus bas, puis livraison la plus rapide, puis paiement le plus long.
  Choisir une autre offre que celle proposée exige une justification.
- **Correction** : le supérieur peut renvoyer une demande au demandeur avec un commentaire obligatoire (statut « a corriger ») ;
  le demandeur la corrige et la soumet de nouveau.
- **Espace fournisseur** : le fournisseur consulté dépose lui-même sa proforma (canal « Espace fournisseur », validité facultative),
  confirme ou refuse le bon de commande (motif obligatoire en cas de refus, réception impossible si refus) et répond aux réclamations
  (remplacement, avoir, réparation, refus justifié, autre). L'identité vient toujours de la session : un fournisseur ne voit jamais
  les offres, commandes ou réclamations d'un concurrent (réponse « introuvable »).
- **Score multicritère** (aide à la décision, pas une décision) : note prix = meilleur montant ÷ montant, note livraison = meilleur délai ÷ délai,
  note paiement = délai ÷ plus long délai, pondérés (50 / 30 / 20 par défaut, paramétrables, total 100 %). Le comparatif affiche l'écart de prix
  en Ar et en %, les écarts de délai, le dépassement des seuils et le score. Au moment du choix, une **photographie de l'analyse** (valeurs,
  seuils, pondérations, scores) est conservée sur la demande : modifier les paramètres plus tard ne change pas l'historique.
- **Direction** : peut aussi **rejeter le choix** et demander une nouvelle consultation (motif obligatoire).
- **Avoir et paiement partiel** : l'avoir du fournisseur est déduit du montant dû (la facture est conforme quand facture − avoir = montant
  commandé et reçu). Le paiement peut être partiel (montant, date, mode, référence) : statuts « conforme » → « partiellement payee » → « payee ».
  Une facture dont le règlement est commencé n'est plus modifiable.
- **Réception** (`CalculReception`) : surplus (au-delà du reliquat) ni accepté ni payé ; non conforme → bon de retour ;
  substitution ou douteux → quarantaine (à libérer ou à renvoyer) ; livraison partielle → reliquat.
- **Paiement** : seulement si la marchandise est arrivée, la facture existe, son montant égale ce qui a été commandé **et reçu**, et
  aucune réclamation n'est ouverte (blocage désactivable dans les paramètres).
- **Réclamations** : « Envoyer la réclamation au fournisseur » enregistre la réclamation (référence `REC-AAAA-NNNN`), la transmet dans la
  section *Réclamations* de l'espace du fournisseur concerné et le notifie, sans aucun e-mail. Le fournisseur y voit bon de commande, article,
  cause, description, quantité retournée, quantité restant à livrer, date et statut, et répond (remplacement, livraison des quantités manquantes,
  avoir, réparation, refus justifié ou autre proposition) ; le service Achat est notifié et chaque échange (date, auteur) est conservé.
  Statuts : `ouverte` → `reponse fournisseur recue` → `en cours de resolution` → `resolue`. Une réponse ne clôture jamais : seul le service
  Achat marque la réclamation résolue après vérification. Tant qu'elle n'est pas résolue, le paiement reste bloqué (paramètre financier).
  « Quantité à renvoyer » n'est active que pour détérioration, mauvaise qualité et défaut de fonctionnement (sortie de stock + bon de retour).
- **E-mail (facultatif)** : si un serveur SMTP est configuré, un e-mail est aussi envoyé ; sinon rien n'est bloqué ni affiché comme erreur.
  Exemple Gmail (mot de passe d'application), à exécuter avant `mvn spring-boot:run` :
  ```bash
  export SPRING_MAIL_HOST=smtp.gmail.com SPRING_MAIL_PORT=587
  export SPRING_MAIL_USERNAME=vous@gmail.com SPRING_MAIL_PASSWORD=mot-de-passe-application
  export SPRING_MAIL_PROPERTIES_MAIL_SMTP_AUTH=true SPRING_MAIL_PROPERTIES_MAIL_SMTP_STARTTLS_ENABLE=true
  export MAIL_EXPEDITEUR=vous@gmail.com
  ```
- Tout est tracé dans `historique_statut` (`DEMANDE_ACHAT`, `BON_COMMANDE`, `FACTURE`, `RECLAMATION`), notifié et signalé par des pastilles.

Code : `entity/achat`, `repository/achat`, `service/achat`, `controller/achat`, `dto/achat`, `templates/achat`.

---

## 3 ter. Règles de gestion

### Accès et rôles

- Connexion par **matricule** (employé) ou **e-mail** (candidat) ; mots de passe chiffrés.
- Les rôles viennent du **poste actuel** : directeur (tous les droits), manager de département, RH, Finance, Achats,
  directeur financier (manager de Finance), chef comptable.
- Un manager ne voit que les besoins de **son département**.
- Chaque changement de statut est **tracé** (auteur, date, commentaire) et **notifié** aux personnes concernées.

### Recrutement

| Étape | Règles |
|-------|--------|
| Besoin (manager) | Service du bon département ; poste existant obligatoire pour une recherche de personnel ; âge min ≤ âge max ; date de commencement non passée. |
| Analyse RH | La RH fixe le salaire mensuel d'après la grille salariale. |
| Validation Finance | Dépense annuelle = nombre × salaire mensuel × 12. Validée seulement si le **budget restant de l'année** la couvre, sinon refusée. La dépense validée est imputée sur le budget. |
| Offre d'emploi | Une seule offre par besoin. Parcours : enregistrée (RH) → validée (directeur) → publiée (RH) → `fin`. Passe à `fin` automatiquement quand tous les postes sont pourvus. |
| Candidature | Une seule candidature par compte et par offre ; offre fermée ou expirée refusée ; un employé candidat doit saisir son matricule. |
| Sélection | `cree` → `selectionne` → `teste techniquement` → `entretien ok` → `succes`. Rejet possible à chaque étape avant `succes`, avec un motif. |
| Proposition | Chaque champ (salaire, type de contrat, date de début, date de fin) est accepté (Oui) ou refusé (Non) : tout Oui → validée, tout Non → refusée, sinon en attente (la RH accepte les souhaits, révise ou clôt). Aucune réponse après la date limite. |
| Contrat et embauche | Contrat généré, signé par le candidat, validé par la RH. À la validation : l'employé est créé (matricule `EMPxxxx`) ou son ancien poste est libéré et son ancien contrat passe à `rompu` ; le nouveau poste devient occupé ; l'employé devient manager du département si le poste l'est. |

### Achats, stock et réclamations

- **Demande d'achat** : ouverte à tout employé, chaque ligne a un article et une quantité d'au moins 1.
  - Le **supérieur** (manager du département) valide ; si le demandeur est lui-même ce manager, c'est la direction.
    Personne ne valide sa propre demande ; la demande du directeur est validée d'office.
  - **Matière première** : lancée directement par le service achats, sans validation du supérieur.
    Matière première et article hors matière première ne se mélangent pas dans une même demande.
- **Stock** : contrôlé avant tout achat. Ce qui est disponible est servi sans achat et sorti du stock ; si tout l'est, la demande est
  « satisfaite par le stock », sinon on passe à la consultation. Un refus ultérieur remet les quantités servies en stock.
  Le stock ne peut jamais être négatif ; il y a deux stocks, **utilisable** et **quarantaine**.
- **Consultation** : le service achats choisit au moins **3 fournisseurs compatibles** (selon leurs catégories ; minimum paramétrable) et leur
  envoie la **demande de cotation** (articles, quantités, date souhaitée). Chaque fournisseur dépose lui-même son offre dans son espace
  (quantité disponible, prix, délais, n° et PDF de proforma) ou refuse la demande ; le service achats ne saisit ni ne modifie aucun prix.
  Dès le minimum d'offres valides reçu, le système compare les offres et propose la meilleure (comparaison sur le **montant total**, critères
  dans l'ordre de priorité, écarts sous les seuils = égalité, puis prix, livraison la plus rapide, paiement le plus long).
  Retenir une autre offre exige une **justification**.
- **Validations** : jusqu'au **seuil (100 000 Ar, paramétrable)** → chef comptable ; strictement au-dessus → **directeur financier**
  obligatoire ; puis la direction générale tranche en dernier ressort et **émet le bon de commande**. Tout refus exige un motif.
- **Réception** : surplus (au-delà du reliquat) ni accepté ni payé, avec bon de retour ; non conforme → refusé, bon de retour ;
  substitution ou douteux → quarantaine, à libérer ou à renvoyer ; livraison partielle → reliquat. Un écart entre le BL et le BR est signalé.
  Le bon de commande est « reçu » seulement quand le reliquat est nul et que rien n'est en quarantaine.
- **Paiement** (finance) : possible seulement si les quatre contrôles passent : marchandise arrivée, facture existante, montant égal à
  ce qui a été commandé **et reçu**, aucune réclamation ouverte (blocage paramétrable).
- **Réclamation** : depuis une ligne de commande, tant que le bon n'est pas payé. Causes : détérioration, mauvaise qualité,
  non-conformité, quantité manquante, défaut de fonctionnement, retard de livraison, anomalie, autre. Détérioration, mauvaise qualité et
  défaut de fonctionnement déclenchent un **bon de retour** et sortent la quantité du stock utilisable (le reliquat attend le remplacement).
  Envoi par e-mail au fournisseur, réponse du fournisseur depuis son espace, clôture par le service achats.
- **Réception** : réservée au **magasinier** ; le directeur achats décide du sort de la quarantaine et du surplus.

### Points à valider avec l'équipe

Pas encore couverts : génération du PDF du bon de commande, pièces jointes (PDF du devis, photos de réclamation), avenants au BC,
brouillon de demande, bon de sortie interne, notifications aux fournisseurs (ils voient leurs pastilles à la connexion).
Blocage du paiement pendant une réclamation (activé par défaut) ; application du seuil à tous les types d'achat (oui par défaut) ;
sens du mot « bande » dans les notes d'origine (non interprété). Voir [`TODO2.md`](TODO2.md).

---

## 4. Écarts par rapport au MCD d'origine (et pourquoi)

| Changement | Raison |
|------------|--------|
| MySQL → PostgreSQL, `ON UPDATE CURRENT_TIMESTAMP` → triggers | demandé ; PostgreSQL n'a pas `ON UPDATE` |
| `departement.code` | savoir qui est RH / Finance / Direction |
| `besoin.id_poste`, `id_type_contrat` (FK au lieu d'un texte), `salaire_mensuel`, `commentaire_rh`, `depense_annuelle`, `annee_budget`, `commentaire_finance` ; `id_services` → `id_service` | étapes RH (grille salariale) et Finance (dépense = nombre × salaire × 12) |
| table `budget_annuel` | afficher le budget restant à la Finance |
| `compte` : e-mail, nom, prénom, téléphone, date de naissance, sexe, adresse ; suppression de `compte.id_candidature` | se connecter et identifier le candidat ; un compte peut avoir plusieurs candidatures (`candidature.id_compte`) |
| `candidature` : diplôme, expérience, lettre de motivation, commentaire RH | contenu de la candidature |
| `proposition.id_candidature`, `proposition.id_poste`, statut `enregistre` | savoir à qui et pour quel poste ; le flux crée la proposition au statut « enregistré » |
| tables `reponse_proposition`, `message_proposition` | réponse Oui/Non champ par champ + discussion RH ↔ candidat |
| `contrat` : `id_employe` facultatif, `id_candidature`, poste, salaire, dates, dates de signature | l'employé n'existe qu'après validation du contrat |
| tables `historique_statut`, `notification` | traçabilité de chaque statut, messages au candidat / à l'employé |
