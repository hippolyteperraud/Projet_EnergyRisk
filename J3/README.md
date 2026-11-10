# EnergyRisk : jalon J3

**J3** (échéance : 10 nov.) : Pipeline de données (FRED, EIA, contrôles, échéances, journal) ; positions.

Ce dossier contient le code complet du projet à la fin de ce jalon. Il se lance et se teste seul.

## Ce que ce jalon ajoute

- Pipeline Python incrémental (UC1) : neuf séries spot FRED, contrats 1 et 2 de CL, HO, RB, NG par l'EIA, prolongés par Yahoo Finance après le 5 avril 2024, à part des prix officiels.
- Contrôles des données, variations corrigées des échéances, traitement des anomalies, journal de chaque mise à jour, transaction par mise à jour.
- Positions (UC2) : saisie, modification, suppression, exposition et totaux, conservées d'une session à l'autre.
- Écran principal : tableau des positions, date du dernier prix de chaque source, bouton de mise à jour en arrière-plan.

## Écrans encore en maquette

Risque, couverture et paramètres : réalisés au jalon J4. Crises : réalisé au jalon J5. Analyste IA et banc d'essai : réalisés au jalon J6.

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
