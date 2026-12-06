# Fælles karakter, stemmer for andre og automatisk placering — design

## Hvorfor

Logen smager som regel den samme øl sammen til et møde, og én person (Lord Puddi) skriver alle stemmerne ned, mest på telefonen.
Øllens samlede karakter skal være logens fælles mening, ikke den enkeltes. Samtidig skal en ny øl få sin placering uden ekstra tryk.

## Mål

1. **Fælles karakter.** En øls overordnede karakter er gennemsnittet af de afgivne stemmer (rating > 0, ikke ønsker), rundet til nærmeste halve stjerne (half up: 3,25 → 3,5; 3,74 → 3,5; 3,75 → 4).
   - Listerne (telefon og web) viser den fælles karakter som de store stjerner; linjen under viser antal stemmer og ens egen: "3 stemmer · din: 4".
   - Statistik, kort, kalender og achievements med "hele samlingen" bruger det afrundede tal.
2. **Stemmer for andre.** En ny ret, "Må indtaste for andre" (`can_proxy`), sat af administratoren pr. medlem.
   - Med retten (eller som administrator) kan man på øl-siden sætte, ændre og fjerne andre medlemmers stemme i en samling, man selv er med i, når målet også er medlem.
   - Retten giver **ikke** adgang til Administration. Kun administratorer opretter medlemmer og samlinger.
   - Serveren håndhæver retten; en ændring uden ret afvises.
3. **Øl-siden** (telefon og web) får sektionen "Stemmer": alle samlingens medlemmer med deres stjerner.
   - Med retten: tryk på stjernerne ud for et andet medlem sætter stemmen med det samme (sendes ved næste synkronisering); "Fjern" sletter den.
   - Ens egen række i listen er kun visning: ens egen stemme sættes i "Din smagning" som i dag.
   - En stemme oprettet for en anden får kun `rating` og dagens dato; resten forbliver tomt, og medlemmet kan selv udfylde det.
   - Uden retten: listen er kun visning.
4. **Automatisk placering (kun telefonen).** Når man åbner en *ny* øl (ikke ønske, og stedet er tomt), henter appen selv placeringen, som knappen gør i dag. Har appen ikke tilladelsen, spørger den én gang via systemets dialog. Fejl ved den automatiske hentning vises ikke som besked; knappen virker som før.

## Ikke-mål

- Ingen ændring af ens egen smagnings felter eller af de delte øl-fakta.
- Ingen "stemmer for andre" i samlingen *På telefonen*.
- Sortering efter karakter ændres ikke.
- Web-appen får ikke automatisk placering.

## Anti-mål

- Telefoner med v2.0 må ikke gå i stykker mod den nye server: `user_id` i en push er valgfri og betyder "mig", når den mangler.
- En stemme, Lord Puddi indtaster offline, må ikke gå tabt eller overskrive medlemmets egne noter.

## Tilgange

Én fornuftig vej, valgt i samtalen:
- **Valgt: ny ret `can_proxy`** på brugeren. Lord Puddi bliver ikke administrator.
- Fravalgt: kun administratorer (giver Lord Puddi Administration, som brugeren ikke vil); alle medlemmer (alle kan ændre alles stemmer).

## Sådan

- **Database:** `users.can_proxy INT NOT NULL DEFAULT 0`. `migrate()` tilføjer kolonnen, hvis den mangler. Den kørende server opgraderes med én `ALTER TABLE`-linje i phpMyAdmin (`build/hopdiary-upgrade-2.1.sql`).
- **API:** `me`/`login` returnerer `can_proxy`; `admin/users` viser og `admin/user` sætter den. Push af en smagning accepterer `user_id`; afvisning `{beer_uid, user_id, reason: "forbidden"}`.
- **Telefon:** `ServerTasting` har allerede `userId` i nøglen og per-felt dirty-sporing, så en stemme for en anden er en lokal række med `userId = målet`, sendt med `user_id`. Version 2.1.
- **Afrunding** ét sted pr. klient: `roundHalf(x) = round(x*2)/2`.

## Overladt til bygherren

Præcis layout af sektionen "Stemmer", ordlyd på de 11 sprog, og hvordan web-appens stjernevælger genbruges.
