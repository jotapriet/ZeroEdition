$ErrorActionPreference = 'Stop'
$rows = @(
'es-pais|El País|https://feeds.elpais.com/mrss-s/pages/ep/site/elpais.com/portada|elpais.com|ES|general',
'es-mundo|El Mundo|https://e00-elmundo.uecdn.es/elmundo/rss/portada.xml|elmundo.es|ES|general',
'es-20minutos|20 Minutos|https://www.20minutos.es/rss/|20minutos.es|ES|general',
'es-eldiario|elDiario.es|https://www.eldiario.es/rss/|eldiario.es|ES|politics',
'es-rtve|RTVE|https://www.rtve.es/rss/noticias.xml|rtve.es|ES|general',
'es-bbc|BBC Mundo|https://feeds.bbci.co.uk/mundo/rss.xml|bbc.com|ES|general',
'es-xataka|Xataka|https://www.xataka.com/index.xml|xataka.com|ES|technology',
'es-genbeta|Genbeta|https://www.genbeta.com/index.xml|genbeta.com|ES|technology',
'es-microsiervos|Microsiervos|https://www.microsiervos.com/index.xml|microsiervos.com|ES|technology',
'es-vidaextra|Vida Extra|https://www.vidaextra.com/index.xml|vidaextra.com|ES|gaming',
'es-3djuegos|3DJuegos|https://www.3djuegos.com/index.xml|3djuegos.com|ES|gaming',
'es-vandal|Vandal|https://vandal.elespanol.com/xml.cgi|vandal.elespanol.com|ES|gaming',
'es-espinof|Espinof|https://www.espinof.com/index.xml|espinof.com|ES|cinema',
'es-blogcine|Blog de cine RTVE|https://www.rtve.es/rss/temas/cine.xml|rtve.es|ES|cinema',
'es-japonismo|Japonismo|https://japonismo.com/feed|japonismo.com|ES|culture',
'es-ramen|Ramen para Dos|https://ramenparados.com/feed/|ramenparados.com|ES|anime',
'es-marca|Marca|https://e00-marca.uecdn.es/rss/portada.xml|marca.com|ES|sports',
'es-as|AS|https://feeds.as.com/mrss-s/pages/as/site/as.com/portada|as.com|ES|sports',
'es-economista|El Economista|https://www.eleconomista.es/rss/rss-seleccion-ee.php|eleconomista.es|ES|economy',
'en-bbc|BBC News|https://feeds.bbci.co.uk/news/rss.xml|bbc.com|EN|general',
'en-bbc-tech|BBC Technology|https://feeds.bbci.co.uk/news/technology/rss.xml|bbc.com|EN|technology',
'en-bbc-business|BBC Business|https://feeds.bbci.co.uk/news/business/rss.xml|bbc.com|EN|economy',
'en-bbc-politics|BBC Politics|https://feeds.bbci.co.uk/news/politics/rss.xml|bbc.com|EN|politics',
'en-bbc-sport|BBC Sport|https://feeds.bbci.co.uk/sport/rss.xml|bbc.com|EN|sports',
'en-guardian|The Guardian|https://www.theguardian.com/international/rss|theguardian.com|EN|general',
'en-guardian-culture|The Guardian Culture|https://www.theguardian.com/culture/rss|theguardian.com|EN|culture',
'en-guardian-film|The Guardian Film|https://www.theguardian.com/film/rss|theguardian.com|EN|cinema',
'en-guardian-games|The Guardian Games|https://www.theguardian.com/games/rss|theguardian.com|EN|gaming',
'en-ars|Ars Technica|https://feeds.arstechnica.com/arstechnica/index|arstechnica.com|EN|technology',
'en-verge|The Verge|https://www.theverge.com/rss/index.xml|theverge.com|EN|technology',
'en-ann|Anime News Network|https://www.animenewsnetwork.com/all/rss.xml?ann-edition=us|animenewsnetwork.com|EN|anime',
'en-crunchyroll|Crunchyroll|https://www.crunchyroll.com/news/rss|crunchyroll.com|EN|anime',
'en-pitchfork|Pitchfork|https://pitchfork.com/feed/feed-news/rss|pitchfork.com|EN|music',
'es-muzikalia|Muzikalia|https://muzikalia.com/feed/|muzikalia.com|ES|music',
'en-guardian-music|The Guardian Music|https://www.theguardian.com/music/rss|theguardian.com|EN|music',
'en-stereogum|Stereogum|https://www.stereogum.com/feed/|stereogum.com|EN|music',
'es-jenesaispop|JENESAISPOP|https://jenesaispop.com/feed/|jenesaispop.com|ES|music',
'en-nme|NME Music|https://www.nme.com/news/music/feed|nme.com|EN|music',
'es-mondosonoro|MondoSonoro|https://www.mondosonoro.com/feed/|mondosonoro.com|ES|music',
'es-efeeme|EFE EME|https://www.efeeme.com/feed/|efeeme.com|ES|music',
'es-sucesos|Europa Press Sucesos|https://www.europapress.es/rss/rss.aspx?ch=00066|europapress.es|ES|crime'
)
$results = $rows | ForEach-Object -Parallel {
    $row = $_
    $p = $row.Split('|')
    try {
        $response = Invoke-WebRequest $p[2] -TimeoutSec 20 -MaximumRedirection 5 -Headers @{'User-Agent'='ZeroEdition-CatalogCheck/1.0'}
        $settings = [System.Xml.XmlReaderSettings]::new()
        $settings.DtdProcessing = [System.Xml.DtdProcessing]::Ignore
        $settings.XmlResolver = $null
        $reader = [System.Xml.XmlReader]::Create([System.IO.StringReader]::new($response.Content), $settings)
        $xml = [System.Xml.XmlDocument]::new()
        $xml.XmlResolver = $null
        $xml.Load($reader)
        $reader.Dispose()
        $root = $xml.DocumentElement.LocalName
        $items = $xml.SelectNodes("//*[local-name()='item' or local-name()='entry']").Count
        $ok = $root -in @('rss','feed','RDF') -and $items -gt 0
        [pscustomobject]@{row=$row;ok=$ok;status=[int]$response.StatusCode;root=$root;items=$items;error=$null}
    } catch { [pscustomobject]@{row=$row;ok=$false;status=0;root='';items=0;error=$_.Exception.Message} }
} -ThrottleLimit 8
$results | Sort-Object row | ConvertTo-Json -Depth 5 | Set-Content docs/feed-validation.json -Encoding utf8
$topics = @('general|General','politics|Política','sports|Deportes','culture|Cultura','gaming|Videojuegos','anime|Anime / Manga','cinema|Cine','crime|Sucesos','economy|Economía','technology|Tecnología','music|Música')
$i=0
$topicObjects = @($topics | ForEach-Object { $p=$_.Split('|'); @{id=$p[0];name=$p[1];sortOrder=$i}; $i++ })
$sources = @($results | Where-Object ok | Sort-Object row | ForEach-Object { $p=$_.row.Split('|'); @{id=$p[0];name=$p[1];feedUrl=$p[2];websiteUrl="https://$($p[3])";publisherKey=$p[3];language=$p[4];topics=@($p[5])} })
if ($sources.Count -lt 25) { throw "Catalog validation requires at least 25 working feeds; existing catalog left unchanged." }
@{version=2;topics=$topicObjects;sources=$sources} | ConvertTo-Json -Depth 6 | Set-Content app/src/main/assets/catalog/sources.json -Encoding utf8NoBOM
$results | Select-Object @{n='id';e={$_.row.Split('|')[0]}},ok,status,items,error | Format-Table -AutoSize
Write-Output "Verified sources: $($sources.Count)"
