# Boss raid damage probe (src/gametest/.../RaidDamageProbe.java).
# Usage: .\tools\raid_damage.ps1 <builds file> <result file> [-Parallel 4]
# Build lines: name;sword|bow|fist|none;augment,augment;seconds   ("+axe", "+off", "+offaxe" in the name change the weapons)
# Measure burning, poison and other lasting damage without -Parallel: the bots share one boss and it is credited to the last attacker.
# It swaps the GameTest entry point while running and always restores it. Do not run another Gradle task at the same time.
param(
	[Parameter(Mandatory)][string]$Builds,
	[Parameter(Mandatory)][string]$Result,
	[int]$Parallel = 1,
	# RaidSupportProbe measures healing and shields instead (its own line format, see the class)
	[string]$Probe = 'RaidDamageProbe'
)
$mod = Split-Path $PSScriptRoot -Parent
$env:RAID_BUILDS = (Resolve-Path $Builds).Path
$env:RAID_RESULT = $ExecutionContext.SessionState.Path.GetUnresolvedProviderPathFromPSPath($Result)
$env:RAID_PARALLEL = "$Parallel"
$json = Join-Path $mod 'src\gametest\resources\fabric.mod.json'
$original = [IO.File]::ReadAllText($json)
Push-Location $mod
try {
	[IO.File]::WriteAllText($json, ($original -replace '(?s)("fabric-gametest": \[).*?\]', ('$1"com.mayhem.test.' + $Probe + '"]')))
	.\gradlew.bat runGameTest --console=plain
} finally {
	[IO.File]::WriteAllText($json, $original)
	Pop-Location
	Remove-Item Env:RAID_BUILDS, Env:RAID_RESULT, Env:RAID_PARALLEL
}
