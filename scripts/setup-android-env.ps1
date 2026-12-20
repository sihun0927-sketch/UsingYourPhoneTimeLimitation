# 안드로이드 빌드 환경을 설치한다. 사용법은 README.md에 있다.
# Windows PowerShell 5.1에서 돌아야 하고, 한글 때문에 이 파일은 UTF-8 BOM으로 저장한다.

$ErrorActionPreference = 'Stop'

# ---- 설치할 버전 ----
$JdkWingetId = 'EclipseAdoptium.Temurin.21.JDK'

# 압축 파일 이름과 SHA-1의 출처: https://dl.google.com/android/repository/repository2-3.xml
$ToolsVersion = '24.0'
$ToolsArchive = 'commandlinetools-win-17093898_latest.zip'
$ToolsSha1 = '967ec3b35648fec8bb5720e2745b04073767a1ce'

# 플랫폼과 빌드 도구는 경로가 버전을 정한다. platform-tools는 저장소에 최신 버전 하나만 있어 버전을 고정할 수 없다.
$SdkPackages = @('platform-tools', 'platforms/android-37.0', 'build-tools/37.0.0')
# ---------------------

$RepositoryUrl = 'https://dl.google.com/android/repository'
$LicenseUrl = 'https://developer.android.com/studio/terms'
$SdkRoot = Join-Path $env:LOCALAPPDATA 'Android\Sdk'

# ---- 사용자 환경 변수 ----

# PATH의 %USERPROFILE% 같은 표기를 펼치지 않은 원문으로 읽고 쓰려고 레지스트리를 직접 다룬다.
# [Environment]::SetEnvironmentVariable로 PATH를 쓰면 그 표기가 사라진다.
function Get-UserVariable([string]$Name) {
    $key = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment')
    try {
        return $key.GetValue($Name, $null, [Microsoft.Win32.RegistryValueOptions]::DoNotExpandEnvironmentNames)
    } finally {
        $key.Close()
    }
}

function Set-UserVariable([string]$Name, [string]$Value) {
    $key = [Microsoft.Win32.Registry]::CurrentUser.OpenSubKey('Environment', $true)
    try {
        $kind = [Microsoft.Win32.RegistryValueKind]::ExpandString
        if ($key.GetValueNames() -contains $Name) { $kind = $key.GetValueKind($Name) }
        $key.SetValue($Name, $Value, $kind)
    } finally {
        $key.Close()
    }
    # 없는 변수를 지우는 호출은 값을 바꾸지 않고, 환경 변수가 바뀌었다는 알림만 Windows에 보낸다.
    [Environment]::SetEnvironmentVariable('SETUP_ANDROID_ENV_NOTIFY', $null, 'User')
}

function Test-PathEntry([string]$PathValue, [string]$Folder) {
    foreach ($entry in $PathValue.Split(';')) {
        $expanded = [Environment]::ExpandEnvironmentVariables($entry.Trim().Trim('"'))
        if ($expanded.TrimEnd('\') -eq $Folder.TrimEnd('\')) { return $true }
    }
    return $false
}

function Add-PathEntry([string]$PathValue, [string]$Folder) {
    if (Test-PathEntry $PathValue $Folder) { return $PathValue }
    if ($PathValue -and -not $PathValue.EndsWith(';')) { $PathValue += ';' }
    return $PathValue + $Folder
}

function Set-AndroidHome {
    $current = Get-UserVariable 'ANDROID_HOME'
    if ($current -and [Environment]::ExpandEnvironmentVariables($current).TrimEnd('\') -eq $SdkRoot) {
        Write-Host "ANDROID_HOME: 이미 설정됨 ($current)"
    } else {
        Set-UserVariable 'ANDROID_HOME' $SdkRoot
        Write-Host "ANDROID_HOME: $SdkRoot 로 설정함 (이전 값: '$current')"
    }
    $env:ANDROID_HOME = $SdkRoot
}

function Add-PlatformToolsToPath {
    $folder = Join-Path $SdkRoot 'platform-tools'
    $current = [string](Get-UserVariable 'Path')
    if (Test-PathEntry $current $folder) {
        Write-Host "사용자 PATH의 platform-tools: 이미 설정됨"
    } else {
        Set-UserVariable 'Path' (Add-PathEntry $current $folder)
        Write-Host "사용자 PATH에 추가함: $folder"
    }
    $env:Path = Add-PathEntry $env:Path $folder
}

# 방금 설치한 JDK를 이 실행에서도 찾도록, 저장된 PATH에만 있는 항목을 현재 프로세스에 더한다.
function Update-ProcessPath {
    foreach ($scope in 'Machine', 'User') {
        foreach ($entry in ([string][Environment]::GetEnvironmentVariable('Path', $scope)).Split(';')) {
            if ($entry.Trim()) { $env:Path = Add-PathEntry $env:Path $entry.Trim() }
        }
    }
}

# ---- 설치 ----

function Install-Jdk {
    if (-not (Get-Command winget -ErrorAction SilentlyContinue)) {
        throw 'winget이 없다. Microsoft Store에서 "앱 설치 관리자"를 설치한 뒤 다시 실행한다.'
    }
    winget list --id $JdkWingetId --exact --source winget | Out-Null
    $notInstalled = -1978335212 # winget의 "일치하는 패키지 없음"
    if ($LASTEXITCODE -eq 0) {
        Write-Host "JDK ($JdkWingetId): 이미 설치됨"
        return
    }
    if ($LASTEXITCODE -ne $notInstalled) { throw "winget list가 실패했다 (종료 코드 $LASTEXITCODE)." }

    Write-Host "JDK ($JdkWingetId): 설치한다"
    winget install --id $JdkWingetId --exact --source winget | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "JDK 설치가 실패했다 (종료 코드 $LASTEXITCODE)." }
    Update-ProcessPath
}

function Test-SdkComponent([string]$RelativePath) {
    return Test-Path -LiteralPath (Join-Path $SdkRoot "$RelativePath\source.properties")
}

# 'android sdk install'은 묻지 않고 라이선스 동의 기록까지 만든다. 그래서 동의는 여기서 받는다.
function Confirm-SdkLicense {
    Write-Host ''
    Write-Host 'Android SDK를 설치하려면 Android SDK 라이선스 계약에 동의해야 한다.'
    Write-Host "계약 전문: $LicenseUrl"
    $answer = Read-Host '계약을 읽었고 동의하면 y를 입력한다 (그 밖의 입력은 거절)'
    return $answer.Trim() -eq 'y'
}

function Install-CommandLineTools {
    $work = Join-Path $SdkRoot ('.setup-' + [guid]::NewGuid().ToString('N'))
    New-Item -ItemType Directory -Path $work -Force | Out-Null
    try {
        $zip = Join-Path $work $ToolsArchive
        Write-Host "명령줄 도구 ${ToolsVersion}: 내려받는다 ($RepositoryUrl/$ToolsArchive)"
        $ProgressPreference = 'SilentlyContinue' # 5.1의 진행률 표시는 내려받기를 크게 늦춘다
        [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
        Invoke-WebRequest -Uri "$RepositoryUrl/$ToolsArchive" -OutFile $zip -UseBasicParsing

        $actual = (Get-FileHash -LiteralPath $zip -Algorithm SHA1).Hash
        if ($actual -ne $ToolsSha1) {
            throw "체크섬이 맞지 않아 압축을 풀지 않았다. 기대: $ToolsSha1, 실제: $actual"
        }
        Write-Host '명령줄 도구: 체크섬 일치, 압축을 푼다'

        Add-Type -AssemblyName System.IO.Compression.FileSystem
        [IO.Compression.ZipFile]::ExtractToDirectory($zip, (Join-Path $work 'out'))
        New-Item -ItemType Directory -Path (Join-Path $SdkRoot 'cmdline-tools') -Force | Out-Null
        Move-Item -LiteralPath (Join-Path $work 'out\cmdline-tools') -Destination (Join-Path $SdkRoot 'cmdline-tools\latest')
    } finally {
        Remove-Item -LiteralPath $work -Recurse -Force
    }
}

function Install-SdkPackages([string[]]$Packages) {
    $android = Join-Path $SdkRoot 'cmdline-tools\latest\bin\android.exe'
    if (-not (Test-Path -LiteralPath $android)) {
        throw "$android 가 없다. 설치된 명령줄 도구가 오래된 버전이다. cmdline-tools\latest 폴더를 지우고 다시 실행한다."
    }
    Write-Host "SDK 패키지를 설치한다: $($Packages -join ', ')"
    & $android --no-metrics "--sdk=$SdkRoot" sdk install @Packages | Out-Host
    if ($LASTEXITCODE -ne 0) { throw "SDK 패키지 설치가 실패했다 (종료 코드 $LASTEXITCODE)." }
    # 'android sdk install'은 패키지를 찾지 못해도 종료 코드 0을 돌려주므로 결과를 직접 확인한다.
    foreach ($package in $Packages) {
        if (-not (Test-SdkComponent $package)) { throw "${package}가 설치되지 않았다." }
    }
}

# 라이선스를 거절하면 $false를 돌려준다.
function Install-AndroidSdk {
    $needTools = -not (Test-SdkComponent 'cmdline-tools\latest')
    if (-not $needTools) { Write-Host '명령줄 도구: 이미 설치됨' }

    $missing = @()
    foreach ($package in $SdkPackages) {
        if (Test-SdkComponent $package) {
            Write-Host "${package}: 이미 설치됨"
        } else {
            $missing += $package
        }
    }
    if (-not $needTools -and $missing.Count -eq 0) { return $true }

    # 명령줄 도구도 같은 라이선스를 따르므로 내려받기 전에 묻는다.
    if (-not (Confirm-SdkLicense)) { return $false }
    if ($needTools) { Install-CommandLineTools }
    if ($missing.Count -gt 0) { Install-SdkPackages $missing }
    return $true
}

function Invoke-Setup {
    Install-Jdk
    if (-not (Install-AndroidSdk)) {
        throw '라이선스에 동의하지 않아 Android SDK를 설치하지 않았다.'
    }
    Set-AndroidHome
    Add-PlatformToolsToPath

    Write-Host ''
    Write-Host '> java -version'
    java -version
    if ($LASTEXITCODE -ne 0) { throw 'java -version이 실패했다.' }
    Write-Host '> adb version'
    adb version | Out-Host
    if ($LASTEXITCODE -ne 0) { throw 'adb version이 실패했다.' }

    Write-Host ''
    Write-Host '끝났다. 터미널과 Orca를 다시 연다. 환경 변수는 새로 시작한 프로그램에만 적용된다.'
}

# 점으로 불러오면(. .\setup-android-env.ps1) 함수만 정의하고 설치는 하지 않는다. 일부만 시험할 때 쓴다.
if ($MyInvocation.InvocationName -ne '.') {
    try {
        Invoke-Setup
    } catch {
        Write-Host "오류: $($_.Exception.Message)" -ForegroundColor Red
        exit 1
    }
}
