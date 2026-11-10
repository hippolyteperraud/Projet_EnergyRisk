package fr.insa.energyrisk.modele.domaine.port;

import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;

/** Positions de l'utilisateur, conservées d'une session à l'autre (EF-P3). */
public interface DepotPortefeuille {

    Portefeuille charger();

    /** Enregistre une nouvelle position et la renvoie avec l'identifiant attribué. */
    Position ajouter(Instrument instrument, double quantite);

    void modifier(long id, double quantite);

    void supprimer(long id);
}
