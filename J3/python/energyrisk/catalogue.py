"""Catalogue des 17 séries (document 1, sections 3.1 et 3.2 ; document 3, table serie).

- 8 produits physiques détenables (rôle « produit ») et DIESEL_NY, qui sert seulement à valoriser
  HO (rôle « valorisation ») : séries FRED, prix spot quotidiens.
- 4 contrats à terme : pour chacun, le contrat 1 (code du contrat, par exemple CL) et le contrat 2
  (code suivi de 2, par exemple CL2), séries EIA. Seul le contrat 1 est un instrument pour Java
  (code = famille) ; le contrat 2 sert à corriger les changements d'échéance.

L'unité est celle de la quantité ; les prix sont en dollars par unité. famille : contrat de la
famille du produit (couverture naïve) ; valorisation : produit dont le spot valorise le contrat.
"""
from dataclasses import dataclass


@dataclass(frozen=True)
class Serie:
    code: str
    libelle: str
    source: str
    identifiant: str
    unite: str
    role: str
    taille: float | None = None
    valorisation: str | None = None
    famille: str | None = None
    route: str | None = None  # EIA : chemin de l'API v2

    @property
    def est_contrat(self) -> bool:
        return self.role == "contrat"

    @property
    def est_contrat_1(self) -> bool:
        return self.est_contrat and self.code == self.famille


PETROLE = "petroleum/pri/fut"
GAZ = "natural-gas/pri/fut"

SERIES = [
    Serie("WTI", "Pétrole WTI (Cushing)", "FRED", "DCOILWTICO", "baril", "produit", famille="CL"),
    Serie("BRENT", "Pétrole Brent (Europe)", "FRED", "DCOILBRENTEU", "baril", "produit", famille="CL"),
    Serie("ESSENCE", "Essence (New York)", "FRED", "DGASNYH", "gallon", "produit", famille="RB"),
    Serie("FIOUL", "Fioul domestique (New York)", "FRED", "DHOILNYH", "gallon", "produit", famille="HO"),
    Serie("KEROSENE", "Kérosène aviation (golfe du Mexique)", "FRED", "DJFUELUSGULF", "gallon", "produit",
          famille="HO"),
    Serie("DIESEL_LA", "Diesel (Los Angeles)", "FRED", "DDFUELLA", "gallon", "produit", famille="HO"),
    Serie("PROPANE", "Propane (Mont Belvieu)", "FRED", "DPROPANEMBTX", "gallon", "produit", famille="CL"),
    Serie("GAZ", "Gaz naturel (Henry Hub)", "FRED", "DHHNGSP", "MMBtu", "produit", famille="NG"),
    Serie("DIESEL_NY", "Diesel (New York)", "FRED", "DDFUELNYH", "gallon", "valorisation"),

    Serie("CL", "Contrat pétrole WTI (NYMEX)", "EIA", "RCLC1", "baril", "contrat", 1000, "WTI", "CL", PETROLE),
    Serie("CL2", "Contrat pétrole WTI, échéance 2", "EIA", "RCLC2", "baril", "contrat", famille="CL",
          route=PETROLE),
    Serie("HO", "Contrat fioul puis diesel ULSD (NYMEX)", "EIA", "EER_EPD2F_PE1_Y35NY_DPG", "gallon", "contrat",
          42000, "DIESEL_NY", "HO", PETROLE),
    Serie("HO2", "Contrat fioul, échéance 2", "EIA", "EER_EPD2F_PE2_Y35NY_DPG", "gallon", "contrat",
          famille="HO", route=PETROLE),
    Serie("RB", "Contrat essence RBOB (NYMEX)", "EIA", "EER_EPMRR_PE1_Y35NY_DPG", "gallon", "contrat",
          42000, "ESSENCE", "RB", PETROLE),
    Serie("RB2", "Contrat essence RBOB, échéance 2", "EIA", "EER_EPMRR_PE2_Y35NY_DPG", "gallon", "contrat",
          famille="RB", route=PETROLE),
    Serie("NG", "Contrat gaz naturel Henry Hub (NYMEX)", "EIA", "RNGC1", "MMBtu", "contrat", 10000, "GAZ", "NG",
          GAZ),
    Serie("NG2", "Contrat gaz naturel, échéance 2", "EIA", "RNGC2", "MMBtu", "contrat", famille="NG", route=GAZ),
]

PAR_CODE = {serie.code: serie for serie in SERIES}


def echeance_2(contrat: str) -> str:
    """Code de la série du contrat 2 d'un contrat (CL -> CL2)."""
    return contrat + "2"
