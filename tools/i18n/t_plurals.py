# key -> lang -> forms. A string = "one|other"; Polish = "one|few|many|other". %d is the number.
P = {
'beers_count': {
    'en': '%d beer|%d beers', 'da': '%d øl|%d øl', 'de': '%d Bier|%d Biere', 'sv': '%d öl|%d öl', 'nb': '%d øl|%d øl',
    'fi': '%d olut|%d olutta', 'nl': '%d bier|%d bieren', 'fr': '%d bière|%d bières', 'es': '%d cerveza|%d cervezas',
    'it': '%d birra|%d birre', 'pl': '%d piwo|%d piwa|%d piw|%d piwa'},
'beers_word': {
    'en': 'beer|beers', 'da': 'øl|øl', 'de': 'Bier|Biere', 'sv': 'öl|öl', 'nb': 'øl|øl', 'fi': 'olut|olutta',
    'nl': 'bier|bieren', 'fr': 'bière|bières', 'es': 'cerveza|cervezas', 'it': 'birra|birre', 'pl': 'piwo|piwa|piw|piwa'},
'countries_count': {
    'en': '%d country|%d countries', 'da': '%d land|%d lande', 'de': '%d Land|%d Länder', 'sv': '%d land|%d länder',
    'nb': '%d land|%d land', 'fi': '%d maa|%d maata', 'nl': '%d land|%d landen', 'fr': '%d pays|%d pays',
    'es': '%d país|%d países', 'it': '%d paese|%d paesi', 'pl': '%d kraj|%d kraje|%d krajów|%d kraju'},
'countries_word': {
    'en': 'country|countries', 'da': 'land|lande', 'de': 'Land|Länder', 'sv': 'land|länder', 'nb': 'land|land',
    'fi': 'maa|maata', 'nl': 'land|landen', 'fr': 'pays|pays', 'es': 'país|países', 'it': 'paese|paesi',
    'pl': 'kraj|kraje|krajów|kraju'},
'tastings_count': {
    'en': '%d tasting|%d tastings', 'da': '%d smagning|%d smagninger', 'de': '%d Verkostung|%d Verkostungen',
    'sv': '%d provning|%d provningar', 'nb': '%d smaking|%d smakinger', 'fi': '%d maistelu|%d maistelua',
    'nl': '%d proeverij|%d proeverijen', 'fr': '%d dégustation|%d dégustations', 'es': '%d cata|%d catas',
    'it': '%d degustazione|%d degustazioni', 'pl': '%d degustacja|%d degustacje|%d degustacji|%d degustacji'},
'tastings_word': {
    'en': 'tasting|tastings', 'da': 'smagning|smagninger', 'de': 'Verkostung|Verkostungen', 'sv': 'provning|provningar',
    'nb': 'smaking|smakinger', 'fi': 'maistelu|maistelua', 'nl': 'proeverij|proeverijen', 'fr': 'dégustation|dégustations',
    'es': 'cata|catas', 'it': 'degustazione|degustazioni', 'pl': 'degustacja|degustacje|degustacji|degustacji'},
'breweries_count': {
    'en': '%d brewery|%d breweries', 'da': '%d bryggeri|%d bryggerier', 'de': '%d Brauerei|%d Brauereien',
    'sv': '%d bryggeri|%d bryggerier', 'nb': '%d bryggeri|%d bryggerier', 'fi': '%d panimo|%d panimoa',
    'nl': '%d brouwerij|%d brouwerijen', 'fr': '%d brasserie|%d brasseries', 'es': '%d cervecera|%d cerveceras',
    'it': '%d birrificio|%d birrifici', 'pl': '%d browar|%d browary|%d browarów|%d browaru'},
'breweries_word': {
    'en': 'brewery|breweries', 'da': 'bryggeri|bryggerier', 'de': 'Brauerei|Brauereien', 'sv': 'bryggeri|bryggerier',
    'nb': 'bryggeri|bryggerier', 'fi': 'panimo|panimoa', 'nl': 'brouwerij|brouwerijen', 'fr': 'brasserie|brasseries',
    'es': 'cervecera|cerveceras', 'it': 'birrificio|birrifici', 'pl': 'browar|browary|browarów|browaru'},
'styles_count': {
    'en': '%d style|%d styles', 'da': '%d stilart|%d stilarter', 'de': '%d Bierstil|%d Bierstile', 'sv': '%d stil|%d stilar',
    'nb': '%d stil|%d stiler', 'fi': '%d tyyli|%d tyyliä', 'nl': '%d stijl|%d stijlen', 'fr': '%d style|%d styles',
    'es': '%d estilo|%d estilos', 'it': '%d stile|%d stili', 'pl': '%d styl|%d style|%d stylów|%d stylu'},
'months_count': {
    'en': '%d month|%d months', 'da': '%d måned|%d måneder', 'de': '%d Monat|%d Monate', 'sv': '%d månad|%d månader',
    'nb': '%d måned|%d måneder', 'fi': '%d kuukausi|%d kuukautta', 'nl': '%d maand|%d maanden', 'fr': '%d mois|%d mois',
    'es': '%d mes|%d meses', 'it': '%d mese|%d mesi', 'pl': '%d miesiąc|%d miesiące|%d miesięcy|%d miesiąca'},
'active_days': {
    'en': '%d active day|%d active days', 'da': '%d aktiv dag|%d aktive dage', 'de': '%d aktiver Tag|%d aktive Tage',
    'sv': '%d aktiv dag|%d aktiva dagar', 'nb': '%d aktiv dag|%d aktive dager', 'fi': '%d aktiivinen päivä|%d aktiivista päivää',
    'nl': '%d actieve dag|%d actieve dagen', 'fr': '%d jour actif|%d jours actifs', 'es': '%d día activo|%d días activos',
    'it': '%d giorno attivo|%d giorni attivi', 'pl': '%d aktywny dzień|%d aktywne dni|%d aktywnych dni|%d aktywnego dnia'},
'places_count': {
    'en': '%d place|%d places', 'da': '%d sted|%d steder', 'de': '%d Ort|%d Orte', 'sv': '%d plats|%d platser',
    'nb': '%d sted|%d steder', 'fi': '%d paikka|%d paikkaa', 'nl': '%d plek|%d plekken', 'fr': '%d lieu|%d lieux',
    'es': '%d lugar|%d lugares', 'it': '%d luogo|%d luoghi', 'pl': '%d miejsce|%d miejsca|%d miejsc|%d miejsca'},
'points': {
    'en': '%d point|%d points', 'da': '%d point|%d point', 'de': '%d Punkt|%d Punkte', 'sv': '%d poäng|%d poäng',
    'nb': '%d poeng|%d poeng', 'fi': '%d piste|%d pistettä', 'nl': '%d punt|%d punten', 'fr': '%d point|%d points',
    'es': '%d punto|%d puntos', 'it': '%d punto|%d punti', 'pl': '%d punkt|%d punkty|%d punktów|%d punktu'},
'stars': {
    'en': '%d star|%d stars', 'da': '%d stjerne|%d stjerner', 'de': '%d Stern|%d Sterne', 'sv': '%d stjärna|%d stjärnor',
    'nb': '%d stjerne|%d stjerner', 'fi': '%d tähti|%d tähteä', 'nl': '%d ster|%d sterren', 'fr': '%d étoile|%d étoiles',
    'es': '%d estrella|%d estrellas', 'it': '%d stella|%d stelle', 'pl': '%d gwiazdka|%d gwiazdki|%d gwiazdek|%d gwiazdki'},
'times': {
    'en': '%d time|%d times', 'da': '%d gang|%d gange', 'de': '%d-mal|%d-mal', 'sv': '%d gång|%d gånger',
    'nb': '%d gang|%d ganger', 'fi': '%d kerta|%d kertaa', 'nl': '%d keer|%d keer', 'fr': '%d fois|%d fois',
    'es': '%d vez|%d veces', 'it': '%d volta|%d volte', 'pl': '%d raz|%d razy|%d razy|%d razu'},
'already_existed': {
    'en': '%d already existed|%d already existed', 'da': '%d fandtes allerede|%d fandtes allerede',
    'de': '%d war schon vorhanden|%d waren schon vorhanden', 'sv': '%d fanns redan|%d fanns redan',
    'nb': '%d fantes allerede|%d fantes allerede', 'fi': '%d oli jo olemassa|%d oli jo olemassa',
    'nl': '%d bestond al|%d bestonden al', 'fr': '%d existait déjà|%d existaient déjà', 'es': '%d ya existía|%d ya existían',
    'it': '%d esisteva già|%d esistevano già', 'pl': '%d już istniało|%d już istniały|%d już istniało|%d już istniało'},
'images_missing': {
    'en': '%d photo was missing|%d photos were missing', 'da': '%d billede manglede|%d billeder manglede',
    'de': '%d Foto fehlte|%d Fotos fehlten', 'sv': '%d bild saknades|%d bilder saknades',
    'nb': '%d bilde manglet|%d bilder manglet', 'fi': '%d kuva puuttui|%d kuvaa puuttui',
    'nl': '%d foto ontbrak|%d foto\'s ontbraken', 'fr': '%d photo manquait|%d photos manquaient',
    'es': 'faltaba %d foto|faltaban %d fotos', 'it': 'mancava %d foto|mancavano %d foto',
    'pl': 'brakowało %d zdjęcia|brakowało %d zdjęć|brakowało %d zdjęć|brakowało %d zdjęcia'},
'sync_added': {
    'en': '%d new|%d new', 'da': '%d ny|%d nye', 'de': '%d neu|%d neu', 'sv': '%d ny|%d nya', 'nb': '%d ny|%d nye',
    'fi': '%d uusi|%d uutta', 'nl': '%d nieuw|%d nieuw', 'fr': '%d nouvelle|%d nouvelles', 'es': '%d nueva|%d nuevas',
    'it': '%d nuova|%d nuove', 'pl': '%d nowe|%d nowe|%d nowych|%d nowych'},
'sync_updated': {
    'en': '%d updated|%d updated', 'da': '%d opdateret|%d opdateret', 'de': '%d aktualisiert|%d aktualisiert',
    'sv': '%d uppdaterad|%d uppdaterade', 'nb': '%d oppdatert|%d oppdatert', 'fi': '%d päivitetty|%d päivitettyä',
    'nl': '%d bijgewerkt|%d bijgewerkt', 'fr': '%d mise à jour|%d mises à jour', 'es': '%d actualizada|%d actualizadas',
    'it': '%d aggiornata|%d aggiornate', 'pl': '%d zaktualizowane|%d zaktualizowane|%d zaktualizowanych|%d zaktualizowanych'},
'sync_deleted': {
    'en': '%d deleted|%d deleted', 'da': '%d slettet|%d slettet', 'de': '%d gelöscht|%d gelöscht',
    'sv': '%d borttagen|%d borttagna', 'nb': '%d slettet|%d slettet', 'fi': '%d poistettu|%d poistettua',
    'nl': '%d verwijderd|%d verwijderd', 'fr': '%d supprimée|%d supprimées', 'es': '%d eliminada|%d eliminadas',
    'it': '%d eliminata|%d eliminate', 'pl': '%d usunięte|%d usunięte|%d usuniętych|%d usuniętych'},
}
