package fr.insa.energyrisk.modele.service;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.port.DepotMarche;
import fr.insa.energyrisk.modele.domaine.port.DepotPortefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.LignePosition;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import fr.insa.energyrisk.modele.domaine.portefeuille.SynthesePortefeuille;
import java.util.ArrayList;
import java.util.List;

/** UC2 : saisie, modification et suppression des positions ; synthèse de l'écran principal. */
public class ServicePositions {

    private final DepotPortefeuille portefeuilles;
    private final DepotMarche marche;

    public ServicePositions(DepotPortefeuille portefeuilles, DepotMarche marche) {
        this.portefeuilles = portefeuilles;
        this.marche = marche;
    }

    /** Instruments que l'on peut saisir : les 8 produits détenables, puis les 4 contrats. */
    public List<Instrument> instruments() {
        CatalogueInstruments catalogue = marche.catalogue();
        List<Instrument> instruments = new ArrayList<>(catalogue.produitsDetenables());
        instruments.addAll(catalogue.contrats());
        return instruments;
    }

    public Portefeuille portefeuille() {
        return portefeuilles.charger();
    }

    /** Positions valorisées au dernier prix ; sans prix en base, prix et totaux valent NaN. */
    public SynthesePortefeuille synthese() {
        Portefeuille portefeuille = portefeuilles.charger();
        PrixCourants prix = marche.prixCourants();
        List<LignePosition> lignes = new ArrayList<>();
        double physique = 0;
        double couverture = 0;
        for (Position position : portefeuille.positions()) {
            boolean connu = prix.contient(position.getInstrument());
            double prixPosition = connu ? prix.prix(position.getInstrument()) : Double.NaN;
            double exposition = connu ? position.exposition(prix) : Double.NaN;
            lignes.add(new LignePosition(position, prixPosition, exposition));
            if (position.estCouverture()) {
                couverture += exposition;
            } else {
                physique += exposition;
            }
        }
        return new SynthesePortefeuille(lignes, physique, couverture);
    }

    public Position ajouter(String code, double quantite) {
        Instrument instrument = marche.catalogue().trouver(code);
        return portefeuilles.ajouter(instrument, quantite);
    }

    public void modifier(long id, double quantite) {
        Position actuelle = portefeuilles.charger().positions().stream()
                .filter(position -> position.getId() == id)
                .findFirst()
                .orElseThrow(() -> new ExceptionMetier("POSITION_INCONNUE", "Cette position n'existe plus."));
        new Position(id, actuelle.getInstrument(), quantite);   // mêmes règles qu'à la saisie
        portefeuilles.modifier(id, quantite);
    }

    public void supprimer(long id) {
        portefeuilles.supprimer(id);
    }
}
