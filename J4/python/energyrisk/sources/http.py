"""Appel HTTP commun aux sources de données, avec nouvel essai limité.

urllib (bibliothèque standard) utilise le magasin de certificats de Windows : il fonctionne
aussi derrière un antivirus qui inspecte HTTPS. La clé d'API fait partie de l'adresse :
aucun message d'erreur ne reprend donc l'adresse.
"""
import json
import time
import urllib.error
import urllib.request

from energyrisk.erreurs import ErreurMetier, ErreurSerie

ESSAIS = 3
ATTENTE_S = 2.0      # attente avant le 2e essai, doublée ensuite
DELAI_S = 60         # délai d'une requête

# Remplaçables dans les tests (réponses enregistrées, sans attente)
ouvrir = urllib.request.urlopen
attendre = time.sleep


def lire_json(adresse: str, source: str, entetes: dict[str, str] | None = None) -> dict:
    """Renvoie la réponse JSON ; erreur de clé ou de réseau persistante : ErreurMetier (mise à jour arrêtée)."""
    requete = urllib.request.Request(adresse, headers=entetes) if entetes else adresse
    attente = ATTENTE_S
    for essai in range(1, ESSAIS + 1):
        try:
            with ouvrir(requete, timeout=DELAI_S) as reponse:
                contenu = reponse.read()
            break
        except urllib.error.HTTPError as erreur:
            if erreur.code in (401, 403):
                raise ErreurMetier("CLE_INVALIDE", f"Clé {source} refusée (HTTP {erreur.code}).") from None
            if erreur.code == 400:
                corps = erreur.read().decode("utf-8", "replace")
                if "api_key" in corps.lower():
                    raise ErreurMetier("CLE_INVALIDE", f"Clé {source} refusée.") from None
                raise ErreurSerie(f"Requête refusée par {source} (HTTP 400).") from None
            if essai == ESSAIS:
                code = "QUOTA" if erreur.code == 429 else "RESEAU"
                raise ErreurMetier(code, f"{source} indisponible (HTTP {erreur.code}) après {ESSAIS} essais.") from None
        except (urllib.error.URLError, TimeoutError, ConnectionError) as erreur:
            if essai == ESSAIS:
                raison = getattr(erreur, "reason", erreur)
                raise ErreurMetier("RESEAU", f"{source} injoignable après {ESSAIS} essais ({raison}).") from None
        attendre(attente)
        attente *= 2
    try:
        return json.loads(contenu)
    except ValueError:
        raise ErreurSerie(f"Réponse {source} illisible (JSON invalide).") from None
