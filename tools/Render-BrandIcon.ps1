param([string]$OutputDirectory = (Join-Path $PSScriptRoot '../docs/branding'))
Add-Type -AssemblyName System.Drawing
New-Item -ItemType Directory -Force -Path $OutputDirectory > $null
$bitmap = [Drawing.Bitmap]::new(1024,1024)
$graphics = [Drawing.Graphics]::FromImage($bitmap)
$graphics.SmoothingMode = [Drawing.Drawing2D.SmoothingMode]::AntiAlias
$graphics.Clear([Drawing.ColorTranslator]::FromHtml('#171C26'))
$graphics.ScaleTransform((1024/108),(1024/108))
$paper = [Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#F6F1E7'))
$accent = [Drawing.SolidBrush]::new([Drawing.ColorTranslator]::FromHtml('#ED794F'))
$ring = [Drawing.Drawing2D.GraphicsPath]::new([Drawing.Drawing2D.FillMode]::Alternate)
# Rounded page silhouette and inset create the zero in negative space.
$ring.AddArc(32,27,24,24,180,90); $ring.AddArc(52,27,24,24,270,90)
$ring.AddArc(52,57,24,24,0,90); $ring.AddArc(32,57,24,24,90,90); $ring.CloseFigure()
$ring.AddArc(40,35,10,10,180,90); $ring.AddArc(58,35,10,10,270,90)
$ring.AddArc(58,63,10,10,0,90); $ring.AddArc(40,63,10,10,90,90); $ring.CloseFigure()
$graphics.FillPath($paper,$ring)
$graphics.FillRectangle($paper,46,44,16,4)
$graphics.FillRectangle($paper,46,54,12,4)
$graphics.FillRectangle($accent,59,67,21,6)
$bitmap.Save((Join-Path $OutputDirectory 'zero-edition-icon.png'),[Drawing.Imaging.ImageFormat]::Png)
$ring.Dispose(); $paper.Dispose(); $accent.Dispose(); $graphics.Dispose(); $bitmap.Dispose()
