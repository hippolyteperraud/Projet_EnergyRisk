-- EnergyRisk : schéma de la base data/energyrisk.db (document 3, « Instruments et base de données »).
-- Appliqué au démarrage par Java (BaseSQLite) et par Python (energyrisk.base) : uniquement des
-- CREATE ... IF NOT EXISTS, donc sans effet sur une base déjà créée.
-- Dates au format ISO (AAAA-MM-JJ, ou AAAA-MM-JJTHH:MM:SS pour les horodatages).
-- Python écrit les cinq premières tables, Java les autres.

-- Catalogue des 17 séries ; donne aussi le catalogue des instruments à Java.
CREATE TABLE IF NOT EXISTS serie (
    code          TEXT PRIMARY KEY,
    libelle       TEXT NOT NULL,
    source        TEXT NOT NULL CHECK (source IN ('FRED', 'EIA')),
    identifiant   TEXT NOT NULL,
    unite         TEXT NOT NULL,
    role          TEXT NOT NULL CHECK (role IN ('produit', 'valorisation', 'contrat')),
    taille        REAL,
    valorisation  TEXT REFERENCES serie (code),
    famille       TEXT
);

-- Prix contrôlés, bruts.
CREATE TABLE IF NOT EXISTS prix (
    code    TEXT NOT NULL REFERENCES serie (code),
    date    TEXT NOT NULL,
    valeur  REAL NOT NULL,
    PRIMARY KEY (code, date)
);

-- Cours des contrats après la fin de l'EIA : Yahoo Finance, source non officielle, séparée des prix officiels.
CREATE TABLE IF NOT EXISTS prix_yahoo (
    code    TEXT NOT NULL REFERENCES serie (code),
    date    TEXT NOT NULL,
    valeur  REAL NOT NULL,
    PRIMARY KEY (code, date)
);

-- Variations calculées par le pipeline ; echeance = 1 le lendemain d'une échéance.
CREATE TABLE IF NOT EXISTS variation (
    code       TEXT NOT NULL,
    date       TEXT NOT NULL,
    frequence  TEXT NOT NULL CHECK (frequence IN ('QUOTIDIENNE', 'HEBDOMADAIRE')),
    valeur     REAL NOT NULL,
    echeance   INTEGER NOT NULL DEFAULT 0 CHECK (echeance IN (0, 1)),
    PRIMARY KEY (code, date, frequence)
);

-- Une ligne par série et par exécution du pipeline.
CREATE TABLE IF NOT EXISTS journal (
    id        INTEGER PRIMARY KEY AUTOINCREMENT,
    debut     TEXT NOT NULL,
    fin       TEXT,
    source    TEXT NOT NULL,
    code      TEXT,
    ajoutees  INTEGER NOT NULL DEFAULT 0,
    ecartees  INTEGER NOT NULL DEFAULT 0,
    statut    TEXT NOT NULL,
    message   TEXT
);

-- Positions physiques et de couverture ; quantité signée.
CREATE TABLE IF NOT EXISTS position (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    type        TEXT NOT NULL CHECK (type IN ('PHYSIQUE', 'COUVERTURE')),
    instrument  TEXT NOT NULL,
    quantite    REAL NOT NULL
);

CREATE TABLE IF NOT EXISTS parametre (
    cle     TEXT PRIMARY KEY,
    valeur  TEXT NOT NULL
);

-- Tout échange avec l'IA, y compris en erreur ; version_banc vide hors banc d'essai.
-- mode et appels_outils ne servent plus qu'aux échanges conservés de l'ancien banc, à outils.
CREATE TABLE IF NOT EXISTS echange_ia (
    id              INTEGER PRIMARY KEY AUTOINCREMENT,
    date            TEXT NOT NULL,
    mode            TEXT NOT NULL,
    modele          TEXT NOT NULL,
    version_prompt  TEXT NOT NULL,
    version_banc    TEXT,
    question_id     TEXT,
    question        TEXT NOT NULL,
    fiche           TEXT NOT NULL,
    reponse_brute   TEXT,
    appels_outils   TEXT,
    jetons          INTEGER,
    duree_ms        INTEGER,
    erreur          TEXT
);

-- Une ligne par réponse de l'IA : son nombre, la bonne réponse et le verdict.
CREATE TABLE IF NOT EXISTS verification (
    echange_id  INTEGER NOT NULL REFERENCES echange_ia (id),
    chiffre     TEXT NOT NULL,
    type        TEXT NOT NULL,
    valeur_ia   REAL,
    valeur_ref  REAL,
    ecart       REAL,
    statut      TEXT NOT NULL,
    PRIMARY KEY (echange_id, chiffre)
);
