# Tasted privately or with the lodge: key -> lang -> text. Order: en da de sv nb fi nl fr es it pl
L = ['en', 'da', 'de', 'sv', 'nb', 'fi', 'nl', 'fr', 'es', 'it', 'pl']
def row(*v): return dict(zip(L, v))

W = {
'occasion': row('Tasted', 'Smagt', 'Verkostet', 'Provad', 'Smakt', 'Maistettu', 'Geproefd', 'Dégustée', 'Probada', 'Assaggiata', 'Degustacja'),
'occasion_private': row('Privately', 'Privat', 'Privat', 'Privat', 'Privat', 'Yksityisesti', 'Privé', 'En privé', 'En privado', 'In privato', 'Prywatnie'),
'occasion_lodge': row('With the lodge', 'Loge', 'Loge', 'Loge', 'Losje', 'Loosissa', 'Loge', 'En loge', 'En la logia', 'In loggia', 'W loży'),
'occasion_by_place': row('Private or lodge, by place', 'Privat eller loge efter sted', 'Privat oder Loge nach Ort', 'Privat eller loge efter plats',
    'Privat eller losje etter sted', 'Yksityinen tai loosi paikan mukaan', 'Privé of loge per plek', 'Privé ou loge par lieu',
    'Privado o logia por lugar', 'Privato o loggia per luogo', 'Prywatnie lub w loży według miejsca'),
'occasion_by_place_text': row(
    'Mark all the beers you have tasted at a place in one go. Only your own tastings change, and you can correct each beer afterwards.',
    'Markér alle de øl, du har smagt et sted, på én gang. Kun dine egne smagninger ændres, og du kan rette den enkelte øl bagefter.',
    'Markiere alle Biere, die du an einem Ort verkostet hast, auf einmal. Nur deine eigenen Verkostungen ändern sich, und du kannst jedes Bier danach korrigieren.',
    'Markera alla öl du har provat på en plats på en gång. Bara dina egna provningar ändras, och du kan rätta varje öl efteråt.',
    'Marker alle ølene du har smakt på et sted, på én gang. Bare dine egne smakinger endres, og du kan rette hver øl etterpå.',
    'Merkitse kerralla kaikki yhdessä paikassa maistamasi oluet. Vain omat maistelusi muuttuvat, ja voit korjata yksittäisen oluen jälkikäteen.',
    'Markeer alle bieren die je op een plek hebt geproefd in één keer. Alleen je eigen proeverijen veranderen, en je kunt elk bier daarna corrigeren.',
    'Marquez en une fois toutes les bières dégustées dans un lieu. Seules vos propres dégustations changent, et vous pouvez corriger chaque bière ensuite.',
    'Marca de una vez todas las cervezas que has probado en un lugar. Solo cambian tus propias catas y después puedes corregir cada cerveza.',
    'Segna in una volta tutte le birre assaggiate in un luogo. Cambiano solo i tuoi assaggi e puoi correggere ogni birra in seguito.',
    'Oznacz naraz wszystkie piwa degustowane w danym miejscu. Zmieniają się tylko twoje degustacje, a każde piwo możesz potem poprawić.'),
'occasion_change': row('Beers from here already marked otherwise, which will change: %1$s', 'Øl herfra, der er markeret anderledes og bliver ændret: %1$s',
    'Anders markierte Biere von hier, die geändert werden: %1$s', 'Öl härifrån som är märkta annorlunda och ändras: %1$s',
    'Øl herfra som er merket annerledes og blir endret: %1$s', 'Täältä toisin merkityt oluet, jotka muuttuvat: %1$s',
    'Bieren van hier die anders gemarkeerd zijn en veranderen: %1$s', "Bières d'ici marquées autrement, qui seront modifiées : %1$s",
    'Cervezas de aquí marcadas de otra forma que cambiarán: %1$s', 'Birre di qui segnate diversamente, che cambieranno: %1$s',
    'Piwa stąd oznaczone inaczej, które się zmienią: %1$s'),
'no_place': row('No place', 'Uden sted', 'Ohne Ort', 'Ingen plats', 'Uten sted', 'Ei paikkaa', 'Geen plek', 'Sans lieu', 'Sin lugar', 'Senza luogo', 'Bez miejsca'),
}
P = {}
