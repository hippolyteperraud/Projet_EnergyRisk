package fr.insa.energyrisk.modele.domaine.port;

import fr.insa.energyrisk.modele.domaine.commun.Frequence;
import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.marche.EtatSerie;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.MatriceVariations;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import java.time.LocalDate;
import java.util.List;

/** Données de marché écrites par le pipeline Python ; lecture seule pour Java. */
public interface DepotMarche {

    CatalogueInstruments catalogue();

    PrixCourants prixCourants();

    /** Les {@code nombre} dernières dates communes à tous les instruments demandés (fenêtre commune). */
    MatriceVariations variations(List<Instrument> instruments, Frequence frequence, int nombre);

    /** Les dates communes à tous les instruments demandés, de {@code debut} à {@code fin} inclus. */
    MatriceVariations variations(List<Instrument> instruments, Frequence frequence, LocalDate debut, LocalDate fin);

    List<EtatSerie> etatSeries();
}
