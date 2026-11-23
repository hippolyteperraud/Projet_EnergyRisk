# EnergyRisk : lance tous les tests du dossier courant (racine du projet ou dossier d'un jalon).
#   Java   : tests unitaires (*Test) puis d'intégration (*IT), avec « mvn verify »
#   Python : tests unitaires puis d'intégration (marqueur « integration »)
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

    Push-Location (Join-Path $racine 'python')
    try {
        Titre "Python : tests unitaires"
        & python -m pytest -q -m "not integration"
        if ($LASTEXITCODE -ne 0) { $echecs += 'Python unitaires' }
        Titre "Python : tests d'intégration"
        & python -m pytest -q -m integration
        if ($LASTEXITCODE -ne 0) { $echecs += "Python intégration" }
    } finally { Pop-Location }
} finally { Pop-Location }

Write-Host ""
if ($echecs.Count -eq 0) {
    Write-Host "TOUS LES TESTS PASSENT" -ForegroundColor Green
    exit 0
}
Write-Host ("ÉCHECS : " + ($echecs -join ', ')) -ForegroundColor Red
exit 1
