# Shared rating and votes entered for others: key -> lang -> text. Order: en da de sv nb fi nl fr es it pl
L = ['en', 'da', 'de', 'sv', 'nb', 'fi', 'nl', 'fr', 'es', 'it', 'pl']
def row(*v): return dict(zip(L, v))

W = {
'votes': row('Votes', 'Stemmer', 'Stimmen', 'Röster', 'Stemmer', 'Äänet', 'Stemmen', 'Votes', 'Votos', 'Voti', 'Głosy'),
# "votes: 3" rather than "3 votes": no plural forms needed
'votes_n': row('votes: %1$s', 'stemmer: %1$s', 'Stimmen: %1$s', 'röster: %1$s', 'stemmer: %1$s', 'ääniä: %1$s', 'stemmen: %1$s',
    'votes : %1$s', 'votos: %1$s', 'voti: %1$s', 'głosy: %1$s'),
'no_vote': row('no vote', 'ingen stemme', 'keine Stimme', 'ingen röst', 'ingen stemme', 'ei ääntä', 'geen stem', 'pas de vote',
    'sin voto', 'nessun voto', 'brak głosu'),
'remove_vote': row('Remove vote', 'Fjern stemme', 'Stimme entfernen', 'Ta bort röst', 'Fjern stemme', 'Poista ääni', 'Stem verwijderen',
    'Retirer le vote', 'Quitar voto', 'Rimuovi voto', 'Usuń głos'),
'can_proxy': row('May enter votes for others', 'Må indtaste for andre', 'Darf für andere eintragen', 'Får registrera åt andra',
    'Kan registrere for andre', 'Saa merkitä muiden puolesta', 'Mag voor anderen invoeren', 'Peut saisir pour les autres',
    'Puede introducir por otros', 'Può inserire per altri', 'Może wpisywać za innych'),
'own_vote_above': row('Set yours under Your tasting', 'Din egen sætter du under Din smagning', 'Deine setzt du unter Deine Verkostung',
    'Din egen sätter du under Din provning', 'Din egen setter du under Din smaking', 'Omasi asetat kohdassa Sinun maistelusi',
    'Die van jou zet je bij Jouw proeverij', 'La vôtre se règle sous Votre dégustation', 'La tuya se pone en Tu cata',
    'La tua si imposta in La tua degustazione', 'Swój ustawiasz w Twoja degustacja'),
'rejected_forbidden': row('You may not enter votes for that member', 'Du må ikke indtaste for det medlem', 'Du darfst für dieses Mitglied nichts eintragen',
    'Du får inte registrera åt den medlemmen', 'Du kan ikke registrere for det medlemmet', 'Et voi merkitä tämän jäsenen puolesta',
    'Je mag niet voor dat lid invoeren', 'Vous ne pouvez pas saisir pour ce membre', 'No puedes introducir por ese miembro',
    'Non puoi inserire per quel membro', 'Nie możesz wpisywać za tego członka'),
}
P = {}
