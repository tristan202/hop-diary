# List filters, sort orders, AI limit, scanning and import notes: key -> lang -> text. Order: en da de sv nb fi nl fr es it pl
L = ['en', 'da', 'de', 'sv', 'nb', 'fi', 'nl', 'fr', 'es', 'it', 'pl']
def row(*v): return dict(zip(L, v))

W = {
'shown_of': row('%1$s of %2$s', '%1$s af %2$s', '%1$s von %2$s', '%1$s av %2$s', '%1$s av %2$s', '%1$s / %2$s', '%1$s van %2$s', '%1$s sur %2$s', '%1$s de %2$s', '%1$s di %2$s', '%1$s z %2$s'),
'sort_strongest': row('Strongest', 'Stærkeste', 'Stärkste', 'Starkaste', 'Sterkeste', 'Vahvimmat', 'Sterkste', 'Plus fortes', 'Más fuertes',
    'Più forti', 'Najmocniejsze'),
'sort_most': row('Most tasted', 'Flest smagt', 'Am häufigsten', 'Mest provade', 'Mest smakt', 'Eniten maistetut', 'Meest geproefd',
    'Plus goûtées', 'Más probadas', 'Più assaggiate', 'Najczęściej'),
'filter_all': row('All', 'Alle', 'Alle', 'Alla', 'Alle', 'Kaikki', 'Alle', 'Toutes', 'Todas', 'Tutte', 'Wszystkie'),
'clear_filters': row('Clear filters', 'Ryd filtre', 'Filter löschen', 'Rensa filter', 'Fjern filtre', 'Tyhjennä suodattimet',
    'Filters wissen', 'Effacer les filtres', 'Borrar filtros', 'Cancella filtri', 'Wyczyść filtry'),
'ai_daily_limit': row("Today's limit for AI lookups on the server is reached. Try again tomorrow.",
    'Dagens grænse for AI-opslag på serveren er nået. Prøv igen i morgen.',
    'Das heutige Limit für KI-Abfragen auf dem Server ist erreicht. Versuche es morgen wieder.',
    'Dagens gräns för AI-sökningar på servern är nådd. Försök igen i morgon.',
    'Dagens grense for AI-oppslag på serveren er nådd. Prøv igjen i morgen.',
    'Palvelimen päivittäinen tekoälyhakujen raja on täynnä. Yritä huomenna uudelleen.',
    'De daglimiet voor AI-zoekopdrachten op de server is bereikt. Probeer het morgen opnieuw.',
    "La limite quotidienne de recherches IA sur le serveur est atteinte. Réessayez demain.",
    'Se ha alcanzado el límite diario de búsquedas con IA en el servidor. Inténtalo mañana.',
    'Il limite giornaliero di ricerche IA sul server è stato raggiunto. Riprova domani.',
    'Dzienny limit wyszukiwań AI na serwerze został osiągnięty. Spróbuj jutro.'),
'scan_nothing': row('No barcode found in the photo', 'Fandt ingen stregkode på billedet', 'Kein Strichcode auf dem Foto gefunden',
    'Hittade ingen streckkod på bilden', 'Fant ingen strekkode på bildet', 'Kuvasta ei löytynyt viivakoodia', 'Geen barcode gevonden op de foto',
    'Aucun code-barres trouvé sur la photo', 'No se encontró ningún código de barras en la foto', 'Nessun codice a barre trovato nella foto',
    'Nie znaleziono kodu kreskowego na zdjęciu'),
'import_cut': row('Shortened to fit: %1$s', 'Forkortet for at passe: %1$s', 'Gekürzt, damit es passt: %1$s', 'Förkortat för att få plats: %1$s',
    'Forkortet for å passe: %1$s', 'Lyhennetty mahtumaan: %1$s', 'Ingekort zodat het past: %1$s', 'Raccourci pour tenir : %1$s',
    'Acortado para que quepa: %1$s', 'Accorciato per starci: %1$s', 'Skrócono, aby się zmieściło: %1$s'),
'import_photos': row('Photos to add: %1$s', 'Billeder, der tilføjes: %1$s', 'Hinzuzufügende Fotos: %1$s', 'Bilder att lägga till: %1$s',
    'Bilder som legges til: %1$s', 'Lisättäviä kuvia: %1$s', "Toe te voegen foto's: %1$s", 'Photos à ajouter : %1$s',
    'Fotos que se añadirán: %1$s', 'Foto da aggiungere: %1$s', 'Zdjęcia do dodania: %1$s'),
}
P = {}
