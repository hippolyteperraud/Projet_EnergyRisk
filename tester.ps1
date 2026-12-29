# EnergyRisk : lance tous les tests du projet.
#   Java   : tests unitaires (*Test) puis d'intégration (*IT), avec « mvn verify »
#   Python : tests unitaires puis d'intégration (marqueur « integration »)
# Affiche les couvertures quand elles sont mesurées (JaCoCo et pytest-cov).
# Usage, depuis le dossier du projet :  powershell -ExecutionPolicy Bypass -File .\tester.ps1
$ErrorActionPreference = 'Stop'
$racine = $PSScriptRoot
$echecs = @()

function Titre($texte) { Write-Host ""; Write-Host "=== $texte ===" -ForegroundColor Cyan }

# Sous Windows, Maven fait confiance aux autorités de Windows (antivirus qui inspecte HTTPS), pour cette session seulement
if ($env:OS -eq 'Windows_NT' -and -not $env:MAVEN_OPTS) {
    $env:MAVEN_OPTS = '-Djavax.net.ssl.trustStoreType=Windows-ROOT'
}

Push-Location $racine
try {
    Titre "Java : tests unitaires et d'intégration (mvn verify)"
    Remove-Item -Recurse -Force target/surefire-reports, target/failsafe-reports -ErrorAction SilentlyContinue
    & mvn -B -q verify
    if ($LASTEXITCODE -ne 0) { $echecs += 'Java' }
    foreach ($type in 'surefire', 'failsafe') {
        $total = 0; $ko = 0; $ignores = 0
        Get-ChildItem "target\$type-reports\TEST-*.xml" -ErrorAction SilentlyContinue | ForEach-Object {
            $suite = ([xml](Get-Content $_.FullName -Raw)).testsuite
            $total += [int]$suite.tests; $ko += [int]$suite.failures + [int]$suite.errors; $ignores += [int]$suite.skipped
        }
        $nom = if ($type -eq 'surefire') { 'unitaires' } else { "d'intégration" }
        Write-Host ("Java, tests {0} : {1} lancés, {2} en échec, {3} ignorés" -f $nom, $total, $ko, $ignores)
    }
    $csv = 'target\site\jacoco\jacoco.csv'
    if (Test-Path $csv) {
        $lignes = Import-Csv $csv
        $modele = $lignes | Where-Object { $_.PACKAGE -like '*.modele.*' }
        $couvertes = ($modele | Measure-Object LINE_COVERED -Sum).Sum
        $manquees = ($modele | Measure-Object LINE_MISSED -Sum).Sum
        $toutes = ($lignes | Measure-Object LINE_COVERED -Sum).Sum
        $toutesManquees = ($lignes | Measure-Object LINE_MISSED -Sum).Sum
        Write-Host ("Java, couverture des lignes : modèle {0:P1}, tout le code {1:P1} (rapport : target\site\jacoco\index.html)" -f `
            ($couvertes / ($couvertes + $manquees)), ($toutes / ($toutes + $toutesManquees)))
    }

    Push-Location (Join-Path $racine 'python')
    try {
        $couverture = @()
        & python -c "import pytest_cov" 2>$null
        if ($LASTEXITCODE -eq 0) { $couverture = @('--cov=energyrisk', '--cov-append', '--cov-report=') ; & python -m coverage erase }
        Titre "Python : tests unitaires"
        & python -m pytest -q -m "not integration" @couverture
        if ($LASTEXITCODE -ne 0) { $echecs += 'Python unitaires' }
        Titre "Python : tests d'intégration"
        & python -m pytest -q -m integration @couverture
        if ($LASTEXITCODE -ne 0) { $echecs += "Python intégration" }
        if ($couverture.Count -gt 0) {
            Titre "Python : couverture"
            & python -m coverage report --fail-under=70 | Select-Object -Last 1
            if ($LASTEXITCODE -ne 0) { $echecs += 'Python couverture' }
        }
    } finally { Pop-Location }
} finally { Pop-Location }

Write-Host ""
if ($echecs.Count -eq 0) {
    Write-Host "TOUS LES TESTS PASSENT" -ForegroundColor Green
    exit 0
}
Write-Host ("ÉCHECS : " + ($echecs -join ', ')) -ForegroundColor Red
exit 1
