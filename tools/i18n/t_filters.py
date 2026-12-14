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
}
P = {}
