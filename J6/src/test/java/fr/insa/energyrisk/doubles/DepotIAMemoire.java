package fr.insa.energyrisk.doubles;

import fr.insa.energyrisk.modele.domaine.ia.BancEssai;
import fr.insa.energyrisk.modele.domaine.ia.EchangeIA;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ResultatBanc;
import fr.insa.energyrisk.modele.domaine.port.DepotIA;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

/** Double en mémoire de DepotIA. */
public class DepotIAMemoire implements DepotIA {

    public final List<EchangeIA> echanges = new ArrayList<>();
    public ResultatBanc dernierExport;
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
    public List<Path> exporter(ResultatBanc resultat, Path dossier) {
        dernierExport = resultat;
        return List.of(dossier.resolve("scores.csv"));
    }
}
