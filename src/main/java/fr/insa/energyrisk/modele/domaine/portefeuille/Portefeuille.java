package fr.insa.energyrisk.modele.domaine.portefeuille;

import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Positions physiques et de couverture du négociant. */
public class Portefeuille {

    private final List<Position> positions;

    public Portefeuille(List<Position> positions) {
        this.positions = List.copyOf(positions);
    }

    public List<Position> positions() {
        return positions;
    }

    public List<Position> physiques() {
        return positions.stream().filter(position -> !position.estCouverture()).toList();
    }

    public List<Position> couvertures() {
        return positions.stream().filter(Position::estCouverture).toList();
    }

    public List<Instrument> instruments() {
        return positions.stream().map(Position::getInstrument).distinct().toList();
    }

    public Expositions expositionsPhysiques(PrixCourants prix) {
        return expositions(physiques(), prix);
    }

    public Expositions expositionsCouverture(PrixCourants prix) {
        return expositions(couvertures(), prix);
    }

    /** Même portefeuille physique, avec une autre couverture (simulation avant application). */
    public Portefeuille avecCouverture(List<Position> couverture) {
        List<Position> nouvelles = new ArrayList<>(physiques());
        nouvelles.addAll(couverture);
        return new Portefeuille(nouvelles);
    }

    private static Expositions expositions(List<Position> positions, PrixCourants prix) {
        Map<Instrument, Double> valeurs = new LinkedHashMap<>();
        for (Position position : positions) {
            valeurs.merge(position.getInstrument(), position.exposition(prix), Double::sum);
        }
        return new Expositions(valeurs);
    }
}
