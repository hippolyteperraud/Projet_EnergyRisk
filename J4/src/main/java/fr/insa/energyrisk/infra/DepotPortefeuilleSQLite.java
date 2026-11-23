package fr.insa.energyrisk.infra;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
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
import java.util.List;

/**
 * Table position ; les instruments des positions sont lus dans le catalogue (table serie). Les paramètres
 * restent en mémoire, le temps de la session : leur conservation (EF-U4) arrive au jalon J6.
 */
public class DepotPortefeuilleSQLite implements DepotPortefeuille {

    private final BaseSQLite base;
    private volatile Parametres parametres = Parametres.parDefaut();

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
        return parametres;
    }

    @Override
    public void enregistrerParametres(Parametres nouveaux) {
        parametres = nouveaux;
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
}
