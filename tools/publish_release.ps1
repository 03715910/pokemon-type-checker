param(
    [Parameter(Mandatory = $true)]
    [string]$NotesFile,
    [switch]$Publish
)

$ErrorActionPreference = 'Stop'
$repository = '03715910/pokemon-type-checker'
$expectedSigner = '28b263fee0cb0bcc180b64878376a2667eb70144cdc58be15123b4b81c23e42e'
$notes = (Resolve-Path -LiteralPath $NotesFile).Path
$message = [IO.File]::ReadAllText($notes, [Text.Encoding]::UTF8).Trim()
if ($message.Length -lt 1 -or $message.Length -gt 3000) { throw 'Release notes must be 1 to 3000 characters.' }
$project = Split-Path -Parent $PSScriptRoot
$androidSdk = $env:ANDROID_HOME
if (-not $androidSdk) { $androidSdk = Join-Path $env:LOCALAPPDATA 'Android/Sdk' }
$buildTools = Join-Path $androidSdk 'build-tools/35.0.1'
$signingDir = Join-Path ([Environment]::GetFolderPath('UserProfile')) 'PokemonReleaseSigning'
$keystore = Join-Path $signingDir 'pokemon-release.p12'
$protectedPassword = Join-Path $signingDir 'password.dpapi'
$distribution = Join-Path $project 'build/distribution'
$apk = Join-Path $distribution 'pokemon.apk'
$manifest = Join-Path $distribution 'version.json'

function Assert-CommandSucceeded($description) {
    if ($LASTEXITCODE -ne 0) { throw "$description (exit $LASTEXITCODE)" }
}

Push-Location -LiteralPath $project
try {
    if ($Publish) {
        $status = git status --porcelain
        Assert-CommandSucceeded 'Could not inspect the working tree'
        if ($status) { throw 'Commit and push the source before publishing a release.' }
        $commit = git rev-parse HEAD
        Assert-CommandSucceeded 'Could not resolve the source commit'
        $main = git ls-remote "https://github.com/$repository.git" refs/heads/main
        Assert-CommandSucceeded 'Could not read the public main branch'
        if (($main -split "\s+")[0] -ne $commit) { throw 'HEAD must match GitHub main.' }
    }

    .\gradlew.bat :app:assembleRelease :app:testDebugUnitTest
    Assert-CommandSucceeded 'Android build or unit tests failed'
    New-Item -ItemType Directory -Path $distribution -Force | Out-Null
    $unsigned = Join-Path $project 'app/build/outputs/apk/release/app-release-unsigned.apk'
    $aligned = Join-Path $distribution 'aligned.apk'
    & "$buildTools/zipalign.exe" -P 16 -f 4 $unsigned $aligned
    Assert-CommandSucceeded 'Could not align the APK'

    $securePassword = Get-Content -LiteralPath $protectedPassword | ConvertTo-SecureString
    $env:POKEMON_SIGNING_PASSWORD = ([PSCredential]::new('pokemon-release', $securePassword)).GetNetworkCredential().Password
    try {
        & "$buildTools/apksigner.bat" sign --ks $keystore --ks-key-alias pokemon-release --ks-pass 'env:POKEMON_SIGNING_PASSWORD' --out $apk $aligned
        Assert-CommandSucceeded 'Could not sign the APK'
    } finally {
        Remove-Item Env:POKEMON_SIGNING_PASSWORD -ErrorAction SilentlyContinue
    }

    $certificate = & "$buildTools/apksigner.bat" verify --print-certs $apk
    Assert-CommandSucceeded 'APK signature verification failed'
    if (($certificate -join "`n") -notmatch [regex]::Escape($expectedSigner)) { throw 'The signing certificate changed.' }
    $packageLine = (& "$buildTools/aapt.exe" dump badging $apk | Select-Object -First 1)
    Assert-CommandSucceeded 'Could not inspect the signed APK'
    if ($packageLine -notmatch "name='com\.example\.pokemon' versionCode='(\d+)' versionName='(\d+(?:\.\d+){1,3})'") {
        throw 'The APK package name or version is invalid.'
    }
    $code = [int]$Matches[1]
    $name = $Matches[2]
    $tag = "v$name"
    $digest = (Get-FileHash -LiteralPath $apk -Algorithm SHA256).Hash.ToLowerInvariant()
    $metadata = [ordered]@{
        latestVersionCode = $code
        latestVersionName = $name
        message = $message
        apkSha256 = $digest
        apkSizeBytes = (Get-Item -LiteralPath $apk).Length
    }
    [IO.File]::WriteAllText($manifest, ($metadata | ConvertTo-Json) + "`n", [Text.UTF8Encoding]::new($false))
    Write-Output "$tag ($code): $apk"
    if (-not $Publish) { return }

    $releasesJson = gh release list -R $repository --limit 100 --json tagName,isDraft,isPrerelease,isLatest
    Assert-CommandSucceeded 'Could not inspect existing GitHub releases'
    $releases = $releasesJson | ConvertFrom-Json
    $existing = $releases | Where-Object { $_.tagName -eq $tag }
    if ($existing -and -not $existing.isDraft) { throw "$tag is already published." }
    if ($releases | Where-Object { $_.isLatest }) {
        $latest = Invoke-RestMethod -Uri "https://github.com/$repository/releases/latest/download/version.json" -TimeoutSec 30
        if ($code -le $latest.latestVersionCode) { throw 'versionCode must increase for each release.' }
    }
    $tagRef = "refs/tags/$tag"
    $remoteTag = git ls-remote "https://github.com/$repository.git" $tagRef
    Assert-CommandSucceeded 'Could not inspect the release tag'
    if ($remoteTag) {
        if (($remoteTag -split "\s+")[0] -ne $commit) { throw "$tag points to a different commit." }
    } else {
        git push origin "HEAD:$tagRef"
        Assert-CommandSucceeded 'Could not push the release tag'
    }
    if (-not $existing) {
        gh release create $tag $apk $manifest -R $repository --verify-tag --draft --title "POKEMON $tag" --notes-file $notes
        Assert-CommandSucceeded 'Could not upload the draft release'
    }

    $verification = Join-Path $distribution ('verify-' + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $verification | Out-Null
    gh release download $tag -R $repository --dir $verification --pattern 'pokemon.apk' --pattern 'version.json'
    Assert-CommandSucceeded 'Could not verify the draft release assets'
    if ((Get-FileHash -LiteralPath (Join-Path $verification 'pokemon.apk')).Hash.ToLowerInvariant() -ne $digest -or
        (Get-FileHash -LiteralPath (Join-Path $verification 'version.json')).Hash -ne (Get-FileHash -LiteralPath $manifest).Hash) {
        throw 'The draft release assets differ from the local signed files.'
    }
    gh release edit $tag -R $repository --draft=false --latest
    Assert-CommandSucceeded 'Could not publish the verified release'
} finally {
    Pop-Location
}
