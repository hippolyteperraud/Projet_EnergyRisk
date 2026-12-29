package fr.insa.energyrisk.modele.domaine.ia;

/** Consommation cumulée de l'API d'IA depuis l'installation : échanges, jetons, coût estimé en dollars. */
public record ConsommationIA(int echanges, long jetons, double cout) {
}
