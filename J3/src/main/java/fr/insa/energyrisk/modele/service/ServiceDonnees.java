package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.marche.EtatSerie;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import fr.insa.energyrisk.modele.domaine.port.ModulePython;
import java.util.List;

/** UC1 : mise à jour des prix par le pipeline Python, date des dernières données. */
public class ServiceDonnees {

    private final DepotMarche marche;
    private final ModulePython python;

    public ServiceDonnees(DepotMarche marche, ModulePython python) {
        this.marche = marche;
        this.python = python;
    }

    /** Lance le pipeline ; une erreur métier (clé absente, réseau…) devient une ExceptionMetier. */
    public ResumeMiseAJour mettreAJour() {
        ResumeMiseAJour resume = python.mettreAJour();
        if (!resume.ok()) {
            throw new ExceptionMetier("MISE_A_JOUR", "Mise à jour impossible : " + resume.erreur());
        }
        return resume;
    }

    public List<EtatSerie> etatSeries() {
        return marche.etatSeries();
    }
}
