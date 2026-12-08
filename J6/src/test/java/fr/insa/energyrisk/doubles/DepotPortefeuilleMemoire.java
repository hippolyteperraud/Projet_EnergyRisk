package fr.insa.energyrisk.doubles;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.commun.Parametres;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.port.DepotPortefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.util.ArrayList;
import java.util.List;

/** Double en mémoire de DepotPortefeuille, avec les mêmes règles que l'adaptateur SQLite. */
public class DepotPortefeuilleMemoire implements DepotPortefeuille {

    private final List<Position> positions = new ArrayList<>();
    private Parametres parametres = Parametres.parDefaut();
    private long prochainId = 1;

    @Override
    public Portefeuille charger() {
        List<Position> triees = new ArrayList<>(positions.stream().filter(p -> !p.estCouverture()).toList());
        triees.addAll(positions.stream().filter(Position::estCouverture).toList());
        return new Portefeuille(triees);
    }

    @Override
    public Position ajouter(Instrument instrument, double quantite) {
        Position position = new Position(prochainId++, instrument, quantite);
        positions.add(position);
        return position;
    }

    @Override
    public void modifier(long id, double quantite) {
        int i = indice(id);
        positions.set(i, new Position(id, positions.get(i).getInstrument(), quantite));
    }

    @Override
    public void supprimer(long id) {
        positions.remove(indice(id));
    }

    @Override
    public Parametres chargerParametres() {
        return parametres;
    }

    @Override
    public void enregistrerParametres(Parametres nouveaux) {
        parametres = nouveaux;
    }

    private int indice(long id) {
        for (int i = 0; i < positions.size(); i++) {
            if (positions.get(i).getId() == id) {
                return i;
            }
        }
        throw new ExceptionMetier("POSITION_INCONNUE", "Cette position n'existe plus.");
    }
}
