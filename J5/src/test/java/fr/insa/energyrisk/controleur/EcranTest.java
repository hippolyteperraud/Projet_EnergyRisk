package fr.insa.energyrisk.controleur;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.Arrays;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.api.Test;

class EcranTest {

    @ParameterizedTest
    @EnumSource(Ecran.class)
    void chaqueEcranASaFenetreFxml(Ecran ecran) {
        assertNotNull(Ecran.class.getResource("/fr/insa/energyrisk/vue/" + ecran.fichierFxml()),
                ecran.fichierFxml() + " absent des ressources");
        assertFalse(ecran.titre().isBlank());
    }

    @Test
    void huitEcransAuxFichiersDistincts() {
        assertEquals(8, Ecran.values().length);
        assertEquals(8, Arrays.stream(Ecran.values()).map(Ecran::fichierFxml).distinct().count());
    }

    @Test
    void feuilleDeStylePresente() {
        assertNotNull(Ecran.class.getResource("/fr/insa/energyrisk/vue/style.css"));
    }
}
