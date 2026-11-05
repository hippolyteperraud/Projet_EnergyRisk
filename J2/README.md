# EnergyRisk : jalon J2

**J2** (échéance : 6 nov.) : Squelettes Maven et Python, base SQLite, premier appel Java → Python, maquette des écrans.

Ce dossier contient le code complet du projet à la fin de ce jalon. Il se lance et se teste seul.

## Ce que ce jalon ajoute

- Squelette Maven (Java 21, JavaFX) et squelette du module Python `energyrisk`.
- Base SQLite : schéma unique `sql/schema.sql`, appliqué par Java et par Python.
- Premier appel Java → Python : le bouton **Appeler le module Python** lance `python -m energyrisk maj --base data/energyrisk.db` et lit son résumé JSON.
- Maquette des huit écrans, accessibles par les menus et par **Ajouter…** : disposition finale, sans comportement.

## Écrans encore en maquette

Tous, sauf l'écran principal, qui ne sait qu'ouvrir les maquettes et appeler le module Python.

## Installation

- JDK 21 ou plus récent, Maven 3.9.
- Python 3.11 ou plus récent, accessible sous le nom `python` : `pip install -r python/requirements.txt`.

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

Les tests ne font aucun appel réseau.

## Antivirus qui inspecte HTTPS (Norton, Avast…)

Si Maven échoue avec `PKIX path building failed` : `setx MAVEN_OPTS "-Djavax.net.ssl.trustStoreType=Windows-ROOT"`, puis ouvrir un nouveau terminal. `tester.ps1` le fait déjà pour sa propre session.
