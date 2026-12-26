# Run with Windows PowerShell. Each character is one texel.
Add-Type -AssemblyName System.Drawing
$target = (Resolve-Path "$PSScriptRoot/../../mod/src/main/resources/assets/mayhem/textures/item").Path
$sheet = [Drawing.Bitmap]::new(1536,256)
$canvas = [Drawing.Graphics]::FromImage($sheet)
$canvas.Clear([Drawing.Color]::FromArgb(128,128,128))
$canvas.Dispose()

# Upper-right 10 x 10. Lowercase a-f mark gem facets and light effects.
$elemental = @(
'....####..'
'..###be#..'
'.#H#bcde#.'
'.#G#abde#.'
'.#GH#aef##'
'.#wGH###H#'
'..#mGHGGB#'
'.#mwBBB##.'
'#HG###....'
'GGB#......'
)
$chrono = @(
'...#####..'
'..#HHGGB#.'
'.#H##G###.'
'#H#.ba#...'
'#GGbcba#H#'
'#G#abbdGB#'
'#B##ad.#B#'
'.#BG#G#GB#'
'#HG#BBB##.'
'GGB####...'
)
$shaft = @(
'.....#HGB#......'
'....#GGB#.......'
'...#lmw#........'
'..#mmw#.........'
'.#lmw#..........'
'#HGw#...........'
'#GB#............'
'###.............'
)
function Draw-Staff($name,$head,$base,$gems,$sparks,$offset) {
    for($stage=0; $stage -lt 3; $stage++){
        $pixels = [Drawing.Bitmap]::new(16,16)
        $palette = @{}
        $keys = '#lmwHGBabcdef'
        $colors = ($base + ' ' + $gems[$stage]).Split(' ')
        for($i=0;$i -lt $colors.Count;$i++){
            $palette[$keys[$i]] = [Drawing.ColorTranslator]::FromHtml('#'+$colors[$i])
        }
        $rows = @('................')*8 + $shaft
        for($y=0;$y -lt 10;$y++){
            $rows[$y]=$rows[$y].Substring(0,6)+$head[$y]
        }
        for($y=0;$y -lt 16;$y++){
            for($x=0;$x -lt 16;$x++){
                $key=$rows[$y][$x]
                if($key -ne '.'){$pixels.SetPixel($x,$y,$palette[$key])}
            }
        }
        if($stage -eq 2){
            foreach($point in $sparks){
                $x,$y,$key=$point
                if($pixels.GetPixel($x,$y).A){throw "Spark overlaps $x $y"}
                $pixels.SetPixel($x,$y,$palette[[char]$key])
            }
        }
        $suffix=@('','_charging_0','_charging_1')[$stage]
        $pixels.Save("$target/$name$suffix.png",[Drawing.Imaging.ImageFormat]::Png)
        for($y=0;$y -lt 256;$y++){
            for($x=0;$x -lt 256;$x++){
                $color=$pixels.GetPixel(($x -shr 4),($y -shr 4))
                if($color.A){$sheet.SetPixel(256*($offset+$stage)+$x,$y,$color)}
            }
        }
        $pixels.Dispose()
    }
}
Draw-Staff elemental_staff $elemental '201821 986048 634039 38272A FFE08A E69C33 955020' @(
    'AC401B E57024 F8AB4F 9BDFEF 529DCC 315A99'
    'DF4B13 FF9720 FFE284 D6FFFF 62DCFF 368BD7'
    'FF7816 FFD448 FFFFF0 FFFFF0 A6FFFF 42CCFF'
) @(@(7,0,'b'),@(5,3,'c'),@(5,5,'b'),@(15,0,'d'),@(14,8,'e'),@(11,9,'d')) 0
Draw-Staff chrono_staff $chrono '141329 797FAF 424679 272951 FFF1BF D9B87B 91684C' @(
    '61379C 9751CB CDA0FA 49277A'
    '8841DA D682FF FBE0FF 6532BA'
    'BD69FF F8CDFF FFFFFF 9846F4'
) @(@(6,1,'b'),@(8,0,'c'),@(15,1,'c'),@(4,5,'c'),@(15,9,'b'),@(11,10,'c')) 3
$sheet.Save("$PSScriptRoot/preview.png",[Drawing.Imaging.ImageFormat]::Png)
$sheet.Dispose()
