package fr.insa.energyrisk.infra;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.EtatSerie;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.marche.ProduitPhysique;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Lit les tables serie, prix et variation, écrites par le pipeline Python. */
public class DepotMarcheSQLite implements DepotMarche {

    private final BaseSQLite base;

    public DepotMarcheSQLite(BaseSQLite base) {
        this.base = base;
    }

    @Override
    public CatalogueInstruments catalogue() {
        try (Connection connexion = base.connexion()) {
            return lireCatalogue(connexion);
        } catch (SQLException e) {
            throw new ExceptionTechnique("Lecture du catalogue impossible", e);
        }
    }

    /**
     * Catalogue lu dans la table serie : produits (rôles produit et valorisation) et contrats
     * (rôle contrat, code = famille ; le contrat 2, qui sert aux échéances, n'est pas un instrument).
     */
    static CatalogueInstruments lireCatalogue(Connection connexion) throws SQLException {
        Map<String, ProduitPhysique> produits = new LinkedHashMap<>();
        Map<String, String> familleDuProduit = new HashMap<>();
        List<String[]> lignesContrats = new ArrayList<>();
        try (PreparedStatement requete = connexion.prepareStatement(
                "SELECT code, libelle, unite, identifiant, role, taille, valorisation, famille FROM serie ORDER BY rowid");
             ResultSet r = requete.executeQuery()) {
            while (r.next()) {
                String code = r.getString("code");
                String role = r.getString("role");
                if (role.equals("contrat")) {
                    if (code.equals(r.getString("famille"))) {
                        lignesContrats.add(new String[] {code, r.getString("libelle"), r.getString("unite"),
                                r.getString("taille"), r.getString("valorisation")});
                    }
                } else {
                    produits.put(code, new ProduitPhysique(code, r.getString("libelle"), r.getString("unite"),
                            r.getString("identifiant"), role.equals("produit")));
                    if (r.getString("famille") != null) {
                        familleDuProduit.put(code, r.getString("famille"));
                    }
                }
            }
        }
        Map<String, ContratATerme> contrats = new LinkedHashMap<>();
        for (String[] l : lignesContrats) {
            ProduitPhysique valorisation = produits.get(l[4]);
            if (valorisation == null) {
                throw new ExceptionTechnique("Contrat " + l[0] + " sans produit de valorisation en base", null);
            }
            contrats.put(l[0], new ContratATerme(l[0], l[1], l[2], Double.parseDouble(l[3]), valorisation));
        }
        Map<ProduitPhysique, ContratATerme> familles = new HashMap<>();
        familleDuProduit.forEach((produit, contrat) -> {
            if (contrats.containsKey(contrat)) {
                familles.put(produits.get(produit), contrats.get(contrat));
            }
        });
        return new CatalogueInstruments(new ArrayList<>(produits.values()), new ArrayList<>(contrats.values()),
                familles);
    }

    @Override
    public PrixCourants prixCourants() {
        try (Connection connexion = base.connexion()) {
            CatalogueInstruments catalogue = lireCatalogue(connexion);
            Map<String, Double> prix = new HashMap<>();
            Map<String, LocalDate> dates = new HashMap<>();
            // Dernier prix positif de chaque série (le prix négatif du WTI d'avril 2020 n'est pas un cours courant)
            try (PreparedStatement requete = connexion.prepareStatement(
                    "SELECT p.code, p.date, p.valeur FROM prix p JOIN "
                            + "(SELECT code, MAX(date) AS date FROM prix WHERE valeur > 0 GROUP BY code) d "
                            + "ON p.code = d.code AND p.date = d.date");
                 ResultSet r = requete.executeQuery()) {
                while (r.next()) {
                    prix.put(r.getString(1), r.getDouble(3));
                    dates.put(r.getString(1), LocalDate.parse(r.getString(2)));
                }
            }
            Map<Instrument, Double> prixInstruments = new HashMap<>();
            Map<Instrument, LocalDate> datesInstruments = new HashMap<>();
            for (ProduitPhysique produit : catalogue.produits()) {
                ajouter(produit, produit.getCode(), prix, dates, prixInstruments, datesInstruments);
            }
            for (ContratATerme contrat : catalogue.contrats()) {
                ajouter(contrat, contrat.getValorisation().getCode(), prix, dates, prixInstruments, datesInstruments);
            }
            return new PrixCourants(prixInstruments, datesInstruments);
        } catch (SQLException e) {
            throw new ExceptionTechnique("Lecture des prix impossible", e);
        }
    }

    private static void ajouter(Instrument instrument, String serie, Map<String, Double> prix,
                                Map<String, LocalDate> dates, Map<Instrument, Double> prixInstruments,
                                Map<Instrument, LocalDate> datesInstruments) {
        if (prix.containsKey(serie)) {
            prixInstruments.put(instrument, prix.get(serie));
            datesInstruments.put(instrument, dates.get(serie));
        }
    }

    @Override
    public MatriceVariations variations(List<Instrument> instruments, Frequence frequence, int nombre) {
        MatriceVariations toutes = variations(instruments, frequence, LocalDate.MIN, LocalDate.MAX);
        int debut = Math.max(0, toutes.nombreObservations() - nombre);
        List<LocalDate> dates = toutes.dates().subList(debut, toutes.nombreObservations());
        double[][] colonnes = instruments.stream().map(toutes::colonne).toArray(double[][]::new);
        double[][] valeurs = new double[dates.size()][instruments.size()];
        for (int t = 0; t < dates.size(); t++) {
            for (int j = 0; j < instruments.size(); j++) {
                valeurs[t][j] = colonnes[j][debut + t];
            }
        }
        return new MatriceVariations(dates, instruments, valeurs, frequence);
    }

    @Override
    public MatriceVariations variations(List<Instrument> instruments, Frequence frequence,
                                        LocalDate debut, LocalDate fin) {
        if (instruments.isEmpty()) {
            return new MatriceVariations(List.of(), List.of(), new double[0][], frequence);
        }
        String marques = String.join(",", Collections.nCopies(instruments.size(), "?"));
        String sql = "SELECT date, code, valeur FROM variation WHERE frequence = ? AND date >= ? AND date <= ? "
                + "AND code IN (" + marques + ") ORDER BY date";
        TreeMap<LocalDate, double[]> parDate = new TreeMap<>();
        TreeMap<LocalDate, Integer> presents = new TreeMap<>();
        Map<String, Integer> colonne = new HashMap<>();
        for (int j = 0; j < instruments.size(); j++) {
            colonne.put(instruments.get(j).getCode(), j);
        }
        try (Connection connexion = base.connexion(); PreparedStatement requete = connexion.prepareStatement(sql)) {
            requete.setString(1, frequence.name());
            requete.setString(2, borne(debut, "0000-01-01"));
            requete.setString(3, borne(fin, "9999-12-31"));
            for (int j = 0; j < instruments.size(); j++) {
                requete.setString(4 + j, instruments.get(j).getCode());
            }
            try (ResultSet r = requete.executeQuery()) {
                while (r.next()) {
                    LocalDate date = LocalDate.parse(r.getString(1));
                    parDate.computeIfAbsent(date, d -> new double[instruments.size()])[colonne.get(r.getString(2))]
                            = r.getDouble(3);
                    presents.merge(date, 1, Integer::sum);
                }
            }
        } catch (SQLException e) {
            throw new ExceptionTechnique("Lecture des variations impossible", e);
        }
        List<LocalDate> dates = new ArrayList<>();
        List<double[]> lignes = new ArrayList<>();
        parDate.forEach((date, ligne) -> {
            if (presents.get(date) == instruments.size()) {
                dates.add(date);
                lignes.add(ligne);
            }
        });
        return new MatriceVariations(dates, instruments, lignes.toArray(new double[0][]), frequence);
    }

    private static String borne(LocalDate date, String parDefaut) {
        return date.equals(LocalDate.MIN) || date.equals(LocalDate.MAX) ? parDefaut : date.toString();
    }

    @Override
    public List<EtatSerie> etatSeries() {
        // Les séries du catalogue, puis les prolongements des contrats par Yahoo, source non officielle
        String sql = "SELECT s.code, s.source, MAX(p.date), COUNT(p.date), s.rowid FROM serie s "
                + "LEFT JOIN prix p ON p.code = s.code GROUP BY s.code "
                + "UNION ALL SELECT y.code || ' (Yahoo)', 'Yahoo', MAX(y.date), COUNT(*), 1000000 FROM prix_yahoo y "
                + "GROUP BY y.code ORDER BY 5, 1";
        List<EtatSerie> etats = new ArrayList<>();
        try (Connection connexion = base.connexion(); PreparedStatement requete = connexion.prepareStatement(sql);
             ResultSet r = requete.executeQuery()) {
            while (r.next()) {
                String dernier = r.getString(3);
                etats.add(new EtatSerie(r.getString(1), r.getString(2),
                        dernier == null ? null : LocalDate.parse(dernier), r.getInt(4)));
            }
        } catch (SQLException e) {
            throw new ExceptionTechnique("Lecture de l'état des séries impossible", e);
        }
        return etats;
    }
}
