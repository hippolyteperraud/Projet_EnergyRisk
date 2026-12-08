package fr.insa.energyrisk.modele.domaine.marche;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import java.time.LocalDate;
import java.util.Map;

/** Dernier prix de chaque instrument ; celui d'un contrat est le spot de son produit de valorisation. */
public class PrixCourants {

    private final Map<Instrument, Double> prix;
    private final Map<Instrument, LocalDate> dates;

    public PrixCourants(Map<Instrument, Double> prix, Map<Instrument, LocalDate> dates) {
        this.prix = Map.copyOf(prix);
        this.dates = Map.copyOf(dates);
    }

    public double prix(Instrument instrument) {
        Double valeur = prix.get(instrument);
        if (valeur == null) {
            throw new ExceptionMetier("PRIX_ABSENT", "Aucun prix pour " + instrument.getLibelle()
                    + " : mettez à jour les données.");
        }
        return valeur;
    }

    public LocalDate date(Instrument instrument) {
        return dates.get(instrument);
    }

    public boolean contient(Instrument instrument) {
        return prix.containsKey(instrument);
    }
}
