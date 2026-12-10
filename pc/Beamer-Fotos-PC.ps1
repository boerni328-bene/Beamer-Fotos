# Beamer-Fotos PC: Fotos und Videos vom Handy per QR-Code in einen Ordner auf dem PC oder USB-Stick kopieren.
# Start: Doppelklick auf „Beamer-Fotos PC starten.cmd“. Dieses Fenster schließen beendet das Programm.
$ErrorActionPreference = "Stop"
$here = Split-Path -Parent $MyInvocation.MyCommand.Path
$Host.UI.RawUI.WindowTitle = "Beamer-Fotos PC"
try {
    if (-not ("PcServer" -as [type])) {
        $code = [IO.File]::ReadAllText((Join-Path $here "PcServer.cs"), [Text.Encoding]::UTF8)
        Add-Type -TypeDefinition $code -ReferencedAssemblies "System.Windows.Forms", "System.Drawing"
    }
    $server = New-Object PcServer
    $server.WebDir = Join-Path $here "web"
    $server.Start()
} catch {
    Write-Host "Start nicht möglich: $($_.Exception.Message)" -ForegroundColor Red
    Read-Host "Enter beendet"
    exit 1
}

$local = "http://localhost:$($server.Port)/"
Write-Host ""
Write-Host "  Beamer-Fotos PC läuft." -ForegroundColor Yellow
Write-Host "  Seite am PC:      $local"
Write-Host "  Adresse fürs Handy: $($server.PhoneUrl())"
Write-Host "  Zielordner:       $($server.Folder)"
Write-Host ""
Write-Host "  Falls Windows nach der Firewall fragt: „Private Netzwerke“ zulassen."
Write-Host "  Dieses Fenster schließen beendet das Programm."
Start-Process $local
while ($true) { Start-Sleep -Seconds 3600 }
