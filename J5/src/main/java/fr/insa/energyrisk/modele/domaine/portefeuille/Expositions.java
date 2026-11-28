package fr.insa.energyrisk.modele.domaine.portefeuille;

import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Exposition en dollars par instrument (vecteur x des formules du document 3). */
public class Expositions {

    private final LinkedHashMap<Instrument, Double> valeurs;

    public Expositions(Map<Instrument, Double> valeurs) {
        this.valeurs = new LinkedHashMap<>(valeurs);
    }

    public List<Instrument> instruments() {
        return List.copyOf(valeurs.keySet());
    }

    /** Zéro pour un instrument sans exposition. */
    public double valeur(Instrument instrument) {
        return valeurs.getOrDefault(instrument, 0.0);
    }

    public double[] vecteur(List<Instrument> ordre) {
        return ordre.stream().mapToDouble(this::valeur).toArray();
    }

    public double total() {
        return valeurs.values().stream().mapToDouble(Double::doubleValue).sum();
    }

    public Expositions plus(Expositions autres) {
        LinkedHashMap<Instrument, Double> somme = new LinkedHashMap<>(valeurs);
        autres.valeurs.forEach((instrument, valeur) -> somme.merge(instrument, valeur, Double::sum));
        return new Expositions(somme);
    }
}
