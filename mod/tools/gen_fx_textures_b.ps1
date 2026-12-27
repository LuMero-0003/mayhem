# 스킬 월드 이펙트 텍스처 2차(2026-12-13 새 스킬: 눈보라·빙결 지대·메테오·음파 폭발·치유의 종·신성의 의지·시간 역행·갈고리).
# 기존 텍스처(gen_fx_textures.ps1)는 다시 만들지 않는다. 실행: powershell -File tools/gen_fx_textures_b.ps1 (mod 폴더 기준)
# UTF-8 BOM 유지(PowerShell 5.1). 가산 혼합 텍스처는 RGB에 세기를 미리 곱한다.
Add-Type -AssemblyName System.Drawing
$out = Join-Path $PSScriptRoot "..\src\main\resources\assets\mayhem\textures\fx"
New-Item -ItemType Directory -Force $out | Out-Null
$TAU = [Math]::PI * 2

function Clamp01([double]$x) { [Math]::Max(0.0, [Math]::Min(1.0, $x)) }
function Lerp([double]$a, [double]$b, [double]$t) { $a + ($b - $a) * $t }
function New-Tex([int]$w, [int]$h) { New-Object System.Drawing.Bitmap($w, $h, [System.Drawing.Imaging.PixelFormat]::Format32bppArgb) }
function Set-Px($bmp, [int]$x, [int]$y, [double]$i, [double]$r, [double]$g, [double]$b, [bool]$premul) {
	$i = Clamp01 $i
	if ($premul) { $r *= $i; $g *= $i; $b *= $i }
	$bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb([int](255 * $i), [int][Math]::Min(255, $r), [int][Math]::Min(255, $g), [int][Math]::Min(255, $b)))
}
function Save-Tex($bmp, [string]$name, [bool]$clamp = $false) {
	$path = Join-Path $out $name
	$bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png)
	$meta = if ($clamp) { "{`"texture`":{`"blur`":true,`"clamp`":true}}" } else { "{`"texture`":{`"blur`":true}}" }
	[IO.File]::WriteAllText("$path.mcmeta", $meta + "`n", (New-Object Text.UTF8Encoding $false))
	$bmp.Dispose()
	"generated $path"
}

# 고리 텍스처 공통: 가로 = 둘레(이음새 없음), 세로 = 0 안쪽(꼬리) → 1 바깥(앞쪽 테두리). 가산 혼합.
function New-Ring([string]$name, $edgeRgb, $trailRgb, [int]$waves) {
	$bmp = New-Tex 512 48
	for ($x = 0; $x -lt 512; $x++) {
		$u = $x / 512
		for ($y = 0; $y -lt 48; $y++) {
			$v = $y / 47
			$edge = [Math]::Exp(-[Math]::Pow(($v - 0.86) / 0.07, 2))
			$trail = [Math]::Pow($v, 2.0) * 0.5 * (0.7 + 0.3 * [Math]::Sin($u * $TAU * $waves + $v * 6))
			$i = Clamp01 ($edge + $trail + 0.04)
			$k = $edge / [Math]::Max(0.001, $edge + $trail)
			Set-Px $bmp $x $y $i (Lerp $trailRgb[0] $edgeRgb[0] $k) (Lerp $trailRgb[1] $edgeRgb[1] $k) (Lerp $trailRgb[2] $edgeRgb[2] $k) $true
		}
	}
	Save-Tex $bmp $name
}

New-Ring "frost_ring.png" @(235, 252, 255) @(90, 190, 255) 20
New-Ring "sonic_ring.png" @(200, 255, 250) @(20, 120, 140) 32
New-Ring "gold_ring.png" @(255, 248, 200) @(255, 180, 40) 16

# --- divine_shell.png (신성의 의지 보호막): 가로 = 둘레, 세로 = 위→아래. 금빛 육각 격자 + 옅은 막. 가산 혼합.
$bmp = New-Tex 256 128
for ($x = 0; $x -lt 256; $x++) {
	for ($y = 0; $y -lt 128; $y++) {
		$u = $x / 256 * 24; $v = $y / 128 * 12
		$row = [Math]::Floor($v)
		$uu = $u + ($row % 2) * 0.5
		$cx = $uu - [Math]::Floor($uu) - 0.5; $cy = $v - $row - 0.5
		$hex = [Math]::Max([Math]::Abs($cx) * 1.15 + [Math]::Abs($cy) * 0.6, [Math]::Abs($cy) * 1.2)
		$line = [Math]::Exp(-[Math]::Pow(($hex - 0.55) / 0.05, 2))
		$i = Clamp01 ($line * 0.9 + 0.12)
		Set-Px $bmp $x $y $i 255 (Lerp 190 245 $line) (Lerp 60 170 $line) $true
	}
}
Save-Tex $bmp "divine_shell.png"

# --- grapple_rope.png (갈고리 밧줄): 가로 = 폭, 세로 = 길이(반복). 꼬인 갈색 밧줄. 불투명 부분만(컷아웃).
$bmp = New-Tex 16 64
for ($x = 0; $x -lt 16; $x++) {
	for ($y = 0; $y -lt 64; $y++) {
		if ($x -lt 4 -or $x -gt 11) { $bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(0, 0, 0, 0)); continue }
		$twist = [Math]::Sin(($x + $y * 0.9) * 0.9)
		$shade = 0.75 + 0.25 * $twist - [Math]::Abs($x - 7.5) * 0.04
		$bmp.SetPixel($x, $y, [System.Drawing.Color]::FromArgb(255, [int](150 * $shade), [int](108 * $shade), [int](62 * $shade)))
	}
}
$path = Join-Path $out "grapple_rope.png"; $bmp.Save($path, [System.Drawing.Imaging.ImageFormat]::Png); $bmp.Dispose(); "generated $path"
