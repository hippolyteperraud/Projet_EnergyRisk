package fr.insa.energyrisk.modele.domaine.marche;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionMetier;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

/** Les 9 produits et les 4 contrats, lus dans la table serie ; familles pour la couverture naïve. */
public class CatalogueInstruments {

    private final List<ProduitPhysique> produits;
    private final List<ContratATerme> contrats;
    private final Map<ProduitPhysique, ContratATerme> familles;

    public CatalogueInstruments(List<ProduitPhysique> produits, List<ContratATerme> contrats,
                                Map<ProduitPhysique, ContratATerme> familles) {
        this.produits = List.copyOf(produits);
        this.contrats = List.copyOf(contrats);
        this.familles = Map.copyOf(familles);
    }

    public Instrument trouver(String code) {
        return Stream.concat(produits.stream(), contrats.stream())
                .filter(instrument -> instrument.getCode().equals(code))
                .findFirst()
                .orElseThrow(() -> new ExceptionMetier("INSTRUMENT_INCONNU", "Instrument inconnu : " + code + "."));
    }

    public List<ProduitPhysique> produits() {
        return produits;
    }

    public List<ProduitPhysique> produitsDetenables() {
        return produits.stream().filter(ProduitPhysique::estDetenable).toList();
    }

    public List<ContratATerme> contrats() {
        return contrats;
    }

    public ContratATerme contratDeFamille(ProduitPhysique produit) {
        ContratATerme contrat = familles.get(produit);
        if (contrat == null) {
            throw new ExceptionMetier("FAMILLE_INCONNUE", "Aucun contrat de la famille de " + produit + ".");
        }
        return contrat;
    }

    public boolean estVide() {
        return produits.isEmpty();
    }
}
