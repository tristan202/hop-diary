# Wishlist strings: key -> lang -> text. Order: en da de sv nb fi nl fr es it pl
L = ['en', 'da', 'de', 'sv', 'nb', 'fi', 'nl', 'fr', 'es', 'it', 'pl']
def row(*v): return dict(zip(L, v))

W = {
'collection': row('Collection', 'Samling', 'Sammlung', 'Samling', 'Samling', 'Kokoelma', 'Verzameling', 'Collection', 'Colección', 'Collezione', 'Kolekcja'),
'wishlist': row('Wishlist', 'Ønskeliste', 'Wunschliste', 'Önskelista', 'Ønskeliste', 'Toivelista', 'Verlanglijst', 'Envies', 'Deseos', 'Desideri', 'Do spróbowania'),
'add_wish': row('Add wish', 'Tilføj ønske', 'Wunsch hinzufügen', 'Lägg till önskan', 'Legg til ønske', 'Lisää toive', 'Wens toevoegen', 'Ajouter une envie', 'Añadir deseo', 'Aggiungi desiderio', 'Dodaj piwo'),
'new_wish': row('New wish', 'Nyt ønske', 'Neuer Wunsch', 'Ny önskan', 'Nytt ønske', 'Uusi toive', 'Nieuwe wens', 'Nouvelle envie', 'Nuevo deseo', 'Nuovo desiderio', 'Nowe piwo do spróbowania'),
'edit_wish': row('Edit wish', 'Ret ønske', 'Wunsch bearbeiten', 'Redigera önskan', 'Rediger ønske', 'Muokkaa toivetta', 'Wens bewerken', 'Modifier l\'envie', 'Editar deseo', 'Modifica desiderio', 'Edytuj'),
'mark_tasted': row('Tasted it! Move to collection', 'Smagt! Flyt til samlingen', 'Probiert! In die Sammlung', 'Smakat! Flytta till samlingen', 'Smakt! Flytt til samlingen', 'Maistettu! Siirrä kokoelmaan', 'Geproefd! Naar verzameling', 'Goûtée ! Mettre dans la collection', '¡Probada! Pasar a la colección', 'Assaggiata! Sposta nella collezione', 'Spróbowane! Przenieś do kolekcji'),
'wishlist_empty': row(
    'Your wishlist is empty.\n\nAdd beers you want to try. When you have tasted one, open it and tap "Tasted it!" to move it to your collection.',
    'Din ønskeliste er tom.\n\nTilføj øl, du gerne vil smage. Når du har smagt en, så åbn den og tryk "Smagt!" for at flytte den til samlingen.',
    'Deine Wunschliste ist leer.\n\nFüge Biere hinzu, die du probieren möchtest. Wenn du eines probiert hast, öffne es und tippe auf „Probiert!“, um es in die Sammlung zu verschieben.',
    'Din önskelista är tom.\n\nLägg till öl du vill smaka. När du har smakat en, öppna den och tryck på ”Smakat!” för att flytta den till samlingen.',
    'Ønskelisten din er tom.\n\nLegg til øl du vil smake. Når du har smakt en, åpner du den og trykker «Smakt!» for å flytte den til samlingen.',
    'Toivelistasi on tyhjä.\n\nLisää oluita, joita haluat maistaa. Kun olet maistanut yhden, avaa se ja napauta ”Maistettu!” siirtääksesi sen kokoelmaan.',
    'Je verlanglijst is leeg.\n\nVoeg bieren toe die je wilt proeven. Heb je er een geproefd, open hem dan en tik op "Geproefd!" om hem naar je verzameling te verplaatsen.',
    'Votre liste d\'envies est vide.\n\nAjoutez les bières que vous voulez goûter. Quand vous en avez goûté une, ouvrez-la et appuyez sur « Goûtée ! » pour la mettre dans votre collection.',
    'Tu lista de deseos está vacía.\n\nAñade cervezas que quieras probar. Cuando hayas probado una, ábrela y toca «¡Probada!» para pasarla a tu colección.',
    'La tua lista dei desideri è vuota.\n\nAggiungi le birre che vuoi assaggiare. Quando ne hai assaggiata una, aprila e tocca «Assaggiata!» per spostarla nella collezione.',
    'Twoja lista jest pusta.\n\nDodaj piwa, których chcesz spróbować. Gdy już spróbujesz, otwórz piwo i dotknij „Spróbowane!”, aby przenieść je do kolekcji.'),
'on_wishlist_title': row('On your wishlist', 'På din ønskeliste', 'Auf deiner Wunschliste', 'På din önskelista', 'På ønskelisten din', 'Toivelistallasi', 'Op je verlanglijst', 'Dans vos envies', 'En tu lista de deseos', 'Nella tua lista dei desideri', 'Na twojej liście'),
'on_wishlist_text': row(
    '"%1$s" is on your wishlist. Open it to mark it as tasted.',
    '"%1$s" er på din ønskeliste. Åbn den for at markere den som smagt.',
    '„%1$s“ steht auf deiner Wunschliste. Öffne es, um es als probiert zu markieren.',
    '”%1$s” finns på din önskelista. Öppna den för att markera den som smakad.',
    '«%1$s» er på ønskelisten din. Åpne den for å merke den som smakt.',
    '”%1$s” on toivelistallasi. Avaa se merkitäksesi sen maistetuksi.',
    '"%1$s" staat op je verlanglijst. Open hem om hem als geproefd te markeren.',
    '« %1$s » est dans vos envies. Ouvrez-la pour la marquer comme goûtée.',
    '«%1$s» está en tu lista de deseos. Ábrela para marcarla como probada.',
    '«%1$s» è nella tua lista dei desideri. Aprila per segnarla come assaggiata.',
    '„%1$s” jest na twojej liście. Otwórz je, aby oznaczyć jako spróbowane.'),
}

P = {
'wishes_count': row('%d beer to try|%d beers to try', '%d øl at smage|%d øl at smage', '%d Bier zum Probieren|%d Biere zum Probieren',
    '%d öl att smaka|%d öl att smaka', '%d øl å smake|%d øl å smake', '%d maistettava olut|%d maistettavaa olutta',
    '%d bier om te proeven|%d bieren om te proeven', '%d bière à goûter|%d bières à goûter', '%d cerveza por probar|%d cervezas por probar',
    '%d birra da assaggiare|%d birre da assaggiare', '%d piwo do spróbowania|%d piwa do spróbowania|%d piw do spróbowania|%d piwa do spróbowania'),
}
