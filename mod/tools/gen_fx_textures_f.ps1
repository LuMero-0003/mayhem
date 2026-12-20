# 스킬 월드 이펙트 텍스처 6차(2026-12-20 연속 찌르기): 찌르기 궤적 spear_jab, 마지막 큰 찌르기 spear_pierce, 부채꼴 끝 물결 spear_wave.
# 실행: powershell -File tools/gen_fx_textures_f.ps1 (mod 폴더 기준). UTF-8 BOM 유지(PowerShell 5.1). 가산 혼합 텍스처는 RGB에 세기를 미리 곱한다.
Add-Type -AssemblyName System.Drawing
$out = Join-Path $PSScriptRoot "..\src\main\resources\assets\mayhem\textures\fx"
New-Item -ItemType Directory -Force $out | Out-Null

function Clamp01([double]$x) { [Math]::Max(0.0, [Math]::Min(1.0, $x)) }
function Lerp([double]$a, [double]$b, [double]$t) { $a + ($b - $a) * $t }
function New-Tex([int]$w, [int]$h) { New-Object System.Drawing.Bitmap($w, $h, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb) }
function Set-Px($bmp, [int]$x, [int]$y, [double]$i, [double]$r, [double]$g, [double]$b) {
	$i = Clamp01 $i
	$bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb([int](255 * $i), [int][Math]::Min(255, $r * $i), [int][Math]::Min(255, $g * $i), [int][Math]::Min(255, $b * $i)))
}
function Save-Tex($bmp, [string]$name) {
	$path = Join-Path $out $name
	$bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
	[IO.File]::WriteAllText("$path.mcmeta", "{`"texture`":{`"blur`":true,`"clamp`":true}}`n", (New-Object Text.UTF8Encoding $false))
	$bmp.Dispose()
	"generated $path"
}

# 창끝 궤적: 가로 0 = 꼬리 → 1 = 창끝(뾰족). 세로 가운데가 심지. 흰 심지 + 옅은 금빛 번짐, 꼬리는 사라진다.
function New-Spike([string]$name, [int]$w, [int]$h, [double]$glow, $glowRgb) {
	$bmp = New-Tex $w $h
	for ($x = 0; $x -lt $w; $x++) {
		$u = $x / ($w - 1)
		# 창끝으로 갈수록 가늘어지고(마지막 12%는 날 모양으로 급격히), 꼬리는 서서히 나타난다
		$half = if ($u -lt 0.88) { Lerp 0.20 0.32 ($u / 0.88) } else { 0.32 * (1 - ($u - 0.88) / 0.12) }
		$along = [Math]::Pow((Clamp01 ($u / 0.75)), 1.6)
		for ($y = 0; $y -lt $h; $y++) {
			$v = [Math]::Abs($y / ($h - 1) * 2 - 1)
			$core = if ($half -gt 0.001) { [Math]::Exp(-[Math]::Pow($v / ($half * 0.35), 2)) } else { 0 }
			$halo = if ($half -gt 0.001) { [Math]::Exp(-[Math]::Pow($v / ($half * 1.6), 2)) * $glow } else { 0 }
			$i = ($core + $halo) * $along
			$k = $core / [Math]::Max(0.001, $core + $halo)
			Set-Px $bmp $x $y $i (Lerp $glowRgb[0] 255 $k) (Lerp $glowRgb[1] 255 $k) (Lerp $glowRgb[2] 250 $k)
		}
	}
	Save-Tex $bmp $name
}

New-Spike "spear_jab.png" 512 64 0.45 @(255, 214, 140)
New-Spike "spear_pierce.png" 1024 128 0.7 @(170, 225, 255)

# 부채꼴 끝 물결: 가로 = 호(양끝 사라짐), 세로 0 안쪽 → 1 바깥 테두리.
$bmp = New-Tex 512 64
for ($x = 0; $x -lt 512; $x++) {
	$u = $x / 511
	$ends = [Math]::Sin($u * [Math]::PI)
	for ($y = 0; $y -lt 64; $y++) {
		$v = $y / 63
		$edge = [Math]::Exp(-[Math]::Pow(($v - 0.85) / 0.08, 2))
		$fill = [Math]::Pow($v, 3) * 0.35 + 0.03
		Set-Px $bmp $x $y (($edge + $fill) * $ends) 255 (Lerp 200 245 $edge) (Lerp 120 210 $edge)
	}
}
Save-Tex $bmp "spear_wave.png"
# 선명한 심지(반투명 혼합용, 2026-12-20 "반투명해서 잘 안 보임"): 색은 미리 곱하지 않고 알파만 모양. 흰 심지 → 색 테두리.
function New-SolidSpike([string]$name, [int]$w, [int]$h, $edgeRgb) {
	$bmp = New-Tex $w $h
	for ($x = 0; $x -lt $w; $x++) {
		$u = $x / ($w - 1)
		$half = if ($u -lt 0.88) { Lerp 0.30 0.5 ($u / 0.88) } else { 0.5 * (1 - ($u - 0.88) / 0.12) }
		$along = Clamp01 (($u - 0.08) / 0.5)
		for ($y = 0; $y -lt $h; $y++) {
			$v = [Math]::Abs($y / ($h - 1) * 2 - 1)
			$a = if ($half -gt 0.001) { Clamp01 ((1 - $v / $half) * 3) } else { 0 }
			$k = if ($half -gt 0.001) { Clamp01 ($v / $half) } else { 1 }
			$a = $a * $along
			$bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb([int](255 * $a), [int](Lerp 255 $edgeRgb[0] $k), [int](Lerp 255 $edgeRgb[1] $k), [int](Lerp 250 $edgeRgb[2] $k)))
		}
	}
	Save-Tex $bmp $name
}

New-SolidSpike "spear_jab_solid.png" 256 32 @(255, 190, 90)
New-SolidSpike "spear_pierce_solid.png" 512 64 @(120, 200, 255)