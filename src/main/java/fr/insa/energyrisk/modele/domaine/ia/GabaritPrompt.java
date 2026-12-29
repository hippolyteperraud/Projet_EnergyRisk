package fr.insa.energyrisk.modele.domaine.ia;

/** Prompt système versionné de l'analyste IA (la version est enregistrée avec chaque échange). */
public record GabaritPrompt(String version, String texteSysteme) {
}
