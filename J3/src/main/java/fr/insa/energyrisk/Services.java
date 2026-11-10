package fr.insa.energyrisk;

import fr.insa.energyrisk.modele.service.ServiceDonnees;
import fr.insa.energyrisk.modele.service.ServicePositions;

/** Les deux services, créés une fois par App et transmis à la fabrique de contrôleurs. */
public record Services(ServiceDonnees donnees, ServicePositions positions) {
}
