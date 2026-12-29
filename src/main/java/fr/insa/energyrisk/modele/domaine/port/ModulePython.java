package fr.insa.energyrisk.modele.domaine.port;

import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;

/** Traitements par lots confiés au module Python. */
public interface ModulePython {

    ResumeMiseAJour mettreAJour();
}
