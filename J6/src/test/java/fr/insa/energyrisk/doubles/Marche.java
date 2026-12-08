package fr.insa.energyrisk.doubles;

import fr.insa.energyrisk.modele.domaine.marche.CatalogueInstruments;
import fr.insa.energyrisk.modele.domaine.marche.ContratATerme;
import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.marche.ProduitPhysique;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** Instruments et prix de test, communs aux tests unitaires. */
public final class Marche {

    public static final ProduitPhysique WTI = new ProduitPhysique("WTI", "Pétrole WTI", "baril", "DCOILWTICO", true);
    public static final ProduitPhysique KEROSENE =
            new ProduitPhysique("KEROSENE", "Kérosène", "gallon", "DJFUELUSGULF", true);
    public static final ProduitPhysique DIESEL_NY =
            new ProduitPhysique("DIESEL_NY", "Diesel NY", "gallon", "DDFUELNYH", false);
    public static final ContratATerme CL = new ContratATerme("CL", "Contrat WTI", "baril", 1000, WTI);
    public static final ContratATerme HO = new ContratATerme("HO", "Contrat fioul", "gallon", 42000, DIESEL_NY);

    public static final CatalogueInstruments CATALOGUE = new CatalogueInstruments(
            List.of(WTI, KEROSENE, DIESEL_NY), List.of(CL, HO), Map.of(WTI, CL, KEROSENE, HO));

    /** WTI 80 $, kérosène 2,5 $, diesel NY 2,4 $ ; contrats valorisés au spot. */
    public static final PrixCourants PRIX = new PrixCourants(
            Map.<Instrument, Double>of(WTI, 80.0, KEROSENE, 2.5, DIESEL_NY, 2.4, CL, 80.0, HO, 2.4),
            Map.<Instrument, LocalDate>of(WTI, LocalDate.of(2026, 10, 20), CL, LocalDate.of(2026, 10, 20)));

    private Marche() {
    }

    public static DepotMarcheMemoire depot() {
        return new DepotMarcheMemoire(CATALOGUE, PRIX);
    }
}
