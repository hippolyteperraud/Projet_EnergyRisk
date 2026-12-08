package fr.insa.energyrisk.infra;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import fr.insa.energyrisk.modele.domaine.commun.ExceptionTechnique;
import fr.insa.energyrisk.modele.domaine.marche.ResumeMiseAJour;
import java.nio.file.Path;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;

/** Lecture du résumé JSON du module Python, sans lancer Python (protocole du document 3). */
class ModulePythonProcessusTest {

    final ModulePythonProcessus module = new ModulePythonProcessus("python", Path.of("inutile.db"));

    @Test
    void litLExempleDuDocument3() {
        String exemple = """
                { "version": 1, "commande": "maj", "ok": true,
                  "series": [ { "code": "WTI", "source": "FRED", "ajoutees": 5, "ecartees": 0, "dernier": "2026-10-20" },
                              { "code": "CL",  "source": "EIA",  "ajoutees": 0, "ecartees": 0, "dernier": "2024-04-05" } ],
                  "duree_s": 4.2 }""";
        ResumeMiseAJour resume = ModulePythonProcessus.resumeMiseAJour(module.lireResume(exemple));

        assertTrue(resume.ok());
        assertNull(resume.erreur());
        assertEquals(2, resume.series().size());
        assertEquals(5, resume.series().get(0).ajoutees());
        assertEquals(LocalDate.of(2024, 4, 5), resume.series().get(1).dernier());
        assertEquals(4.2, resume.dureeSecondes());
    }

    @Test
    void erreurMetierRenvoieLeMessage() {
        String texte = "{\"version\": 1, \"ok\": false, \"erreur\": \"CLE_ABSENTE\", \"message\": \"Cl\\u00e9 FRED absente.\"}";
        ResumeMiseAJour resume = ModulePythonProcessus.resumeMiseAJour(module.lireResume(texte));

        assertFalse(resume.ok());
        assertEquals("Clé FRED absente.", resume.erreur());
    }

    @Test
    void refuseUnResumeIllisibleOuDUneAutreVersion() {
        assertThrows(ExceptionTechnique.class, () -> module.lireResume("Traceback (most recent call last)"));
        assertThrows(ExceptionTechnique.class, () -> module.lireResume(""));
        assertThrows(ExceptionTechnique.class, () -> module.lireResume("{\"version\": 2, \"ok\": true}"));
    }
}
