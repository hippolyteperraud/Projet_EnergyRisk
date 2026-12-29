<div align="center">

<picture>
  <source media="(prefers-color-scheme: dark)" srcset="docs/images/logo-sombre.png">
  <img src="docs/images/logo-clair.png" alt="EnergyRisk" width="420">
</picture>

**Mesurer le risque de prix d'un stock d'énergie, choisir une couverture et vérifier les réponses d'une IA**

![Java 21](https://img.shields.io/badge/Java-21-E76F00?logo=openjdk&logoColor=white)
![JavaFX 21](https://img.shields.io/badge/JavaFX-21-1F4E79)
![Python 3.11+](https://img.shields.io/badge/Python-3.11%2B-3776AB?logo=python&logoColor=white)
![SQLite](https://img.shields.io/badge/SQLite-base%20locale-003B57?logo=sqlite&logoColor=white)

</div>

<p align="center">
  <img src="docs/images/principal.png" alt="Écran principal : positions, expositions, VaR, CVaR et efficacité de la couverture" width="880">
</p>

Un négociant qui stocke du pétrole ou du kérosène perd de l'argent si les prix baissent avant la vente. Il peut se
protéger en vendant des contrats à terme. Les contrats suivis ici portent sur quatre produits (pétrole, diesel, essence et
gaz naturel) : pour le kérosène, par exemple, il faut utiliser celui d'un produit voisin.

EnergyRisk est une application de bureau qui calcule ce risque, compare plusieurs couvertures et rejoue quatre crises
sur le portefeuille saisi. Elle pose aussi les mêmes questions à plusieurs modèles de langage et compare leurs réponses
à son propre calcul.

> **In English.** EnergyRisk is a desktop app (Java 21, JavaFX) that measures the price risk of an energy portfolio
> (VaR, CVaR), compares futures hedges, replays four historical crises, and grades the answers of five OpenAI models
> against its own calculations. An incremental Python/SQLite pipeline loads daily prices since 1980 from the FRED, EIA
> and Yahoo Finance APIs.

## Aperçu

Cliquer sur une image pour l'agrandir.

<table>
  <tr>
    <td width="50%" valign="top">
      <a href="docs/images/risque.png"><img src="docs/images/risque.png" alt="Écran Risque : VaR et CVaR, histogramme des pertes, corrélations et contributions"></a>
      <br><b>Risque</b> : VaR et CVaR par deux méthodes, et part de chaque position
    </td>
    <td width="50%" valign="top">
      <a href="docs/images/couverture.png"><img src="docs/images/couverture.png" alt="Écran Couverture : quatre stratégies comparées à la couverture actuelle"></a>
      <br><b>Couverture</b> : quatre stratégies comparées à la couverture actuelle
    </td>
  </tr>
  <tr>
    <td width="50%" valign="top">
      <a href="docs/images/crise-2008.png"><img src="docs/images/crise-2008.png" alt="Écran Crises : le krach de 2008 rejoué avec et sans couverture"></a>
      <br><b>Crises</b> : le krach de 2008 rejoué sur le portefeuille
    </td>
    <td width="50%" valign="top">
      <a href="docs/images/comparaison-ia.png"><img src="docs/images/comparaison-ia.png" alt="Écran Comparer les IA : bonnes réponses, coût et erreur la plus fréquente de cinq modèles"></a>
      <br><b>Comparer les IA</b> : cinq modèles, le même test de 45 questions
    </td>
  </tr>
</table>

## Ce que fait l'application

| | Fonction | Détail |
|---|---|---|
| UC1 | Données | Télécharge les prix, les contrôle et les range dans une base locale |
| UC2 | Positions | Stocks, livraisons promises et contrats à terme |
| UC3 | Risque | VaR et CVaR historiques et paramétriques, contributions, corrélations |
| UC4 | Couverture | Quatre stratégies, en nombres entiers de contrats |
| UC5 | Crises | 2008, 2014-2016, 2020 et 2022, avec et sans contrats |
| UC6 | Analyste IA | Neuf questions fermées ; chaque réponse est jugée juste, arrondie ou fausse |
| UC7 | Banc d'essai | 45 questions identiques pour chaque modèle, avec le score et le coût |
| UC8 | Paramètres | Confiance, horizon, fenêtres de calcul, modèle d'IA et budget |

Les numéros UC se retrouvent dans les commentaires du code.

## Résultats sur un exemple

Portefeuille : 50 000 barils de pétrole WTI, 1 million de gallons de kérosène (7,5 millions de dollars) et 40 contrats
de pétrole vendus. Données arrêtées au 27 novembre 2026.

- **Risque.** La perte d'une journée dépasse 321 692 dollars une fois sur cent en moyenne. Sans contrat, ce seuil serait
  de 592 915 dollars.
- **Couverture.** Les 40 contrats enlèvent 63 % de la variance. Avec 10 contrats de pétrole et 21 contrats de diesel de
  plus, on atteint 95 %. La règle la plus simple fait presque aussi bien que l'optimisation.
- **Crises.** Dans les trois chutes de prix, cette couverture ramène une perte de plus de 5 millions de dollars à moins
  de 0,3 million. En 2022, les prix montent et elle coûte plus que ce que le stock gagne.
- **IA.** Les cinq modèles d'OpenAI testés ont entre 33 et 43 bonnes réponses sur 45, pour 0,31 dollar au total. Sur les
  28 réponses qui ne sont pas justes, 17 portent sur une même question, dont l'énoncé est ambigu.

## Les données

| Source | Contenu |
|---|---|
| [FRED](https://fred.stlouisfed.org) | 9 prix au comptant : pétrole, essence, fioul, diesel, kérosène, propane et gaz naturel |
| [EIA](https://www.eia.gov/opendata/) | Contrats à terme sur le pétrole (`CL`), le diesel (`HO`), l'essence (`RB`) et le gaz (`NG`), jusqu'au 5 avril 2024 |
| Yahoo Finance | Les mêmes contrats après cette date |

Un pipeline Python les charge dans SQLite : 136 572 prix quotidiens depuis 1980, au 27 novembre 2026.

- Il ne demande que les nouvelles dates, et le relancer sans donnée nouvelle ne change rien.
- Chaque mise à jour est une seule transaction : si elle est interrompue, la base reste dans son état précédent.
- Les valeurs manquantes, les doublons et les dates hors période sont comptés, et chaque passage est noté dans un
  journal.
- Les changements d'échéance des contrats sont corrigés, pour ne pas prendre un changement de contrat pour une
  variation de prix.

## Architecture

<p align="center"><img src="docs/images/architecture.png" alt="Architecture : vue, contrôleurs, services et domaine en Java ; infrastructure reliée à SQLite, à Python et à l'API OpenAI" width="820"></p>

- Le domaine contient les calculs. Il ne connaît ni JavaFX, ni SQLite, ni le réseau : il passe par cinq interfaces, que
  l'infrastructure implémente et que les tests remplacent par des objets en mémoire.
- Les méthodes de risque et les stratégies de couverture suivent le patron Stratégie : en ajouter une demande une
  nouvelle classe et une ligne dans l'assemblage.
- Java lance Python comme un processus et lit un résumé en JSON. Les deux programmes partagent la même base.
- Dans les tests, les calculs de Java sont refaits avec NumPy. Les deux résultats doivent être égaux à 10⁻⁹ près.

```text
src/main/java/.../controleur   un contrôleur par fenêtre JavaFX
src/main/java/.../modele       domaine (calculs, interfaces) et services
src/main/java/.../infra        SQLite, processus Python, client OpenAI
src/main/resources             vues FXML, style, banc d'essai de l'IA
src/test/java                  tests JUnit 5
python/energyrisk              pipeline de données et calculs NumPy de contrôle
python/tests                   tests pytest
sql/schema.sql                 schéma de la base, commun à Java et à Python
```

## Installer et lancer

Il faut un JDK 21 ou plus récent, Maven 3.9 et Python 3.11 ou plus récent, accessible sous le nom `python`. Le projet a
été développé et testé sous Windows 11.

```powershell
git clone https://github.com/hippolyteperraud/EnergyRisk.git
cd EnergyRisk
pip install -r python/requirements.txt
```

Les clés d'API se lisent dans les variables d'environnement, jamais dans un fichier :

- `FRED_API_KEY`, gratuite : [demander une clé FRED](https://fred.stlouisfed.org/docs/api/api_key.html)
- `EIA_API_KEY`, gratuite : [demander une clé EIA](https://www.eia.gov/opendata/register.php)
- `OPENAI_API_KEY`, payante et facultative : elle ne sert qu'aux écrans du menu IA

```powershell
setx FRED_API_KEY "votre_cle"
setx EIA_API_KEY "votre_cle"
```

Ouvrir ensuite un nouveau terminal dans le dossier du projet :

```powershell
mvn javafx:run
```

Au premier lancement, la base est vide. Cliquer sur **Mettre à jour les prix** (jusqu'à quelques minutes la première fois),
ajouter des positions, puis ouvrir les menus **Analyse** et **IA**.

L'application arrête une mise à jour qui dépasse 5 minutes, ce qui peut arriver quand les sources répondent lentement.
Dans ce cas, fermer l'application et lancer le premier téléchargement à la main :

```powershell
cd python
python -m energyrisk maj --base ../data/energyrisk.db
```

## Tests

```powershell
powershell -ExecutionPolicy Bypass -File .\tester.ps1
```

Ce script lance tous les tests : 172 unitaires et 62 d'intégration en Java, 74 en Python. Ils n'appellent aucune vraie
API : les rares tests qui le font ne s'exécutent que sur demande. Ils couvrent 98 % des lignes du modèle Java et 95 % du
module Python.

## Limites

- L'efficacité d'une couverture est mesurée sur les 104 semaines qui ont servi à la calculer. Il manque une étude sur des
  données nouvelles.
- Les crises sont simplifiées : les positions ne changent pas et chaque contrat est gardé jusqu'à son dernier jour.
- Depuis avril 2024, les prix des contrats viennent de Yahoo Finance, une source non officielle.
- Le banc d'essai de l'IA est court, et chaque question n'est posée qu'une fois.
- L'écran Couverture affiche une VaR un peu différente de l'écran principal (308 613 dollars au lieu de 321 692), car il
  ne garde que les jours où les quatre contrats sont cotés.

## Sources et auteur

Prix au comptant : FRED®, Federal Reserve Bank of St. Louis. *This product uses the FRED® API but is not endorsed or
certified by the Federal Reserve Bank of St. Louis.* Contrats à terme : U.S. Energy Information Administration, puis
Yahoo Finance pour un usage personnel et d'étude. Les prix ne sont pas dans ce dépôt : chacun construit sa base avec ses
propres clés.

Projet de programmation orientée objet, INSA Rouen Normandie, Génie mathématique, 2026-2027. Réalisé par Hippolyte
Perraud avec l'aide de l'assistant Claude Code.
