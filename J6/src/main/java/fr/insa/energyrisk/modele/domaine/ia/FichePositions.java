package fr.insa.energyrisk.modele.domaine.ia;

import fr.insa.energyrisk.modele.domaine.marche.Instrument;
import fr.insa.energyrisk.modele.domaine.marche.PrixCourants;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Tout ce que l'IA reçoit du portefeuille : ses positions, avec le prix et la taille sans lesquels elles ne valent
 * rien. Ni exposition ni résultat de l'application n'en font partie : l'IA ne peut donc recopier aucune réponse.
 */
public record FichePositions(List<LigneFiche> lignes) {

    public FichePositions {
        lignes = List.copyOf(lignes);
    }

    public static FichePositions depuis(Portefeuille portefeuille, PrixCourants prix) {
        List<LigneFiche> lignes = new ArrayList<>();
        for (Position p : portefeuille.positions()) {
            Instrument i = p.getInstrument();
            lignes.add(new LigneFiche(i.getCode(), i.getLibelle(), p.estCouverture(), p.getQuantite(), i.getUnite(),
                    i.multiplicateur(), prix.prix(i)));
        }
        return new FichePositions(lignes);
    }

    public boolean aDesContrats() {
        return lignes.stream().anyMatch(LigneFiche::contrat);
    }

    public boolean aDuPhysique() {
        return lignes.stream().anyMatch(l -> !l.contrat());
    }

    public double physique() {
        return lignes.stream().filter(l -> !l.contrat()).mapToDouble(LigneFiche::exposition).sum();
    }

    public double contrats() {
        return lignes.stream().filter(LigneFiche::contrat).mapToDouble(LigneFiche::exposition).sum();
    }

    public double nette() {
        return physique() + contrats();
    }

    /** Somme des valeurs absolues des expositions. */
    public double brute() {
        return lignes.stream().mapToDouble(l -> Math.abs(l.exposition())).sum();
    }

    /** La plus grande valeur absolue d'exposition. */
    public double plusGrosse() {
        return lignes.stream().mapToDouble(l -> Math.abs(l.exposition())).max().orElse(0);
    }

    /** Le contrat de plus grande exposition, en valeur absolue. */
    public LigneFiche contratPrincipal() {
        return lignes.stream().filter(LigneFiche::contrat)
                .max(Comparator.comparingDouble(l -> Math.abs(l.exposition()))).orElseThrow();
    }

    // ------------------------------------------------------------------ contenu envoyé à l'IA et enregistré

    /** Sérialisé en JSON par l'infrastructure : c'est le seul contenu du portefeuille qui quitte l'application. */
    public Map<String, Object> contenu() {
        List<Map<String, Object>> positions = new ArrayList<>();
        for (LigneFiche l : lignes) {
            Map<String, Object> ligne = new LinkedHashMap<>();
            ligne.put("instrument", l.instrument());
            ligne.put("libelle", l.libelle());
            ligne.put("type", l.contrat() ? "contrat" : "physique");
            ligne.put("quantite", l.quantite());
            ligne.put("unite", l.unite());
            ligne.put("taille", l.taille());
            ligne.put("prix", l.prix());
            positions.add(ligne);
        }
        return Map.of("positions", positions);
    }

    /** Reconstruit une fiche enregistrée, pour revérifier une réponse sans nouvel appel. */
    @SuppressWarnings("unchecked")
    public static FichePositions depuisContenu(Map<String, Object> contenu) {
        List<LigneFiche> lignes = new ArrayList<>();
        for (Map<String, Object> l : (List<Map<String, Object>>) contenu.get("positions")) {
            lignes.add(new LigneFiche((String) l.get("instrument"), (String) l.get("libelle"), "contrat".equals(l.get("type")),
                    ((Number) l.get("quantite")).doubleValue(), (String) l.get("unite"),
                    ((Number) l.get("taille")).doubleValue(), ((Number) l.get("prix")).doubleValue()));
        }
        return new FichePositions(lignes);
    }
}
