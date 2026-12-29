package fr.insa.energyrisk.doubles;

import static fr.insa.energyrisk.doubles.Marche.CL;

import fr.insa.energyrisk.modele.domaine.ia.FichePositions;
import fr.insa.energyrisk.modele.domaine.ia.GabaritPrompt;
import fr.insa.energyrisk.modele.domaine.ia.ReponseIA;
import fr.insa.energyrisk.modele.domaine.port.ModeleLangage;
import fr.insa.energyrisk.modele.domaine.portefeuille.Portefeuille;
import fr.insa.energyrisk.modele.domaine.portefeuille.Position;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiFunction;

/** Fiche de démonstration et modèle de langage simulé, pour les tests de l'analyste IA. */
public final class IA {

    private IA() {
    }

    /** 50 000 barils de WTI à 80 $, 1 000 000 de gallons de kérosène à 2,50 $, vente de 40 contrats CL à 80 $. */
    public static Portefeuille portefeuille() {
        return new Portefeuille(List.of(new Position(1, Marche.WTI, 50_000), new Position(2, Marche.KEROSENE, 1_000_000),
                new Position(3, CL, -40)));
    }

    public static FichePositions fiche() {
        return FichePositions.depuis(portefeuille(), Marche.PRIX);
    }

    /** Une réponse au format imposé : 1 000 jetons, 5 ms. */
    public static ReponseIA reponse(double valeur) {
        return new ReponseIA("calcul", valeur, 1000, 5, "{\"content\": \"...\"}");
    }

    /** Modèle simulé : chaque envoi est confié à la fonction ; les énoncés et les fiches reçus sont conservés. */
    public static final class ModeleScripte implements ModeleLangage {

        private final BiFunction<FichePositions, String, ReponseIA> reponses;
        public final List<String> questions = new ArrayList<>();
        public final List<FichePositions> fiches = new ArrayList<>();
        public int envois;

        public ModeleScripte(BiFunction<FichePositions, String, ReponseIA> reponses) {
            this.reponses = reponses;
        }

        @Override
        public ReponseIA envoyer(GabaritPrompt prompt, FichePositions fiche, String question, String nomModele) {
            envois++;
            questions.add(question);
            fiches.add(fiche);
            return reponses.apply(fiche, question);
        }
    }
}
