# Appearance setting: key -> lang -> text. Order: en da de sv nb fi nl fr es it pl
L = ['en', 'da', 'de', 'sv', 'nb', 'fi', 'nl', 'fr', 'es', 'it', 'pl']
def row(*v): return dict(zip(L, v))

W = {
'appearance': row('Appearance', 'Udseende', 'Darstellung', 'Utseende', 'Utseende', 'Ulkoasu', 'Weergave', 'Apparence', 'Apariencia', 'Aspetto', 'Wygląd'),
'theme_system': row('System', 'System', 'System', 'System', 'System', 'Järjestelmä', 'Systeem', 'Système', 'Sistema', 'Sistema', 'Systemowy'),
'theme_light': row('Light', 'Lys', 'Hell', 'Ljust', 'Lyst', 'Vaalea', 'Licht', 'Clair', 'Claro', 'Chiaro', 'Jasny'),
'theme_dark': row('Dark', 'Mørk', 'Dunkel', 'Mörkt', 'Mørkt', 'Tumma', 'Donker', 'Sombre', 'Oscuro', 'Scuro', 'Ciemny'),
}
P = {}
