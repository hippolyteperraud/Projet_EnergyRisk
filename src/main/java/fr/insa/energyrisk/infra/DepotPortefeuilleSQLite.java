package fr.insa.energyrisk.infra;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.port.DepotPortefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;

/** Tables position et parametre ; les instruments des positions sont lus dans le catalogue (table serie). */
public class DepotPortefeuilleSQLite implements DepotPortefeuille {

    private final BaseSQLite base;

    public DepotPortefeuilleSQLite(BaseSQLite base) {
        this.base = base;
    }

    @Override
    public Portefeuille charger() {
        try (Connection connexion = base.connexion()) {
            CatalogueInstruments catalogue = DepotMarcheSQLite.lireCatalogue(connexion);
            List<Position> positions = new ArrayList<>();
            try (PreparedStatement requete = connexion.prepareStatement(
                    "SELECT id, instrument, quantite FROM position ORDER BY type DESC, id");
                 ResultSet r = requete.executeQuery()) {
                while (r.next()) {
                    positions.add(new Position(r.getLong(1), catalogue.trouver(r.getString(2)), r.getDouble(3)));
                }
            }
            return new Portefeuille(positions);
        } catch (SQLException e) {
            throw new ExceptionTechnique("Lecture des positions impossible", e);
        }
    }

    @Override
    public Position ajouter(Instrument instrument, double quantite) {
        Position aEnregistrer = new Position(0, instrument, quantite);   // valide avant d'écrire
        try (Connection connexion = base.connexion()) {
            return new Position(inserer(connexion, aEnregistrer), instrument, quantite);
        } catch (SQLException e) {
            throw new ExceptionTechnique("Enregistrement de la position impossible", e);
        }
    }

    @Override
    public void modifier(long id, double quantite) {
        executerSurPosition("UPDATE position SET quantite = ? WHERE id = ?", id, quantite);
    }

    @Override
    public void supprimer(long id) {
        executerSurPosition("DELETE FROM position WHERE id = ?", id, null);
    }

    @Override
    public Parametres chargerParametres() {
        Map<String, String> valeurs = new HashMap<>();
        try (Connection connexion = base.connexion(); Statement requete = connexion.createStatement();
             ResultSet r = requete.executeQuery("SELECT cle, valeur FROM parametre")) {
            while (r.next()) {
                valeurs.put(r.getString(1), r.getString(2));
            }
        } catch (SQLException e) {
            throw new ExceptionTechnique("Lecture des paramètres impossible", e);
        }
        Parametres d = Parametres.parDefaut();
        return new Parametres(
                lire(valeurs, "confiance", Double::parseDouble, d.confiance()),
                lire(valeurs, "horizonJours", Integer::parseInt, d.horizonJours()),
                lire(valeurs, "fenetreRisqueJours", Integer::parseInt, d.fenetreRisqueJours()),
                lire(valeurs, "frequenceCouverture", Frequence::valueOf, d.frequenceCouverture()),
                lire(valeurs, "fenetreCouvertureSemaines", Integer::parseInt, d.fenetreCouvertureSemaines()),
                lire(valeurs, "modeleIA", Function.identity(), d.modeleIA()),
                lire(valeurs, "tarifMillionJetons", Double::parseDouble, d.tarifMillionJetons()),
                lire(valeurs, "budgetJetons", Integer::parseInt, d.budgetJetons()));
    }

    @Override
    public void enregistrerParametres(Parametres p) {
        Map<String, Object> valeurs = new LinkedHashMap<>();
        valeurs.put("confiance", p.confiance());
        valeurs.put("horizonJours", p.horizonJours());
        valeurs.put("fenetreRisqueJours", p.fenetreRisqueJours());
        valeurs.put("frequenceCouverture", p.frequenceCouverture().name());
        valeurs.put("fenetreCouvertureSemaines", p.fenetreCouvertureSemaines());
        valeurs.put("modeleIA", p.modeleIA());
        valeurs.put("tarifMillionJetons", p.tarifMillionJetons());
        valeurs.put("budgetJetons", p.budgetJetons());
        try (Connection connexion = base.connexion()) {
            connexion.setAutoCommit(false);
            try (PreparedStatement requete = connexion.prepareStatement(
                    "INSERT INTO parametre (cle, valeur) VALUES (?, ?) "
                            + "ON CONFLICT (cle) DO UPDATE SET valeur = excluded.valeur")) {
                for (Map.Entry<String, Object> entree : valeurs.entrySet()) {
                    requete.setString(1, entree.getKey());
                    requete.setString(2, String.valueOf(entree.getValue()));
                    requete.addBatch();
                }
                requete.executeBatch();
                connexion.commit();
            } catch (SQLException e) {
                connexion.rollback();
                throw e;
            }
        } catch (SQLException e) {
            throw new ExceptionTechnique("Enregistrement des paramètres impossible", e);
        }
    }

    private static long inserer(Connection connexion, Position position) throws SQLException {
        try (PreparedStatement requete = connexion.prepareStatement(
                "INSERT INTO position (type, instrument, quantite) VALUES (?, ?, ?)",
                Statement.RETURN_GENERATED_KEYS)) {
            requete.setString(1, position.estCouverture() ? "COUVERTURE" : "PHYSIQUE");
            requete.setString(2, position.getInstrument().getCode());
            requete.setDouble(3, position.getQuantite());
            requete.executeUpdate();
            try (ResultSet cle = requete.getGeneratedKeys()) {
                cle.next();
                return cle.getLong(1);
            }
        }
    }

    private void executerSurPosition(String sql, long id, Double quantite) {
        int lignes;
        try (Connection connexion = base.connexion(); PreparedStatement requete = connexion.prepareStatement(sql)) {
            int i = 1;
            if (quantite != null) {
                requete.setDouble(i++, quantite);
            }
            requete.setLong(i, id);
            lignes = requete.executeUpdate();
        } catch (SQLException e) {
            throw new ExceptionTechnique("Écriture de la position " + id + " impossible", e);
        }
        if (lignes == 0) {
            throw new ExceptionMetier("POSITION_INCONNUE", "Cette position n'existe plus.");
        }
    }

    /** Valeur enregistrée, ou valeur par défaut si elle manque ou est illisible. */
    private static <T> T lire(Map<String, String> valeurs, String cle, Function<String, T> conversion, T parDefaut) {
        String texte = valeurs.get(cle);
        if (texte == null) {
            return parDefaut;
        }
        try {
            return conversion.apply(texte);
        } catch (RuntimeException illisible) {
            return parDefaut;
        }
    }
}
