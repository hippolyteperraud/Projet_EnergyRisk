# EnergyRisk : jalon J5

**J5** (échéance : 1er déc.) : Crises historiques : fin de la première étape.

Ce dossier contient le code complet du projet à la fin de ce jalon. Il se lance et se teste seul.

## Ce que ce jalon ajoute

- Crises (UC5) : quatre crises prédéfinies (2008, 2014-2016, 2020, 2022) ou une période choisie, rejouées sur les positions actuelles, avec et sans couverture : perte finale, perte maximale, efficacité, nombre d'observations, graphique de la valeur.
- Avec les jalons précédents : toutes les exigences de la première étape du document 1 sont couvertes.

## Écrans encore en maquette

Analyste IA et banc d'essai : réalisés au jalon J6.

## Installation

- JDK 21 ou plus récent, Maven 3.9.
- Python 3.11 ou plus récent, accessible sous le nom `python` : `pip install -r python/requirements.txt`.
- Clés d'API dans les variables d'environnement, jamais dans un fichier : `FRED_API_KEY` et `EIA_API_KEY` (gratuites) ; `setx FRED_API_KEY "votre_cle"`, `setx EIA_API_KEY "votre_cle"`, puis ouvrir un nouveau terminal.

## Utilisation

```bash
mvn javafx:run
```

## Tests

Tout d'un coup, avec un résumé (Windows) : `powershell -ExecutionPolicy Bypass -File .\tester.ps1`.

```bash
mvn test     # Java : tests unitaires (*Test)
mvn verify   # Java : unitaires puis intégration (*IT)
cd python && python -m pytest   # Python
```

Les tests ne font aucun appel réseau : les API sont simulées. Essai réel, avec les clés : `mvn verify -Denergyrisk.reseau=true`.

## Antivirus qui inspecte HTTPS (Norton, Avast…)

Si Maven échoue avec `PKIX path building failed` : `setx MAVEN_OPTS "-Djavax.net.ssl.trustStoreType=Windows-ROOT"`, puis ouvrir un nouveau terminal. `tester.ps1` le fait déjà pour sa propre session.

## Sources et attributions

Prix spot : FRED®, Federal Reserve Bank of St. Louis (https://fred.stlouisfed.org). This product uses the FRED® API but is not endorsed or certified by the Federal Reserve Bank of St. Louis. Contrats : U.S. Energy Information Administration, API v2 (https://www.eia.gov/opendata), jusqu'au 5 avril 2024, puis Yahoo Finance (source non officielle, usage personnel et d'étude).
