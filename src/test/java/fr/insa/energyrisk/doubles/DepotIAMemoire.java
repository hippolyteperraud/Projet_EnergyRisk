package fr.insa.energyrisk.doubles;

import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.CatalogueModelesIA;
import fr.insa.energyrisk.modele.domaine.ia.ConsommationIA;
import fr.insa.energyrisk.modele.domaine.ia.ConsommationModele;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ModeleIA;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.ia.ResultatComparaison;
import fr.insa.energyrisk.modele.domaine.port.DepotIA;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Double en mémoire de DepotIA. */
public class DepotIAMemoire implements DepotIA {

    public final List<EchangeIA> echanges = new ArrayList<>();
    public ResultatBanc dernierExport;
    public ResultatComparaison derniereComparaison;
    /** Deux modèles de test aux tarifs ronds, et gpt-4o-mini à son tarif réel. */
    public CatalogueModelesIA catalogue = new CatalogueModelesIA("01/01/2027", "test", List.of(
            new ModeleIA("gpt-4o-mini", 0.15, 0.60, false, ""),
            new ModeleIA("modele-a", 1.0, 2.0, false, ""),
            new ModeleIA("modele-b", 0.5, 4.0, true, "raisonne")));
    public String versionPrompt = "v-test";
    private final BancEssai banc;

    public DepotIAMemoire(BancEssai banc) {
        this.banc = banc;
    }

    @Override
    public GabaritPrompt chargerPrompt() {
        return new GabaritPrompt(versionPrompt, "Tu es un analyste.");
    }

    @Override
    public BancEssai chargerBanc() {
        return banc;
    }

    @Override
    public long enregistrer(EchangeIA e) {
        long id = echanges.size() + 1;
        echanges.add(new EchangeIA(id, e.date(), e.modele(), e.versionPrompt(), e.versionBanc(), e.questionId(),
                e.question(), e.fiche(), e.reponse(), e.verification(), e.erreur()));
        return id;
    }

    @Override
    public List<EchangeIA> echanges(String versionBanc, String modele) {
        return echanges.stream().filter(e -> Objects.equals(e.versionBanc(), versionBanc) && e.modele().equals(modele)).toList();
    }

    @Override
    public List<EchangeIA> echangesAnalyste(String modele) {
        return echanges.stream().filter(e -> e.versionBanc() == null && e.modele().equals(modele)).toList();
    }

    @Override
    public ConsommationIA consommation() {
        return new ConsommationIA(echanges.size(), echanges.stream().mapToLong(EchangeIA::jetons).sum(), 0);
    }

    @Override
    public List<Path> exporter(ResultatBanc resultat, Path dossier) {
        dernierExport = resultat;
        return List.of(dossier.resolve("scores.csv"));
    }

    @Override
    public CatalogueModelesIA chargerModeles() {
        return catalogue;
    }

    @Override
    public List<String> modelesBanc(String versionBanc) {
        return echanges.stream().filter(e -> Objects.equals(e.versionBanc(), versionBanc)).map(EchangeIA::modele).distinct().toList();
    }

    @Override
    public List<String> modelesUtilises() {
        return echanges.stream().map(EchangeIA::modele).distinct().toList();
    }

    @Override
    public List<ConsommationModele> consommationParModele() {
        return modelesUtilises().stream().map(m -> {
            List<EchangeIA> liste = echanges.stream().filter(e -> e.modele().equals(m)).toList();
            long entree = 0;
            long sortie = 0;
            long sansDetail = 0;
            for (EchangeIA e : liste) {
                if (e.reponse() != null && e.reponse().detaillee()) {
                    entree += e.reponse().jetonsEntree();
                    sortie += e.reponse().jetonsSortie();
                } else {
                    sansDetail += e.jetons();
                }
            }
            return new ConsommationModele(m, liste.size(), liste.stream().mapToLong(EchangeIA::jetons).sum(), entree, sortie, sansDetail);
        }).toList();
    }

    @Override
    public List<Path> exporterComparaison(ResultatComparaison resultat, Path dossier) {
        derniereComparaison = resultat;
        return List.of(dossier.resolve("comparaison_modeles.csv"));
    }
}
