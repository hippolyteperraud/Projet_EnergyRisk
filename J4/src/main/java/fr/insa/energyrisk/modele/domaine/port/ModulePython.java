package fr.insa.energyrisk.modele.domaine.port;

import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;

/** Traitements par lots confiés au module Python (document 3, D1 et D5). */
public interface ModulePython {

    ResumeMiseAJour mettreAJour();
}
