package fr.insa.energyrisk.modele.domaine.portefeuille;

/** Une ligne de l'écran principal ; prix et exposition valent NaN tant qu'aucun prix n'est en base. */
public record LignePosition(Position position, double prix, double exposition) {
}
