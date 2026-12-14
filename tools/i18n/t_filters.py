# List filters and the two extra sort orders: key -> lang -> text. Order: en da de sv nb fi nl fr es it pl
L = ['en', 'da', 'de', 'sv', 'nb', 'fi', 'nl', 'fr', 'es', 'it', 'pl']
def row(*v): return dict(zip(L, v))

W = {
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
}
P = {}
