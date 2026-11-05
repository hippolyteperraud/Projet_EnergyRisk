package fr.insa.energyrisk.modele.domaine.commun;

/** Règle métier violée : son message est affiché tel quel à l'utilisateur. */
public class ExceptionMetier extends RuntimeException {

    private final String code;

    public ExceptionMetier(String code, String message) {
        super(message);
        this.code = code;
    }

    public String getCode() {
        return code;
    }
}
