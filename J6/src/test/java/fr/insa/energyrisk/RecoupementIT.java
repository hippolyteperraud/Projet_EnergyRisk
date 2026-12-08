package fr.insa.energyrisk;

import static fr.insa.energyrisk.doubles.Marche.CL;
import static fr.insa.energyrisk.doubles.Marche.DIESEL_NY;
import static fr.insa.energyrisk.doubles.Marche.HO;
import static fr.insa.energyrisk.doubles.Marche.KEROSENE;
import static fr.insa.energyrisk.doubles.Marche.WTI;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import fr.insa.energyrisk.doubles.Synthetique;
import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.couverture.VarianceMinimale;
import fr.insa.energyrisk.modele.domaine.marche.Covariance;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.portefeuille.Expositions;
import fr.insa.energyrisk.modele.domaine.risque.MethodeHistorique;
import fr.insa.energyrisk.modele.domaine.risque.MethodeParametrique;
import fr.insa.energyrisk.modele.domaine.risque.ParametresRisque;
import fr.insa.energyrisk.modele.domaine.risque.ResultatRisque;
import java.io.File;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;

/**
 * Recoupement Java -- NumPy (D14, ENF-04) : sur le même jeu d'entrée, covariance, VaR, CVaR,
 * contributions et couverture de variance minimale égales à 1e-9 près (en relatif).
 */
class RecoupementIT {

    static final double TOLERANCE = 1e-9;
    static final List<Instrument> PRODUITS = List.of(WTI, KEROSENE, DIESEL_NY);
    static final List<Instrument> CONTRATS = List.of(CL, HO);

    @TempDir
    Path dossier;

    @ParameterizedTest
    @CsvSource({"0.99, 1, 1", "0.95, 5, 2", "0.99, 10, 3"})
    void memesResultatsEnJavaEtEnNumpy(double confiance, int horizon, long graine) throws Exception {
        assumeTrue(pythonDisponible(), "interpréteur Python introuvable");
        MatriceVariations m = Synthetique.variations(Frequence.QUOTIDIENNE, 750, graine);
        Map<Instrument, Double> valeurs = new LinkedHashMap<>();
        valeurs.put(WTI, 4_000_000.0);
        valeurs.put(KEROSENE, 2_500_000.0);
        valeurs.put(DIESEL_NY, -800_000.0);
        valeurs.put(CL, -3_000_000.0);
        valeurs.put(HO, -1_000_000.0);
        Expositions x = new Expositions(valeurs);
        ParametresRisque p = new ParametresRisque(confiance, horizon, 750);

        Covariance cov = m.covariance();
        ResultatRisque historique = new MethodeHistorique().calculer(x, m, p);
        ResultatRisque parametrique = new MethodeParametrique().calculer(x, m, p);
        Expositions physique = new Expositions(Map.of(WTI, 4_000_000.0, KEROSENE, 2_500_000.0, DIESEL_NY, -800_000.0));
        Expositions g = new VarianceMinimale().expositionsCibles(physique, List.of(CL, HO), cov);

        JsonNode numpy = numpy(m, x, confiance, horizon);

        for (int i = 0; i < m.instruments().size(); i++) {
            for (int j = 0; j < m.instruments().size(); j++) {
                proche(cov.bloc(List.of(m.instruments().get(i)), List.of(m.instruments().get(j))).getEntry(0, 0),
                        numpy.path("covariance").get(i).get(j).asDouble(), "covariance");
            }
        }
        comparer(historique, numpy.path("historique"));
        comparer(parametrique, numpy.path("parametrique"));
        proche(g.valeur(CL), numpy.path("variance_minimale").get(0).asDouble(), "G* CL");
        proche(g.valeur(HO), numpy.path("variance_minimale").get(1).asDouble(), "G* HO");
    }

    private static void comparer(ResultatRisque java, JsonNode numpy) {
        proche(java.var(), numpy.path("var").asDouble(), java.methode() + " VaR");
        proche(java.cvar(), numpy.path("cvar").asDouble(), java.methode() + " CVaR");
        for (int m = 0; m < java.contributions().size(); m++) {
            proche(java.contributions().get(m).valeur(), numpy.path("contributions").get(m).asDouble(),
                    java.methode() + " contribution " + java.contributions().get(m).instrument());
        }
    }

    private static void proche(double java, double numpy, String quoi) {
        assertEquals(numpy, java, TOLERANCE * Math.max(1.0, Math.abs(numpy)), quoi);
    }

    private JsonNode numpy(MatriceVariations m, Expositions x, double confiance, int horizon) throws Exception {
        List<double[]> lignes = new ArrayList<>();
        double[][] colonnes = m.instruments().stream().map(m::colonne).toArray(double[][]::new);
        for (int t = 0; t < m.nombreObservations(); t++) {
            double[] ligne = new double[colonnes.length];
            for (int j = 0; j < colonnes.length; j++) {
                ligne[j] = colonnes[j][t];
            }
            lignes.add(ligne);
        }
        Map<String, Object> entree = new LinkedHashMap<>();
        entree.put("variations", lignes);
        entree.put("expositions", x.vecteur(m.instruments()));
        entree.put("confiance", confiance);
        entree.put("horizon", horizon);
        entree.put("produits", List.of(0, 1, 2));
        entree.put("contrats", List.of(3, 4));
        ObjectMapper json = new ObjectMapper();
        Path fichier = dossier.resolve("entree.json");
        json.writeValue(fichier.toFile(), entree);

        Process processus = new ProcessBuilder(INTERPRETEUR, "-m", "energyrisk", "recoupement", "--entree",
                fichier.toAbsolutePath().toString())
                .directory(new File("python"))
                .redirectErrorStream(true)
                .start();
        String sortie = new String(processus.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        processus.waitFor(60, TimeUnit.SECONDS);
        assertEquals(0, processus.exitValue(), sortie);
        JsonNode resume = json.readTree(sortie);
        assertEquals(true, resume.path("ok").asBoolean(), sortie);
        Files.deleteIfExists(fichier);
        return resume.path("resultats");
    }

    static final String INTERPRETEUR = System.getProperty("energyrisk.python", "python");

    static boolean pythonDisponible() {
        try {
            return new ProcessBuilder(INTERPRETEUR, "--version").start().waitFor() == 0;
        } catch (Exception e) {
            return false;
        }
    }
}
