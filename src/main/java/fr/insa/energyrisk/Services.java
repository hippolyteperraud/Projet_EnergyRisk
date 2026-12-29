package fr.insa.energyrisk;

import fr.insa.energyrisk.modele.service.ServiceAnalysteIA;
import fr.insa.energyrisk.modele.service.ServiceBancEssai;
import fr.insa.energyrisk.modele.service.ServiceComparaisonModeles;
import fr.insa.energyrisk.modele.service.ServiceCouverture;
import fr.insa.energyrisk.modele.service.ServiceCrises;
import fr.insa.energyrisk.modele.service.ServiceDonnees;
import fr.insa.energyrisk.modele.service.ServiceParametres;
import fr.insa.energyrisk.modele.service.ServicePositions;
import fr.insa.energyrisk.modele.service.ServiceRisque;

/** Les neuf services, créés une fois par App et transmis à la fabrique de contrôleurs. */
public record Services(ServiceDonnees donnees, ServicePositions positions, ServiceParametres parametres,
                       ServiceRisque risque, ServiceCouverture couverture, ServiceCrises crises,
                       ServiceAnalysteIA analyste, ServiceBancEssai banc, ServiceComparaisonModeles comparaison) {
}
