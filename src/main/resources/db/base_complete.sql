-- Base complète autonome Mr Tovo (PostgreSQL).
-- Contient le schéma courant et les données de référence/démonstration.
-- IMPORTANT : DROP SCHEMA public CASCADE efface les tables et données existantes.
-- Cible attendue : base rh (voir application.properties).

-- =================================================================
-- Mr Tovo : application de gestion RH — schéma PostgreSQL
--
-- Installation (base « rh ») :
--   createdb -h localhost -U postgres rh
--   psql -h localhost -U postgres -d rh -f src/main/resources/db/schema.sql
--   psql -h localhost -U postgres -d rh -f src/main/resources/db/data.sql
--
-- ATTENTION : ce script supprime puis recrée toutes les tables.
-- =================================================================

DROP SCHEMA IF EXISTS public CASCADE;
CREATE SCHEMA public;

-- -----------------------------------------------------------------
-- 0. TRAÇABILITÉ : date_modification mise à jour à chaque UPDATE
--    (équivalent PostgreSQL du « ON UPDATE CURRENT_TIMESTAMP » MySQL)
-- -----------------------------------------------------------------
CREATE OR REPLACE FUNCTION maj_date_modification() RETURNS TRIGGER AS $$
BEGIN
    NEW.date_modification = CURRENT_TIMESTAMP;
    RETURN NEW;
END;
$$ LANGUAGE plpgsql;

-- -----------------------------------------------------------------
-- 1. TABLES DE RÉFÉRENCE (LOOKUPS)
-- -----------------------------------------------------------------
CREATE TABLE statut_besoin (
    id_statut_besoin SERIAL PRIMARY KEY,
    libelle          VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE type_besoin (
    id_type_besoin SERIAL PRIMARY KEY,
    libelle        VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE statut_offre (
    id_statut_offre SERIAL PRIMARY KEY,
    libelle         VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE statut_candidature (
    id_statut_candidature SERIAL PRIMARY KEY,
    libelle               VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE type_candidature (
    id_type_candidature SERIAL PRIMARY KEY,
    libelle             VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE statut_contrat (
    id_statut_contrat SERIAL PRIMARY KEY,
    libelle           VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE type_contrat (
    id_type_contrat SERIAL PRIMARY KEY,
    libelle         VARCHAR(100) NOT NULL UNIQUE
);

CREATE TABLE statut_proposition (
    id_statut_proposition SERIAL PRIMARY KEY,
    libelle               VARCHAR(100) NOT NULL UNIQUE
);

-- Adresse structurée de résidence (évite les saisies libres incohérentes).
CREATE TABLE ville (
    id_ville SERIAL PRIMARY KEY,
    libelle VARCHAR(150) NOT NULL UNIQUE
);
CREATE TABLE commune (
    id_commune SERIAL PRIMARY KEY,
    id_ville INT NOT NULL REFERENCES ville (id_ville),
    libelle VARCHAR(150) NOT NULL,
    UNIQUE (id_ville, libelle)
);
CREATE TABLE fokontany (
    id_fokontany SERIAL PRIMARY KEY,
    id_commune INT NOT NULL REFERENCES commune (id_commune),
    libelle VARCHAR(150) NOT NULL,
    UNIQUE (id_commune, libelle)
);

-- -----------------------------------------------------------------
-- 2. STRUCTURE ENTREPRISE
-- -----------------------------------------------------------------
CREATE TABLE departement (
    id_departement    SERIAL PRIMARY KEY,
    code              VARCHAR(20)  NOT NULL UNIQUE, -- DIR, RH, FIN, ... : sert à donner les droits
    libelle           VARCHAR(150) NOT NULL,
    id_manager_actuel INT NULL                      -- FK vers employe_compte (ajoutée plus bas)
);

CREATE TABLE service (
    id_service     SERIAL PRIMARY KEY,
    libelle        VARCHAR(150) NOT NULL,
    id_departement INT NOT NULL REFERENCES departement (id_departement)
);

CREATE TABLE poste (
    id_poste          SERIAL PRIMARY KEY,
    libelle           VARCHAR(150) NOT NULL,
    id_departement    INT REFERENCES departement (id_departement),
    id_service        INT REFERENCES service (id_service),
    est_manager       BOOLEAN   NOT NULL DEFAULT FALSE,
    est_directeur     BOOLEAN   NOT NULL DEFAULT FALSE,
    est_occupe        BOOLEAN   NOT NULL DEFAULT FALSE,
    est_actif         BOOLEAN   NOT NULL DEFAULT TRUE,
    date_modification TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE grille_salaire (
    id_grille_salaire SERIAL PRIMARY KEY,
    valeur            NUMERIC(12, 2) NOT NULL CHECK (valeur > 0),
    id_poste          INT NOT NULL REFERENCES poste (id_poste),
    anciennete_min    INT NOT NULL DEFAULT 0,
    anciennete_max    INT NOT NULL DEFAULT 0
);

-- Budget annuel de l'entreprise (étape Finance)
CREATE TABLE budget_annuel (
    id_budget_annuel SERIAL PRIMARY KEY,
    annee            INT            NOT NULL UNIQUE,
    montant          NUMERIC(15, 2) NOT NULL CHECK (montant >= 0)
);

-- Employé = compte de connexion par matricule
CREATE TABLE employe_compte (
    id_employe        SERIAL PRIMARY KEY,
    nom               VARCHAR(100) NOT NULL,
    prenom            VARCHAR(100) NOT NULL,
    matricule         VARCHAR(50)  NOT NULL UNIQUE,
    email             VARCHAR(150),
    id_poste_actuel   INT NULL REFERENCES poste (id_poste),
    id_contrat_actuel INT NULL,                     -- FK vers contrat (ajoutée plus bas)
    mot_de_passe      VARCHAR(255) NOT NULL,        -- BCrypt
    date_embauche     DATE,
    date_modification TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE departement
    ADD CONSTRAINT fk_departement_manager FOREIGN KEY (id_manager_actuel) REFERENCES employe_compte (id_employe);

-- -----------------------------------------------------------------
-- 3. BESOINS ET OFFRES D'EMPLOI
-- -----------------------------------------------------------------
CREATE TABLE besoin (
    id_besoin           SERIAL PRIMARY KEY,
    id_manager          INT          NOT NULL REFERENCES employe_compte (id_employe),
    id_type_besoin      INT          NOT NULL REFERENCES type_besoin (id_type_besoin),
    id_statut_besoin    INT          NOT NULL REFERENCES statut_besoin (id_statut_besoin),
    id_departement      INT          NOT NULL REFERENCES departement (id_departement),
    id_service          INT          NOT NULL REFERENCES service (id_service),
    id_poste            INT NULL REFERENCES poste (id_poste), -- poste existant visé (recherche personnel / stagiaire)
    intitule            VARCHAR(150) NOT NULL,
    nombre              INT          NOT NULL CHECK (nombre > 0),
    sexe                VARCHAR(20),                          -- Homme / Femme / Indifférent
    age_min             INT,
    age_max             INT,
    id_type_contrat     INT          NOT NULL REFERENCES type_contrat (id_type_contrat),
    date_commencement   DATE,
    budget              NUMERIC(12, 2),                       -- budget mensuel estimé par le manager
    motif               TEXT,
    -- Analyse RH (étape 3)
    salaire_mensuel     NUMERIC(12, 2),                       -- salaire retenu d'après la grille salariale
    commentaire_rh      TEXT,
    -- Décision Finance (étape 4)
    depense_annuelle    NUMERIC(15, 2),                       -- nombre x salaire_mensuel x 12
    annee_budget        INT,
    commentaire_finance TEXT,
    date_creation       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_modification   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (age_min IS NULL OR age_max IS NULL OR age_min <= age_max)
);

CREATE TABLE offre_emploi (
    id_offre          SERIAL PRIMARY KEY,
    id_besoin         INT          NOT NULL UNIQUE REFERENCES besoin (id_besoin), -- une offre par besoin
    intitule          VARCHAR(150) NOT NULL,
    id_departement    INT          NOT NULL REFERENCES departement (id_departement),
    id_service        INT          NOT NULL REFERENCES service (id_service),
    description       TEXT,
    profil            TEXT,                                -- compétences / profil recherché
    date_creation     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_fin          DATE,                                -- date limite de candidature
    date_modification TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    id_statut_offre   INT          NOT NULL REFERENCES statut_offre (id_statut_offre)
);

-- -----------------------------------------------------------------
-- 4. CANDIDATURES ET COMPTES CANDIDATS
-- -----------------------------------------------------------------
-- Compte du candidat (employé, externe ou ancienne relation), identifiant = e-mail.
-- Un compte peut porter plusieurs candidatures (candidature.id_compte).
CREATE TABLE compte (
    id_compte      SERIAL PRIMARY KEY,
    email          VARCHAR(150) NOT NULL UNIQUE,
    mot_de_passe   VARCHAR(255) NOT NULL,                  -- BCrypt
    nom            VARCHAR(100) NOT NULL,
    prenom         VARCHAR(100) NOT NULL,
    telephone      VARCHAR(30),
    date_naissance DATE,
    sexe           VARCHAR(20),
    adresse        VARCHAR(255),
    ville          VARCHAR(100),
    id_ville       INT REFERENCES ville (id_ville),
    id_commune     INT REFERENCES commune (id_commune),
    id_fokontany   INT REFERENCES fokontany (id_fokontany),
    lot             VARCHAR(100),
    date_creation  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE candidature (
    id_candidature        SERIAL PRIMARY KEY,
    id_compte             INT       NOT NULL REFERENCES compte (id_compte),
    date_candidature      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    id_departement        INT       NOT NULL REFERENCES departement (id_departement),
    id_employe            INT NULL REFERENCES employe_compte (id_employe), -- si employé / ancienne relation
    id_offre              INT       NOT NULL REFERENCES offre_emploi (id_offre),
    id_statut_candidature INT       NOT NULL REFERENCES statut_candidature (id_statut_candidature),
    id_type_candidature   INT       NOT NULL REFERENCES type_candidature (id_type_candidature),
    id_type_contrat       INT       NOT NULL REFERENCES type_contrat (id_type_contrat),
    diplome               VARCHAR(150),
    annees_experience     INT,
    lettre_motivation     TEXT,
    experience_professionnelle TEXT,              -- parcours professionnel détaillé (facultatif)
    metier_recherche       VARCHAR(150),
    presentation           TEXT,
    formations             TEXT,
    competences            TEXT,
    qualites               TEXT,
    langues                TEXT,
    projets                TEXT,
    certifications         TEXT,
    centres_interet        TEXT,
    linkedin               VARCHAR(255),
    github                 VARCHAR(255),
    portfolio              VARCHAR(255),
    photo                   BYTEA,
    photo_type              VARCHAR(50),
    date_test_technique   TIMESTAMP NULL,
    date_entretien        TIMESTAMP NULL,
    commentaire_rh        TEXT,
    date_modification     TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id_compte, id_offre)                         -- une seule candidature par offre et par compte
);

-- CV déposés avec une candidature (un enregistrement par dépôt)
CREATE TABLE cv (
    id_cv           SERIAL PRIMARY KEY,
    id_candidature  INT          NOT NULL REFERENCES candidature (id_candidature),
    nom_fichier     VARCHAR(255) NOT NULL,
    fichier         BYTEA        NOT NULL,                      -- PDF
    date_depot      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    id_employe      INT NULL REFERENCES employe_compte (id_employe), -- employé RH qui a traité le CV
    date_traitement TIMESTAMP NULL
);

-- Rubriques répétables d'un CV : candidat ou personne déjà employée.
CREATE TABLE cv_element (
    id_cv_element  SERIAL PRIMARY KEY,
    id_candidature INT NULL REFERENCES candidature (id_candidature) ON DELETE CASCADE,
    id_employe     INT NULL REFERENCES employe_compte (id_employe) ON DELETE CASCADE,
    type           VARCHAR(30)  NOT NULL CHECK (type IN ('EXPERIENCE','FORMATION','COMPETENCE','QUALITE','LANGUE','PROJET','CERTIFICATION','INTERET','LIEN')),
    titre          VARCHAR(255) NOT NULL,
    sous_titre     VARCHAR(255),
    date_debut     VARCHAR(20),
    date_fin       VARCHAR(20),
    description    TEXT,
    niveau         VARCHAR(100),
    url            VARCHAR(500),
    ordre          INT NOT NULL DEFAULT 0,
    CHECK ((id_candidature IS NOT NULL)::int + (id_employe IS NOT NULL)::int = 1)
);
CREATE INDEX idx_cv_element_candidature ON cv_element (id_candidature, type, ordre);
CREATE INDEX idx_cv_element_employe ON cv_element (id_employe, type, ordre);

-- Documents administratifs des employés déjà présents (CV ou ancien contrat numérisé).
CREATE TABLE document_employe (
    id_document  SERIAL PRIMARY KEY,
    id_employe   INT NOT NULL REFERENCES employe_compte (id_employe) ON DELETE CASCADE,
    type         VARCHAR(20) NOT NULL CHECK (type IN ('CV','CONTRAT')),
    nom_fichier  VARCHAR(255) NOT NULL,
    fichier      BYTEA NOT NULL,
    mime_type    VARCHAR(100) NOT NULL DEFAULT 'application/pdf',
    date_document DATE,
    date_depot   TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    description TEXT
);

-- CIN, passeport ou permis lié au CV d'un candidat ou d'un employé.
CREATE TABLE document_identite (
    id_document_identite SERIAL PRIMARY KEY,
    id_candidature INT UNIQUE REFERENCES candidature (id_candidature) ON DELETE CASCADE,
    id_employe INT UNIQUE REFERENCES employe_compte (id_employe) ON DELETE CASCADE,
    type VARCHAR(20) NOT NULL CHECK (type IN ('CIN','PASSEPORT','PERMIS')),
    nom_fichier VARCHAR(255) NOT NULL,
    mime_type VARCHAR(100) NOT NULL,
    fichier BYTEA NOT NULL,
    date_depot TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK ((id_candidature IS NOT NULL)::int + (id_employe IS NOT NULL)::int = 1)
);

-- -----------------------------------------------------------------
-- 5. PROPOSITIONS, CONTRATS ET EMPLOYÉS
-- -----------------------------------------------------------------
CREATE TABLE proposition (
    id_proposition         SERIAL PRIMARY KEY,
    id_offre               INT            NOT NULL REFERENCES offre_emploi (id_offre),
    id_candidature         INT            NOT NULL REFERENCES candidature (id_candidature),
    id_poste               INT            NOT NULL REFERENCES poste (id_poste), -- poste qui sera occupé
    salaire                NUMERIC(12, 2) NOT NULL CHECK (salaire > 0),
    id_type_contrat        INT            NOT NULL REFERENCES type_contrat (id_type_contrat),
    date_commencement      DATE           NOT NULL,
    date_fin               DATE,                                               -- vide pour un CDI
    date_limite_validation DATE           NOT NULL,
    id_statut_proposition  INT            NOT NULL REFERENCES statut_proposition (id_statut_proposition),
    date_creation          TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_modification      TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Réponse du candidat, champ par champ (Oui / Non + valeur souhaitée si Non)
CREATE TABLE reponse_proposition (
    id_reponse_proposition     SERIAL PRIMARY KEY,
    id_proposition             INT       NOT NULL REFERENCES proposition (id_proposition),
    accepte_salaire            BOOLEAN   NOT NULL,
    salaire_souhaite           NUMERIC(12, 2),
    accepte_type_contrat       BOOLEAN   NOT NULL,
    id_type_contrat_souhaite   INT REFERENCES type_contrat (id_type_contrat),
    accepte_date_commencement  BOOLEAN   NOT NULL,
    date_commencement_souhaite DATE,
    accepte_date_fin           BOOLEAN,                 -- NULL si la proposition n'a pas de date de fin
    date_fin_souhaite          DATE,
    commentaire                TEXT,
    date_reponse               TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Discussion RH <-> candidat autour d'une proposition
CREATE TABLE message_proposition (
    id_message     SERIAL PRIMARY KEY,
    id_proposition INT         NOT NULL REFERENCES proposition (id_proposition),
    auteur         VARCHAR(20) NOT NULL CHECK (auteur IN ('CANDIDAT', 'RH')),
    id_employe     INT REFERENCES employe_compte (id_employe), -- employé RH auteur
    contenu        TEXT        NOT NULL,
    date_envoi     TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE contrat (
    id_contrat              SERIAL PRIMARY KEY,
    id_employe              INT NULL REFERENCES employe_compte (id_employe), -- rempli à la validation
    id_candidature          INT            NOT NULL REFERENCES candidature (id_candidature),
    id_proposition          INT            NOT NULL UNIQUE REFERENCES proposition (id_proposition),
    id_statut_contrat       INT            NOT NULL REFERENCES statut_contrat (id_statut_contrat),
    id_type_contrat         INT            NOT NULL REFERENCES type_contrat (id_type_contrat),
    id_poste                INT            NOT NULL REFERENCES poste (id_poste),
    salaire                 NUMERIC(12, 2) NOT NULL,
    date_debut              DATE           NOT NULL,
    date_fin                DATE,
    date_creation           TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_signature_candidat TIMESTAMP,
    date_signature_rh       TIMESTAMP,
    date_modification       TIMESTAMP      NOT NULL DEFAULT CURRENT_TIMESTAMP
);

ALTER TABLE employe_compte
    ADD CONSTRAINT fk_employe_contrat FOREIGN KEY (id_contrat_actuel) REFERENCES contrat (id_contrat);

CREATE TABLE historique_employe (
    id_historique_employe SERIAL PRIMARY KEY,
    id_employe            INT       NOT NULL REFERENCES employe_compte (id_employe),
    id_poste              INT       NOT NULL REFERENCES poste (id_poste),
    id_contrat            INT       NOT NULL REFERENCES contrat (id_contrat),
    date                  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- -----------------------------------------------------------------
-- 6. TRANSVERSAL : historique des statuts et notifications
-- -----------------------------------------------------------------
-- Chaque changement de statut (besoin, offre, candidature, proposition, contrat) est tracé ici
CREATE TABLE historique_statut (
    id_historique_statut SERIAL PRIMARY KEY,
    entite               VARCHAR(30)  NOT NULL, -- BESOIN, OFFRE, CANDIDATURE, PROPOSITION, CONTRAT
    id_entite            INT          NOT NULL,
    ancien_statut        VARCHAR(100),
    nouveau_statut       VARCHAR(100) NOT NULL,
    auteur               VARCHAR(150),
    commentaire          TEXT,
    date_changement      TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX idx_historique_statut_entite ON historique_statut (entite, id_entite);

-- Messages de l'entreprise vers un candidat (id_compte) ou un employé (id_employe)
CREATE TABLE notification (
    id_notification SERIAL PRIMARY KEY,
    id_compte       INT REFERENCES compte (id_compte),
    id_employe      INT REFERENCES employe_compte (id_employe),
    message         VARCHAR(500) NOT NULL,
    lien            VARCHAR(255),
    lue             BOOLEAN      NOT NULL DEFAULT FALSE,
    date_creation   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CHECK (id_compte IS NOT NULL OR id_employe IS NOT NULL)
);

-- -----------------------------------------------------------------
-- 7. TRIGGERS date_modification
-- -----------------------------------------------------------------
CREATE TRIGGER trg_poste_modif BEFORE UPDATE ON poste
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();
CREATE TRIGGER trg_employe_modif BEFORE UPDATE ON employe_compte
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();
CREATE TRIGGER trg_besoin_modif BEFORE UPDATE ON besoin
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();
CREATE TRIGGER trg_offre_modif BEFORE UPDATE ON offre_emploi
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();
CREATE TRIGGER trg_candidature_modif BEFORE UPDATE ON candidature
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();
CREATE TRIGGER trg_proposition_modif BEFORE UPDATE ON proposition
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();
CREATE TRIGGER trg_contrat_modif BEFORE UPDATE ON contrat
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();


-- =================================================================
-- Données initiales intégrées depuis data.sql
-- =================================================================
-- =================================================================
-- Mr Tovo : données de référence + jeu de démonstration
-- À exécuter après schema.sql.
-- Mot de passe de tous les employés de démo : 1234
-- =================================================================

-- -----------------------------------------------------------------
-- 1. VALEURS DE RÉFÉRENCE (les libellés sont utilisés par le code : ne pas les renommer)
-- -----------------------------------------------------------------
INSERT INTO statut_besoin (libelle) VALUES ('cree'), ('envoie Finance'), ('valide Finance'), ('refuse finance');
INSERT INTO type_besoin (libelle) VALUES ('creation poste'), ('recherche personnel'), ('recherche stagiaire');
INSERT INTO statut_offre (libelle) VALUES ('enregistre'), ('valide'), ('publie'), ('fin');
INSERT INTO statut_candidature (libelle) VALUES ('cree'), ('selectionne'), ('teste techniquement'), ('entretien ok'), ('succes'), ('rejete');
INSERT INTO type_candidature (libelle) VALUES ('employe'), ('externe'), ('ancienne relation');
INSERT INTO statut_contrat (libelle) VALUES ('cree'), ('signe'), ('valide'), ('annule'), ('rompu');
INSERT INTO type_contrat (libelle) VALUES ('CE'), ('CDD'), ('CDI');
INSERT INTO statut_proposition (libelle) VALUES ('enregistre'), ('valide'), ('refuse'), ('en attente');

-- Localités de résidence proposées dans le formulaire.
INSERT INTO ville (libelle) VALUES ('Antananarivo'), ('Antsirabe'), ('Toamasina'), ('Fianarantsoa'), ('Mahajanga'), ('Toliara');

INSERT INTO commune (id_ville, libelle) VALUES
    (1, 'Antananarivo Renivohitra'), (1, 'Ambohimangakely'), (1, 'Alasora'), (1, 'Tanjombato'),
    (2, 'Antsirabe I'), (3, 'Toamasina I'), (4, 'Fianarantsoa I'), (5, 'Mahajanga I'), (6, 'Toliara I');

INSERT INTO fokontany (id_commune, libelle) VALUES
    (1, 'Analakely'), (1, 'Antaninarenina'), (1, 'Isoraka'), (1, 'Ankadifotsy'), (1, 'Andavamamba'),
    (2, 'Ambohimangakely'), (2, 'Betsizaraina'),
    (3, 'Alasora'), (3, 'Ambohimarina'),
    (4, 'Tanjombato'), (4, 'Ambohimanatrika'),
    (5, 'Mahazoarivo'), (5, 'Avaratsena'),
    (6, 'Tanambao V'), (6, 'Ankirihiry'),
    (7, 'Ambatomena'), (7, 'Talatamaty'),
    (8, 'Mahabibo'), (8, 'Tsararano'),
    (9, 'Tanambao I'), (9, 'Betania');

-- -----------------------------------------------------------------
-- 2. STRUCTURE DE L'ENTREPRISE (démo)
-- -----------------------------------------------------------------
INSERT INTO departement (code, libelle) VALUES
    ('DIR', 'Direction Générale'),     -- 1
    ('RH', 'Ressources Humaines'),     -- 2
    ('FIN', 'Finance'),                -- 3
    ('INFO', 'Informatique');          -- 4

INSERT INTO service (libelle, id_departement) VALUES
    ('Direction', 1),                     -- 1
    ('Recrutement', 2),                   -- 2
    ('Administration du personnel', 2),   -- 3
    ('Comptabilité', 3),                  -- 4
    ('Développement', 4),                 -- 5
    ('Infrastructure', 4);                -- 6

INSERT INTO poste (libelle, id_departement, id_service, est_manager, est_directeur, est_occupe) VALUES
    ('Directeur général', 1, 1, FALSE, TRUE, TRUE),      -- 1
    ('Manager RH', 2, 2, TRUE, FALSE, TRUE),             -- 2
    ('Chargé de recrutement', 2, 2, FALSE, FALSE, TRUE), -- 3
    ('Manager Finance', 3, 4, TRUE, FALSE, TRUE),        -- 4
    ('Comptable', 3, 4, FALSE, FALSE, TRUE),             -- 5
    ('Manager Informatique', 4, 5, TRUE, FALSE, TRUE),   -- 6
    ('Chef de projet', 4, 5, FALSE, FALSE, TRUE),        -- 7
    ('Chef de service', 4, 6, FALSE, FALSE, TRUE),       -- 8
    ('Développeur junior 1', 4, 5, FALSE, FALSE, TRUE),  -- 9
    ('Développeur junior 2', 4, 5, FALSE, FALSE, FALSE), -- 10 (vacant)
    ('Stagiaire développeur', 4, 5, FALSE, FALSE, FALSE);-- 11 (vacant)

-- Grille salariale mensuelle (Ariary) selon l'ancienneté (années)
INSERT INTO grille_salaire (valeur, id_poste, anciennete_min, anciennete_max) VALUES
    (8000000, 1, 0, 50),
    (4500000, 2, 0, 5), (5500000, 2, 6, 50),
    (1800000, 3, 0, 3), (2300000, 3, 4, 50),
    (4500000, 4, 0, 5), (5500000, 4, 6, 50),
    (1800000, 5, 0, 3), (2300000, 5, 4, 50),
    (4800000, 6, 0, 5), (5800000, 6, 6, 50),
    (3500000, 7, 0, 5), (4200000, 7, 6, 50),
    (3200000, 8, 0, 5), (3900000, 8, 6, 50),
    (2000000, 9, 0, 2), (2500000, 9, 3, 50),
    (2000000, 10, 0, 2), (2500000, 10, 3, 50),
    (500000, 11, 0, 1);

INSERT INTO budget_annuel (annee, montant) VALUES (2026, 400000000), (2027, 450000000);

-- Employés de démo (mot de passe : 1234)
INSERT INTO employe_compte (nom, prenom, matricule, email, id_poste_actuel, mot_de_passe, date_embauche) VALUES
    ('Rakoto', 'Jean', 'DIR001', 'jean.rakoto@mrtovo.mg', 1, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2015-01-05'),
    ('Rabe', 'Hery', 'RH001', 'hery.rabe@mrtovo.mg', 2, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2018-03-01'),
    ('Rasoa', 'Miora', 'RH002', 'miora.rasoa@mrtovo.mg', 3, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2021-06-14'),
    ('Randria', 'Fara', 'FIN001', 'fara.randria@mrtovo.mg', 4, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2017-09-01'),
    ('Rajao', 'Tiana', 'FIN002', 'tiana.rajao@mrtovo.mg', 5, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2022-02-01'),
    ('Rakotobe', 'Andry', 'INF001', 'andry.rakotobe@mrtovo.mg', 6, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2016-11-07'),
    ('Razafy', 'Lova', 'INF002', 'lova.razafy@mrtovo.mg', 7, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2019-04-15'),
    ('Ravelo', 'Niry', 'INF003', 'niry.ravelo@mrtovo.mg', 8, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2020-01-20'),
    ('Rasolo', 'Faly', 'INF004', 'faly.rasolo@mrtovo.mg', 9, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', '2024-07-01');

UPDATE departement SET id_manager_actuel = 1 WHERE code = 'DIR';
UPDATE departement SET id_manager_actuel = 2 WHERE code = 'RH';
UPDATE departement SET id_manager_actuel = 4 WHERE code = 'FIN';
UPDATE departement SET id_manager_actuel = 6 WHERE code = 'INFO';



-- =================================================================
-- Module achats, stock et réclamations (identique à migration_achats.sql)
-- Mot de passe des employés de démo ajoutés : 1234
-- =================================================================
-- -----------------------------------------------------------------
-- 1. Rôle « chef comptable » (validation des achats sous le seuil)
-- -----------------------------------------------------------------
ALTER TABLE poste ADD COLUMN IF NOT EXISTS est_chef_comptable BOOLEAN NOT NULL DEFAULT FALSE;

-- -----------------------------------------------------------------
-- 2. Tables de référence (libellés utilisés par le code : ne pas les renommer)
-- -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS statut_demande_achat (
    id_statut_demande_achat SERIAL PRIMARY KEY,
    libelle                 VARCHAR(100) NOT NULL UNIQUE
);
CREATE TABLE IF NOT EXISTS statut_bon_commande (
    id_statut_bon_commande SERIAL PRIMARY KEY,
    libelle                VARCHAR(100) NOT NULL UNIQUE
);
CREATE TABLE IF NOT EXISTS statut_facture (
    id_statut_facture SERIAL PRIMARY KEY,
    libelle           VARCHAR(100) NOT NULL UNIQUE
);
CREATE TABLE IF NOT EXISTS statut_reclamation (
    id_statut_reclamation SERIAL PRIMARY KEY,
    libelle               VARCHAR(100) NOT NULL UNIQUE
);

INSERT INTO statut_demande_achat (libelle) VALUES
    ('cree'), ('validee superieur'), ('satisfaite par le stock'), ('consultation fournisseurs'),
    ('a valider comptable'), ('a valider directeur financier'), ('a valider direction'),
    ('commandee'), ('refusee')
ON CONFLICT (libelle) DO NOTHING;
INSERT INTO statut_bon_commande (libelle) VALUES ('emis'), ('partiellement recu'), ('recu'), ('paye')
ON CONFLICT (libelle) DO NOTHING;
INSERT INTO statut_facture (libelle) VALUES ('enregistree'), ('conforme'), ('non conforme'), ('payee')
ON CONFLICT (libelle) DO NOTHING;
INSERT INTO statut_reclamation (libelle) VALUES ('ouverte'), ('resolue')
ON CONFLICT (libelle) DO NOTHING;

-- -----------------------------------------------------------------
-- 3. Catalogue, stock (utilisable / quarantaine) et fournisseurs
-- -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS article (
    id_article           SERIAL PRIMARY KEY,
    code                 VARCHAR(30)  NOT NULL UNIQUE,
    libelle              VARCHAR(150) NOT NULL,
    unite                VARCHAR(20)  NOT NULL DEFAULT 'unité',
    est_matiere_premiere BOOLEAN      NOT NULL DEFAULT FALSE,
    quantite_utilisable  INT          NOT NULL DEFAULT 0 CHECK (quantite_utilisable >= 0),
    quantite_quarantaine INT          NOT NULL DEFAULT 0 CHECK (quantite_quarantaine >= 0),
    date_modification    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Journal de tous les mouvements de stock (quantite > 0 = entrée, < 0 = sortie)
CREATE TABLE IF NOT EXISTS mouvement_stock (
    id_mouvement_stock SERIAL PRIMARY KEY,
    id_article         INT          NOT NULL REFERENCES article (id_article),
    stock              VARCHAR(12)  NOT NULL CHECK (stock IN ('UTILISABLE', 'QUARANTAINE')),
    quantite           INT          NOT NULL,
    type               VARCHAR(30)  NOT NULL,
    reference          VARCHAR(100),
    auteur             VARCHAR(150),
    date_mouvement     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS fournisseur (
    id_fournisseur SERIAL PRIMARY KEY,
    nom            VARCHAR(150) NOT NULL UNIQUE,
    email          VARCHAR(150),
    telephone      VARCHAR(40),
    adresse        VARCHAR(255),
    est_actif      BOOLEAN      NOT NULL DEFAULT TRUE
);

-- Paramètres modifiables par la direction financière (seuil, écarts, priorités…)
CREATE TABLE IF NOT EXISTS parametre_achat (
    cle         VARCHAR(50)  PRIMARY KEY,
    valeur      VARCHAR(100) NOT NULL,
    description VARCHAR(255)
);

INSERT INTO parametre_achat (cle, valeur, description) VALUES
    ('seuil_validation', '100000', 'Seuil (Ar) : jusqu''au seuil le chef comptable valide, au-dessus le directeur financier'),
    ('nb_min_fournisseurs', '3', 'Nombre minimum de fournisseurs à consulter'),
    ('ecart_prix_pct', '5', 'Écart de prix (en % du montant total) en dessous duquel deux offres sont considérées à égalité'),
    ('ecart_livraison_jours', '3', 'Écart de délai de livraison (jours) en dessous duquel deux offres sont à égalité'),
    ('ecart_paiement_jours', '7', 'Écart de délai de paiement (jours) en dessous duquel deux offres sont à égalité'),
    ('ordre_priorite', 'PRIX,LIVRAISON,PAIEMENT', 'Ordre des critères pour proposer le fournisseur (PRIX, LIVRAISON, PAIEMENT)'),
    ('blocage_paiement_reclamation', 'true', 'Bloquer le paiement tant qu''une réclamation est ouverte (true / false)')
ON CONFLICT (cle) DO NOTHING;

-- -----------------------------------------------------------------
-- 4. Demande d'achat, offres des fournisseurs
-- -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS demande_achat (
    id_demande_achat        SERIAL PRIMARY KEY,
    reference               VARCHAR(30) UNIQUE,                  -- DA-2026-0001
    id_demandeur            INT          NOT NULL REFERENCES employe_compte (id_employe),
    id_departement          INT          NOT NULL REFERENCES departement (id_departement),
    type_achat              VARCHAR(30)  NOT NULL CHECK (type_achat IN ('MATIERE_PREMIERE', 'HORS_MATIERE_PREMIERE')),
    canal                   VARCHAR(10)  NOT NULL DEFAULT 'SYSTEME' CHECK (canal IN ('SYSTEME', 'EMAIL')),
    objet                   VARCHAR(200) NOT NULL,
    motif                   TEXT,
    date_souhaitee          DATE,
    id_besoin               INT NULL REFERENCES besoin (id_besoin), -- besoin en personnel lié (facultatif)
    id_statut_demande_achat INT          NOT NULL REFERENCES statut_demande_achat (id_statut_demande_achat),
    date_controle_stock     TIMESTAMP,
    id_offre_retenue        INT NULL,                            -- FK ajoutée plus bas
    justification_choix     TEXT,
    montant_retenu          NUMERIC(15, 2),
    date_creation           TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_modification       TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS demande_achat_ligne (
    id_demande_achat_ligne SERIAL PRIMARY KEY,
    id_demande_achat       INT NOT NULL REFERENCES demande_achat (id_demande_achat) ON DELETE CASCADE,
    id_article             INT NOT NULL REFERENCES article (id_article),
    quantite_demandee      INT NOT NULL CHECK (quantite_demandee > 0),
    quantite_stock         INT NOT NULL DEFAULT 0 CHECK (quantite_stock >= 0),   -- servie depuis le stock
    quantite_a_acheter     INT NOT NULL DEFAULT 0 CHECK (quantite_a_acheter >= 0),
    UNIQUE (id_demande_achat, id_article)
);

CREATE TABLE IF NOT EXISTS offre_fournisseur (
    id_offre_fournisseur SERIAL PRIMARY KEY,
    id_demande_achat     INT NOT NULL REFERENCES demande_achat (id_demande_achat) ON DELETE CASCADE,
    id_fournisseur       INT NOT NULL REFERENCES fournisseur (id_fournisseur),
    reference_proforma   VARCHAR(80),
    delai_livraison      INT NOT NULL CHECK (delai_livraison >= 0),         -- jours
    delai_paiement       INT NOT NULL CHECK (delai_paiement >= 0),          -- jours
    montant_total        NUMERIC(15, 2) NOT NULL,
    commentaire          TEXT,
    canal_reponse        VARCHAR(10) NOT NULL DEFAULT 'AUTRE' CHECK (canal_reponse IN ('EMAIL', 'PAPIER', 'AUTRE')),
    date_saisie          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id_demande_achat, id_fournisseur)
);

-- Base déjà migrée avant l'ajout du canal de réponse : on ajoute la colonne
ALTER TABLE offre_fournisseur
    ADD COLUMN IF NOT EXISTS canal_reponse VARCHAR(10) NOT NULL DEFAULT 'AUTRE' CHECK (canal_reponse IN ('EMAIL', 'PAPIER', 'AUTRE'));

-- Demande de cotation : le service achats choisit au moins 3 fournisseurs et leur envoie la demande ;
-- une offre (proforma) ne peut être saisie que pour un fournisseur consulté.
CREATE TABLE IF NOT EXISTS demande_cotation (
    id_demande_cotation SERIAL PRIMARY KEY,
    id_demande_achat    INT NOT NULL REFERENCES demande_achat (id_demande_achat) ON DELETE CASCADE,
    id_fournisseur      INT NOT NULL REFERENCES fournisseur (id_fournisseur),
    id_expediteur       INT REFERENCES employe_compte (id_employe),
    email_statut        VARCHAR(20),                             -- ENVOYE, NON_CONFIGURE, ECHEC, SANS_ADRESSE
    date_envoi          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    UNIQUE (id_demande_achat, id_fournisseur)
);

CREATE TABLE IF NOT EXISTS offre_fournisseur_ligne (
    id_offre_fournisseur_ligne SERIAL PRIMARY KEY,
    id_offre_fournisseur       INT NOT NULL REFERENCES offre_fournisseur (id_offre_fournisseur) ON DELETE CASCADE,
    id_demande_achat_ligne     INT NOT NULL REFERENCES demande_achat_ligne (id_demande_achat_ligne) ON DELETE CASCADE,
    prix_unitaire              NUMERIC(12, 2) NOT NULL CHECK (prix_unitaire >= 0)
);

DO $$
BEGIN
    IF NOT EXISTS (SELECT 1 FROM pg_constraint WHERE conname = 'fk_demande_achat_offre_retenue') THEN
        ALTER TABLE demande_achat ADD CONSTRAINT fk_demande_achat_offre_retenue
            FOREIGN KEY (id_offre_retenue) REFERENCES offre_fournisseur (id_offre_fournisseur);
    END IF;
END $$;

-- -----------------------------------------------------------------
-- 5. Bon de commande, réception (BR / BL), retours
-- -----------------------------------------------------------------
CREATE TABLE IF NOT EXISTS bon_commande (
    id_bon_commande        SERIAL PRIMARY KEY,
    numero                 VARCHAR(30) UNIQUE,                   -- BC-2026-0001
    id_demande_achat       INT NOT NULL UNIQUE REFERENCES demande_achat (id_demande_achat),
    id_offre_fournisseur   INT NOT NULL REFERENCES offre_fournisseur (id_offre_fournisseur),
    id_fournisseur         INT NOT NULL REFERENCES fournisseur (id_fournisseur),
    montant_total          NUMERIC(15, 2) NOT NULL,
    id_statut_bon_commande INT NOT NULL REFERENCES statut_bon_commande (id_statut_bon_commande),
    delai_paiement         INT NOT NULL DEFAULT 0,
    date_livraison_prevue  DATE,
    date_emission          TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_modification      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS bon_commande_ligne (
    id_bon_commande_ligne SERIAL PRIMARY KEY,
    id_bon_commande       INT NOT NULL REFERENCES bon_commande (id_bon_commande) ON DELETE CASCADE,
    id_article            INT NOT NULL REFERENCES article (id_article),
    quantite_commandee    INT NOT NULL CHECK (quantite_commandee > 0),
    prix_unitaire         NUMERIC(12, 2) NOT NULL,
    quantite_recue        INT NOT NULL DEFAULT 0 CHECK (quantite_recue >= 0),       -- acceptée, stock utilisable (payable)
    quantite_quarantaine  INT NOT NULL DEFAULT 0 CHECK (quantite_quarantaine >= 0), -- en attente de décision
    quantite_retournee    INT NOT NULL DEFAULT 0 CHECK (quantite_retournee >= 0),   -- renvoyée au fournisseur
    quantite_surplus      INT NOT NULL DEFAULT 0 CHECK (quantite_surplus >= 0)      -- livrée en trop, ni acceptée ni payée
);

CREATE TABLE IF NOT EXISTS bon_reception (
    id_bon_reception   SERIAL PRIMARY KEY,
    numero             VARCHAR(30) UNIQUE,                       -- BR-2026-0001
    id_bon_commande    INT NOT NULL REFERENCES bon_commande (id_bon_commande),
    numero_bl          VARCHAR(60),                              -- bon de livraison du livreur (s'il existe)
    date_reception     DATE NOT NULL,
    id_receptionnaire  INT NOT NULL REFERENCES employe_compte (id_employe),
    ecart_bl           BOOLEAN NOT NULL DEFAULT FALSE,           -- BL différent du BR
    commentaire        TEXT,
    date_creation      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS bon_reception_ligne (
    id_bon_reception_ligne SERIAL PRIMARY KEY,
    id_bon_reception       INT NOT NULL REFERENCES bon_reception (id_bon_reception) ON DELETE CASCADE,
    id_bon_commande_ligne  INT NOT NULL REFERENCES bon_commande_ligne (id_bon_commande_ligne),
    quantite_bl            INT,                                  -- quantité écrite sur le BL (NULL si pas de BL)
    quantite_comptee       INT NOT NULL DEFAULT 0 CHECK (quantite_comptee >= 0),
    quantite_acceptee      INT NOT NULL DEFAULT 0 CHECK (quantite_acceptee >= 0),
    quantite_quarantaine   INT NOT NULL DEFAULT 0 CHECK (quantite_quarantaine >= 0),
    quantite_non_conforme  INT NOT NULL DEFAULT 0 CHECK (quantite_non_conforme >= 0),
    quantite_surplus       INT NOT NULL DEFAULT 0 CHECK (quantite_surplus >= 0),
    commentaire            VARCHAR(255)
);

-- Réclamation d'un fournisseur, déclenchée depuis une ligne de commande
CREATE TABLE IF NOT EXISTS reclamation (
    id_reclamation        SERIAL PRIMARY KEY,
    id_bon_commande_ligne INT NOT NULL REFERENCES bon_commande_ligne (id_bon_commande_ligne),
    cause                 VARCHAR(20) NOT NULL CHECK (cause IN ('MAUVAISE_QUALITE', 'RETARD_LIVRAISON', 'ANOMALIE')),
    description           TEXT NOT NULL,
    quantite_concernee    INT,
    id_statut_reclamation INT NOT NULL REFERENCES statut_reclamation (id_statut_reclamation),
    email_statut          VARCHAR(20),                           -- ENVOYE, NON_CONFIGURE, ECHEC, SANS_ADRESSE
    id_auteur             INT NOT NULL REFERENCES employe_compte (id_employe),
    resolution            TEXT,
    date_creation         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_resolution       TIMESTAMP
);

CREATE TABLE IF NOT EXISTS bon_retour (
    id_bon_retour         SERIAL PRIMARY KEY,
    numero                VARCHAR(30) UNIQUE,                    -- RET-2026-0001
    id_bon_commande_ligne INT NOT NULL REFERENCES bon_commande_ligne (id_bon_commande_ligne),
    quantite              INT NOT NULL CHECK (quantite > 0),
    motif                 VARCHAR(20) NOT NULL CHECK (motif IN ('NON_CONFORME', 'SURPLUS', 'QUARANTAINE_REJET', 'RECLAMATION')),
    id_bon_reception      INT REFERENCES bon_reception (id_bon_reception),
    id_reclamation        INT REFERENCES reclamation (id_reclamation),
    auteur                VARCHAR(150),
    date_creation         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Facture du fournisseur (une par bon de commande)
CREATE TABLE IF NOT EXISTS facture (
    id_facture        SERIAL PRIMARY KEY,
    id_bon_commande   INT NOT NULL UNIQUE REFERENCES bon_commande (id_bon_commande),
    numero_facture    VARCHAR(60) NOT NULL,
    date_facture      DATE NOT NULL,
    montant           NUMERIC(15, 2) NOT NULL CHECK (montant >= 0),
    id_statut_facture INT NOT NULL REFERENCES statut_facture (id_statut_facture),
    resultat_controle TEXT,
    date_saisie       TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    date_paiement     TIMESTAMP
);

-- -----------------------------------------------------------------
-- 6. Triggers date_modification
-- -----------------------------------------------------------------
DROP TRIGGER IF EXISTS trg_article_modif ON article;
CREATE TRIGGER trg_article_modif BEFORE UPDATE ON article
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();
DROP TRIGGER IF EXISTS trg_demande_achat_modif ON demande_achat;
CREATE TRIGGER trg_demande_achat_modif BEFORE UPDATE ON demande_achat
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();
DROP TRIGGER IF EXISTS trg_bon_commande_modif ON bon_commande;
CREATE TRIGGER trg_bon_commande_modif BEFORE UPDATE ON bon_commande
    FOR EACH ROW EXECUTE FUNCTION maj_date_modification();

-- -----------------------------------------------------------------
-- 7. Données de démonstration (département Achats, chef comptable, catalogue, fournisseurs)
-- -----------------------------------------------------------------
INSERT INTO departement (code, libelle)
SELECT 'ACH', 'Achats et Approvisionnement'
WHERE NOT EXISTS (SELECT 1 FROM departement WHERE code = 'ACH');

INSERT INTO service (libelle, id_departement)
SELECT 'Approvisionnement', d.id_departement FROM departement d
WHERE d.code = 'ACH' AND NOT EXISTS (SELECT 1 FROM service s WHERE s.id_departement = d.id_departement);

INSERT INTO poste (libelle, id_departement, id_service, est_manager, est_directeur, est_occupe, est_chef_comptable)
SELECT v.libelle, d.id_departement, s.id_service, v.est_manager, FALSE, TRUE, FALSE
FROM departement d
         JOIN service s ON s.id_departement = d.id_departement AND s.libelle = 'Approvisionnement'
         CROSS JOIN (VALUES ('Responsable achats', TRUE), ('Acheteur', FALSE), ('Magasinier réceptionnaire', FALSE)) AS v (libelle, est_manager)
WHERE d.code = 'ACH' AND NOT EXISTS (SELECT 1 FROM poste p WHERE p.id_departement = d.id_departement);

INSERT INTO poste (libelle, id_departement, id_service, est_manager, est_directeur, est_occupe, est_chef_comptable)
SELECT 'Chef comptable', d.id_departement, s.id_service, FALSE, FALSE, TRUE, TRUE
FROM departement d JOIN service s ON s.id_departement = d.id_departement AND s.libelle = 'Comptabilité'
WHERE d.code = 'FIN' AND NOT EXISTS (SELECT 1 FROM poste WHERE est_chef_comptable);

INSERT INTO employe_compte (nom, prenom, matricule, email, id_poste_actuel, mot_de_passe, date_embauche)
SELECT v.nom, v.prenom, v.matricule, v.email, p.id_poste,
       '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i', v.embauche::date
FROM (VALUES ('Andriamanana', 'Soa', 'ACH001', 'soa.andriamanana@mrtovo.mg', 'Responsable achats', '2019-02-04'),
             ('Rakotoarivelo', 'Tahina', 'ACH002', 'tahina.rakotoarivelo@mrtovo.mg', 'Acheteur', '2021-09-01'),
             ('Randrianasolo', 'Hasina', 'ACH003', 'hasina.randrianasolo@mrtovo.mg', 'Magasinier réceptionnaire', '2022-05-16'),
             ('Razanamahefa', 'Voahirana', 'FIN003', 'voahirana.razanamahefa@mrtovo.mg', 'Chef comptable', '2018-10-01')) AS v (nom, prenom, matricule, email, poste, embauche)
         JOIN poste p ON p.libelle = v.poste
WHERE NOT EXISTS (SELECT 1 FROM employe_compte e WHERE e.matricule = v.matricule);

-- Un poste n'est occupé que par l'employé qui l'occupe (un seul employé par poste de démo)
UPDATE departement d SET id_manager_actuel = e.id_employe
FROM employe_compte e
WHERE d.code = 'ACH' AND e.matricule = 'ACH001' AND d.id_manager_actuel IS NULL;

INSERT INTO article (code, libelle, unite, est_matiere_premiere, quantite_utilisable)
SELECT * FROM (VALUES
    ('MP-FARINE', 'Farine de blé', 'kg', TRUE, 500),
    ('MP-SUCRE', 'Sucre en poudre', 'kg', TRUE, 0),
    ('MP-LEVURE', 'Levure boulangère', 'kg', TRUE, 20),
    ('FOU-PAPIER', 'Ramette de papier A4', 'ramette', FALSE, 40),
    ('FOU-CARTOUCHE', 'Cartouche d''encre', 'unité', FALSE, 0),
    ('INF-PC', 'Ordinateur portable', 'unité', FALSE, 1),
    ('MOB-CHAISE', 'Chaise de bureau', 'unité', FALSE, 0)
) AS v (code, libelle, unite, mp, stock)
WHERE NOT EXISTS (SELECT 1 FROM article);

INSERT INTO fournisseur (nom, email, telephone, adresse)
SELECT * FROM (VALUES
    ('Grands Moulins de Madagascar', 'commercial@gmm.example.mg', '+261 20 22 000 01', 'Antananarivo'),
    ('Agro Distribution', 'ventes@agrodistrib.example.mg', '+261 20 22 000 02', 'Antsirabe'),
    ('Papeterie Centrale', 'contact@papeterie-centrale.example.mg', '+261 20 22 000 03', 'Antananarivo'),
    ('Info Plus', 'devis@infoplus.example.mg', '+261 20 22 000 04', 'Antananarivo'),
    ('Mobilier Pro', 'commande@mobilierpro.example.mg', '+261 20 22 000 05', 'Toamasina')
) AS v (nom, email, telephone, adresse)
WHERE NOT EXISTS (SELECT 1 FROM fournisseur);
-- =================================================================
-- 8. ÉVOLUTION : espace fournisseur, magasinier, correction de demande,
--    score multicritère, confirmation de commande, réponse aux réclamations,
--    avoirs et paiements partiels
-- =================================================================

-- 8.1 Magasinier : seul rôle autorisé à enregistrer une réception (BR / BL)
ALTER TABLE poste ADD COLUMN IF NOT EXISTS est_magasinier BOOLEAN NOT NULL DEFAULT FALSE;
UPDATE poste SET est_magasinier = TRUE WHERE libelle = 'Magasinier réceptionnaire' AND NOT est_magasinier;

-- 8.2 Espace fournisseur : le fournisseur se connecte avec son e-mail et son mot de passe (démo : 1234)
ALTER TABLE fournisseur ADD COLUMN IF NOT EXISTS mot_de_passe VARCHAR(100);
UPDATE fournisseur SET mot_de_passe = '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i'
WHERE mot_de_passe IS NULL AND email IS NOT NULL;

-- 8.3 Nouveaux statuts
INSERT INTO statut_demande_achat (libelle) VALUES ('a corriger') ON CONFLICT (libelle) DO NOTHING;
INSERT INTO statut_facture (libelle) VALUES ('partiellement payee') ON CONFLICT (libelle) DO NOTHING;

-- 8.4 Demande : commentaire de correction et photographie de l'analyse comparative (audit)
ALTER TABLE demande_achat ADD COLUMN IF NOT EXISTS commentaire_correction TEXT;
ALTER TABLE demande_achat ADD COLUMN IF NOT EXISTS analyse_snapshot TEXT;

-- 8.5 Score multicritère : pondérations (somme = 100)
INSERT INTO parametre_achat (cle, valeur, description) VALUES
    ('poids_prix', '50', 'Pondération du prix dans le score multicritère (%)'),
    ('poids_livraison', '30', 'Pondération du délai de livraison dans le score multicritère (%)'),
    ('poids_paiement', '20', 'Pondération du délai de paiement dans le score multicritère (%)')
ON CONFLICT (cle) DO NOTHING;

-- 8.6 Offre déposée par le fournisseur lui-même (canal PORTAIL)
ALTER TABLE offre_fournisseur DROP CONSTRAINT IF EXISTS offre_fournisseur_canal_reponse_check;
ALTER TABLE offre_fournisseur ADD CONSTRAINT offre_fournisseur_canal_reponse_check
    CHECK (canal_reponse IN ('EMAIL', 'PAPIER', 'AUTRE', 'PORTAIL'));
ALTER TABLE offre_fournisseur ADD COLUMN IF NOT EXISTS validite_jours INT CHECK (validite_jours IS NULL OR validite_jours > 0);

-- 8.7 Confirmation du bon de commande par le fournisseur
ALTER TABLE bon_commande ADD COLUMN IF NOT EXISTS confirmation_fournisseur VARCHAR(12) NOT NULL DEFAULT 'EN_ATTENTE';
ALTER TABLE bon_commande DROP CONSTRAINT IF EXISTS bon_commande_confirmation_check;
ALTER TABLE bon_commande ADD CONSTRAINT bon_commande_confirmation_check
    CHECK (confirmation_fournisseur IN ('EN_ATTENTE', 'CONFIRMEE', 'REFUSEE'));
ALTER TABLE bon_commande ADD COLUMN IF NOT EXISTS motif_refus TEXT;
ALTER TABLE bon_commande ADD COLUMN IF NOT EXISTS date_confirmation TIMESTAMP;

-- 8.8 Réclamations : types complémentaires et réponse du fournisseur
ALTER TABLE reclamation ALTER COLUMN cause TYPE VARCHAR(30);
ALTER TABLE reclamation DROP CONSTRAINT IF EXISTS reclamation_cause_check;
ALTER TABLE reclamation ADD CONSTRAINT reclamation_cause_check CHECK (cause IN
    ('MAUVAISE_QUALITE', 'RETARD_LIVRAISON', 'ANOMALIE', 'DETERIORATION', 'NON_CONFORMITE',
     'QUANTITE_MANQUANTE', 'DEFAUT_FONCTIONNEMENT', 'AUTRE'));
ALTER TABLE reclamation ADD COLUMN IF NOT EXISTS reponse_fournisseur TEXT;
ALTER TABLE reclamation ADD COLUMN IF NOT EXISTS solution_fournisseur VARCHAR(20);
ALTER TABLE reclamation DROP CONSTRAINT IF EXISTS reclamation_solution_check;
ALTER TABLE reclamation ADD CONSTRAINT reclamation_solution_check
    CHECK (solution_fournisseur IS NULL OR solution_fournisseur IN ('REMPLACEMENT', 'AVOIR', 'REPARATION', 'REFUS', 'AUTRE'));
ALTER TABLE reclamation ADD COLUMN IF NOT EXISTS date_reponse TIMESTAMP;

-- 8.9 Facture : avoir du fournisseur (déduit du montant dû) et paiements partiels
ALTER TABLE facture ADD COLUMN IF NOT EXISTS numero_avoir VARCHAR(60);
ALTER TABLE facture ADD COLUMN IF NOT EXISTS montant_avoir NUMERIC(15, 2) NOT NULL DEFAULT 0 CHECK (montant_avoir >= 0);

CREATE TABLE IF NOT EXISTS paiement_facture (
    id_paiement_facture SERIAL PRIMARY KEY,
    id_facture          INT NOT NULL REFERENCES facture (id_facture),
    montant             NUMERIC(15, 2) NOT NULL CHECK (montant > 0),
    date_paiement       DATE NOT NULL,
    mode_paiement       VARCHAR(15) NOT NULL CHECK (mode_paiement IN ('VIREMENT', 'CHEQUE', 'ESPECES', 'MOBILE_MONEY', 'AUTRE')),
    reference           VARCHAR(100),
    auteur              VARCHAR(150),
    date_saisie         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
-- Factures déjà payées avant cette évolution : un paiement soldé équivalent
INSERT INTO paiement_facture (id_facture, montant, date_paiement, mode_paiement, reference, auteur)
SELECT f.id_facture, f.montant, COALESCE(f.date_paiement::date, CURRENT_DATE), 'AUTRE', 'Repris avant l''évolution', 'Système'
FROM facture f JOIN statut_facture s ON s.id_statut_facture = f.id_statut_facture
WHERE s.libelle = 'payee' AND NOT EXISTS (SELECT 1 FROM paiement_facture p WHERE p.id_facture = f.id_facture);


-- 8.11 Deux fournisseurs informatiques de plus (3 au total avec Info Plus) pour pouvoir acheter des ordinateurs
INSERT INTO fournisseur (nom, email, telephone, adresse, mot_de_passe)
SELECT v.nom, v.email, v.tel, v.adresse, '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i'
FROM (VALUES
    ('Tech Distribution', 'devis@techdistribution.example.mg', '+261 20 22 000 06', 'Antananarivo'),
    ('Digital Solutions', 'commercial@digitalsolutions.example.mg', '+261 20 22 000 07', 'Antananarivo')
) AS v (nom, email, tel, adresse)
WHERE NOT EXISTS (SELECT 1 FROM fournisseur f WHERE f.nom = v.nom);

-- =================================================================
-- 9. ÉVOLUTION : catégories d'articles et de fournisseurs, offres déposées par les fournisseurs,
--    suivi des demandes de cotation, notifications aux fournisseurs
-- =================================================================

-- 9.1 Catégories d'articles ; chaque fournisseur est associé aux catégories qu'il commercialise
CREATE TABLE IF NOT EXISTS categorie_article (
    id_categorie_article SERIAL PRIMARY KEY,
    libelle              VARCHAR(100) NOT NULL UNIQUE
);
INSERT INTO categorie_article (libelle) VALUES
    ('Informatique'), ('Papeterie et fournitures'), ('Mobilier'), ('Matière première')
ON CONFLICT (libelle) DO NOTHING;

ALTER TABLE article ADD COLUMN IF NOT EXISTS id_categorie_article INT REFERENCES categorie_article (id_categorie_article);
UPDATE article a SET id_categorie_article = c.id_categorie_article
FROM categorie_article c
WHERE a.id_categorie_article IS NULL
  AND c.libelle = CASE
        WHEN a.est_matiere_premiere THEN 'Matière première'
        WHEN a.code LIKE 'INF-%' THEN 'Informatique'
        WHEN a.code LIKE 'MOB-%' THEN 'Mobilier'
        WHEN a.code LIKE 'FOU-%' THEN 'Papeterie et fournitures'
        ELSE NULL END;

CREATE TABLE IF NOT EXISTS fournisseur_categorie (
    id_fournisseur       INT NOT NULL REFERENCES fournisseur (id_fournisseur) ON DELETE CASCADE,
    id_categorie_article INT NOT NULL REFERENCES categorie_article (id_categorie_article),
    PRIMARY KEY (id_fournisseur, id_categorie_article)
);

-- Un troisième fournisseur de matières premières (le minimum est de 3 fournisseurs compatibles)
INSERT INTO fournisseur (nom, email, telephone, adresse, mot_de_passe)
SELECT 'Moulins du Vakinankaratra', 'commercial@moulins-vakina.example.mg', '+261 20 22 000 08', 'Antsirabe',
       '$2a$10$MXtT2ytIiLunRC7.cXWG4eb3XNCy/5WWlA8oLrq8zIHBRvEbFLL/i'
WHERE NOT EXISTS (SELECT 1 FROM fournisseur WHERE nom = 'Moulins du Vakinankaratra');

-- Catégories de la démonstration (seulement pour les fournisseurs encore sans catégorie)
INSERT INTO fournisseur_categorie (id_fournisseur, id_categorie_article)
SELECT f.id_fournisseur, c.id_categorie_article
FROM (VALUES
    ('Grands Moulins de Madagascar', 'Matière première'),
    ('Agro Distribution', 'Matière première'),
    ('Moulins du Vakinankaratra', 'Matière première'),
    ('Papeterie Centrale', 'Papeterie et fournitures'),
    ('Papeterie Centrale', 'Mobilier'),
    ('Info Plus', 'Informatique'),
    ('Info Plus', 'Papeterie et fournitures'),
    ('Tech Distribution', 'Informatique'),
    ('Tech Distribution', 'Papeterie et fournitures'),
    ('Digital Solutions', 'Informatique'),
    ('Digital Solutions', 'Papeterie et fournitures'),
    ('Digital Solutions', 'Mobilier'),
    ('Mobilier Pro', 'Mobilier')
) AS v (fournisseur, categorie)
JOIN fournisseur f ON f.nom = v.fournisseur
JOIN categorie_article c ON c.libelle = v.categorie
WHERE NOT EXISTS (SELECT 1 FROM fournisseur_categorie fc WHERE fc.id_fournisseur = f.id_fournisseur)
ON CONFLICT DO NOTHING;

-- 9.2 Suivi de la demande de cotation : envoyée, consultée par le fournisseur, refusée
ALTER TABLE demande_cotation ADD COLUMN IF NOT EXISTS statut VARCHAR(10) NOT NULL DEFAULT 'ENVOYEE';
ALTER TABLE demande_cotation DROP CONSTRAINT IF EXISTS demande_cotation_statut_check;
ALTER TABLE demande_cotation ADD CONSTRAINT demande_cotation_statut_check CHECK (statut IN ('ENVOYEE', 'REFUSEE'));
ALTER TABLE demande_cotation ADD COLUMN IF NOT EXISTS motif_refus TEXT;
ALTER TABLE demande_cotation ADD COLUMN IF NOT EXISTS date_consultation TIMESTAMP;
ALTER TABLE demande_cotation ADD COLUMN IF NOT EXISTS date_reponse TIMESTAMP;

-- 9.3 Offre déposée par le fournisseur : proforma PDF et quantité disponible par ligne
ALTER TABLE offre_fournisseur ADD COLUMN IF NOT EXISTS proforma_nom VARCHAR(255);
ALTER TABLE offre_fournisseur ADD COLUMN IF NOT EXISTS proforma_pdf BYTEA;
ALTER TABLE offre_fournisseur_ligne ADD COLUMN IF NOT EXISTS quantite_disponible INT CHECK (quantite_disponible IS NULL OR quantite_disponible >= 0);

-- 9.4 Notifications destinées aux fournisseurs
ALTER TABLE notification ADD COLUMN IF NOT EXISTS id_fournisseur INT REFERENCES fournisseur (id_fournisseur);
ALTER TABLE notification DROP CONSTRAINT IF EXISTS notification_check;
ALTER TABLE notification DROP CONSTRAINT IF EXISTS notification_destinataire_check;
ALTER TABLE notification ADD CONSTRAINT notification_destinataire_check
    CHECK (id_compte IS NOT NULL OR id_employe IS NOT NULL OR id_fournisseur IS NOT NULL);

-- =================================================================
-- 10. ÉVOLUTION : facture proforma générée automatiquement (PDF), import manuel facultatif
-- =================================================================
ALTER TABLE offre_fournisseur ADD COLUMN IF NOT EXISTS proforma_importe_nom VARCHAR(255);
ALTER TABLE offre_fournisseur ADD COLUMN IF NOT EXISTS proforma_importe_pdf BYTEA;

-- =================================================================
-- 11. ÉVOLUTION : réclamations transmises dans l'espace fournisseur (e-mail facultatif)
--     statuts ouverte / reponse fournisseur recue / en cours de resolution / resolue + historique des échanges
-- =================================================================
INSERT INTO statut_reclamation (libelle) VALUES ('reponse fournisseur recue'), ('en cours de resolution')
ON CONFLICT (libelle) DO NOTHING;

CREATE TABLE IF NOT EXISTS reclamation_message (
    id_reclamation_message SERIAL PRIMARY KEY,
    id_reclamation         INT NOT NULL REFERENCES reclamation (id_reclamation),
    auteur_type            VARCHAR(12) NOT NULL CHECK (auteur_type IN ('FOURNISSEUR', 'ACHAT')),
    auteur_nom             VARCHAR(200) NOT NULL,
    solution               VARCHAR(20),
    message                TEXT NOT NULL,
    date_message           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_reclamation_message ON reclamation_message (id_reclamation);

-- Réponses déjà données par des fournisseurs : on les reprend dans l'historique (sans doublon) et on aligne le statut
INSERT INTO reclamation_message (id_reclamation, auteur_type, auteur_nom, solution, message, date_message)
SELECT r.id_reclamation, 'FOURNISSEUR', f.nom, r.solution_fournisseur, r.reponse_fournisseur, COALESCE(r.date_reponse, r.date_creation)
FROM reclamation r
JOIN bon_commande_ligne l ON l.id_bon_commande_ligne = r.id_bon_commande_ligne
JOIN bon_commande bc ON bc.id_bon_commande = l.id_bon_commande
JOIN fournisseur f ON f.id_fournisseur = bc.id_fournisseur
WHERE r.reponse_fournisseur IS NOT NULL
  AND NOT EXISTS (SELECT 1 FROM reclamation_message m WHERE m.id_reclamation = r.id_reclamation);

UPDATE reclamation SET id_statut_reclamation = (SELECT id_statut_reclamation FROM statut_reclamation WHERE libelle = 'reponse fournisseur recue')
WHERE reponse_fournisseur IS NOT NULL
  AND id_statut_reclamation = (SELECT id_statut_reclamation FROM statut_reclamation WHERE libelle = 'ouverte');
