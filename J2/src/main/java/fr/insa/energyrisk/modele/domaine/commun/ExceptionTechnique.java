package fr.insa.energyrisk.modele.domaine.commun;

/** Panne technique (base, processus Python, réseau) : à corriger par le développeur, pas par l'utilisateur. */
public class ExceptionTechnique extends RuntimeException {

    public ExceptionTechnique(String message, Throwable cause) {
        super(message, cause);
    }
}
