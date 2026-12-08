# EnergyRisk : jalon J6

**J6** (échéance : 9 déc.) : Analyste IA vérifié, banc d'essai : fin de la deuxième étape, gel des fonctionnalités.

Ce dossier contient le code complet du projet à la fin de ce jalon. Il se lance et se teste seul.

## Ce que ce jalon ajoute

- Analyste IA (UC6) : neuf questions fermées, à partir des seules positions et sans aucun outil ; chaque nombre est comparé à la bonne réponse, calculée par l'application : juste, approché ou faux.
- Banc d'essai (UC7) : 45 questions sur cinq portefeuilles figés, passé une seule fois ; scores, coût, durée, export CSV ; scores recalculables sans nouvel appel.
- Client OpenAI, journal de chaque échange, réglages de l'IA dans les paramètres.
- Paramètres conservés d'une session à l'autre (EF-U4).
- Tous les écrans sont réalisés : toutes les exigences fonctionnelles du document 1 sont couvertes.

## Installation

- JDK 21 ou plus récent, Maven 3.9.
- Python 3.11 ou plus récent, accessible sous le nom `python` : `pip install -r python/requirements.txt`.
- Clés d'API dans les variables d'environnement, jamais dans un fichier : `FRED_API_KEY` et `EIA_API_KEY` (gratuites), `OPENAI_API_KEY` (analyste IA, compte payant) ; `setx FRED_API_KEY "votre_cle"`, `setx EIA_API_KEY "votre_cle"`, puis ouvrir un nouveau terminal.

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

Les tests ne font aucun appel réseau : l'API d'IA est simulée. Essai réel, avec les clés : `mvn verify -Denergyrisk.reseau=true`.

## Antivirus qui inspecte HTTPS (Norton, Avast…)

Si Maven échoue avec `PKIX path building failed` : `setx MAVEN_OPTS "-Djavax.net.ssl.trustStoreType=Windows-ROOT"`, puis ouvrir un nouveau terminal. `tester.ps1` le fait déjà pour sa propre session.

## Sources et attributions

Prix spot : FRED®, Federal Reserve Bank of St. Louis (https://fred.stlouisfed.org). This product uses the FRED® API but is not endorsed or certified by the Federal Reserve Bank of St. Louis. Contrats : U.S. Energy Information Administration, API v2 (https://www.eia.gov/opendata), jusqu'au 5 avril 2024, puis Yahoo Finance (source non officielle, usage personnel et d'étude).
