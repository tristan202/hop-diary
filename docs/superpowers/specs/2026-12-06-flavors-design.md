# Smagsnoter, "ville købe igen" og søgning på nettet med AI — design

## Hvorfor

Idéer hentet fra Humlelog (en anden ølapp, som brugeren har liggende). Til et logemøde skal det gå hurtigt at notere en smagning: at trykke på et par faste smagsord er hurtigere end at skrive noter, og et ja/nej til "ville du købe den igen?" siger noget, som stjernerne ikke gør. Øl, som hverken Open Food Facts eller Catalog.beer kender (nichebryg, lokale bryg), skal kunne udfyldes fra nettet uden at skrive det hele af.

## Mål

1. **Smagsnoter.** På hver smagning kan man vælge et vilkårligt antal af 16 faste smagsord, vist som knapper, der kan slås til og fra:
   citrus, tropisk frugt, fyrrenål, humlebitter, karamel, ristet malt, chokolade, kaffe, vanilje, syrlig, bær, krydret, blomster, brød & korn, tør, cremet.
   - Ordene oversættes til alle appens 11 sprog. Der gemmes faste nøgler (fx `citrus`, `coffee`), aldrig det oversatte ord.
   - Personlige: de hører til den enkeltes smagning, også i en fælles samling, hvor man ser de andre medlemmers noter.
2. **"Ville købe igen".** På hver smagning: to knapper *Ja* og *Nej*; ingen er valgt fra start, og et tryk på den valgte fjerner valget igen. Tre tilstande: ikke svaret, ja, nej. Gamle smagninger er "ikke svaret".
3. **Statistik** (telefon og web, samme sted som den øvrige statistik, med samme filter for samling/"hele samlingen"):
   - "Smage": de hyppigste smagsord med antal og gennemsnitlig karakter.
   - "Ville købe igen": andel ja af dem, der har svaret, med antal svar ("72 % af 25").
   - Ønsker tæller ikke med (som i resten af statistikken).
4. **Søgning på nettet med AI (kun telefonen).** En knap "Søg på nettet" i redigeringen af en øl.
   - Bruger det, der er udfyldt (stregkode, navn, bryggeri) og den AI-udbyder og nøgle, der er valgt i Indstillinger (Gemini eller Claude) — samme nøgle som etiketlæsningen.
   - Udfylder kun tomme felter (navn, bryggeri, stil, land, alkohol, IBU, størrelse); det, brugeren har skrevet, overskrives aldrig. Viser en kort besked om, hvad der blev udfyldt, eller at intet blev fundet.
   - Når en scannet stregkode ikke findes i Open Food Facts, tilbyder dialogen først "Søg på nettet" og dernæst "Fotografér etiketten" (som i dag).
   - Søgningen kører kun, når brugeren beder om det — aldrig automatisk.
   - Gemini: Google-søgning som værktøj. Claude: Anthropics web-søgning som værktøj.
   - Uden nøgle: samme besked som etiketlæsningen giver i dag.

## Ikke-mål

- Egne smagsord ud over de 16.
- Delkarakterer (aroma, smag, udseende …).
- Søgning på nettet i web-appen (den har ingen AI-nøgler).
- Sortering eller filtrering af listen efter smagsord.
- Kilder/links fra søgningen vises ikke.

## Anti-mål

- En telefon eller web-app med v2.1 må ikke gå i stykker mod den nye server, og en 2.2-klient mod en 2.1-server må ikke miste andre data (de nye felter må gerne gå tabt dér; opgradér serveren først, som ved 2.1).
- Backup og eksport må ikke miste de nye felter, og den gamle "Beer Library"-app skal stadig kunne læse en backup fra Hop Diary.
- Lord Puddis indtastning for andre (`can_proxy`) skriver fortsat kun karakteren; han kan ikke sætte andres smagsord eller "købe igen".
- Ukendte smagsnøgler (fra en nyere klient) må ikke få en ældre klient til at gå ned; de vises bare ikke.

## Tilgange

- **Valgt: faste nøgler i ét tekstfelt** på smagningen, kommasepareret (`citrus,coffee`), og `buy_again` som tal-eller-null (null = ikke svaret, 1 = ja, 0 = nej). Passer ind i de eksisterende felter, synkronisering og per-felt-dirty-sporing uden nye tabeller.
- Fravalgt: gemme de oversatte ord (to telefoner på forskellige sprog forstår ikke hinanden); en separat tabel for smagsord (for meget til 16 faste ord); "køb igen" som simpelt flueben (gamle smagninger ville tælle som "nej" og forvride andelen).
- **Søgning valgt som knap (B)**, ikke automatisk ved ukendt stregkode — brugerens valg: kvoten bruges kun, når man beder om det, og knappen virker også for øl uden stregkode.

## Sådan

- **Server:** to nye smagningsfelter i `TASTING_FIELDS`: `tags` (tekst, maks. 500 tegn) og `buy_again` (null, 0 eller 1). Nye kolonner i `tastings`; `migrate()` tilføjer dem, hvis de mangler; upgrade-SQL `build/hopdiary-upgrade-2.2.sql`. Proxy-skrivning (`can_proxy`) beholder kun `rating` (+ `date`) som i dag.
- **Telefon:** felterne på både `Beer` (samlingen *På telefonen*) og `ServerTasting`; Room-migration 6 → 7. Med i telefon-til-telefon-sync (Sync.kt), backup (LegacyBackup) og import til en fælles samling (ServerImport). Version 2.2.
- **Web:** felterne i redigering, visning på øl-siden og i statistikken; med i eksport/import (`transfer`/`legacy.js`/`importer.js`).
- **AI-søgning:** i `Vision.kt` ved siden af `readLabel`, med samme feltsæt og samme svar-parser (`parseLabel`) og fejltyper (forkert nøgle, kvote).

## Afklaringer (efter gennemlæsning)

- **2.2-telefon mod 2.1-server** *(mit valg)*: 2.1-serveren afviser ukendte felter med 400, så en push fra en 2.2-telefon fejler synligt, indtil serveren er opgraderet. Ændringerne bliver liggende som usendte og sendes, når serveren er på 2.2 — intet går tabt. Ingen versionstjek eller automatisk afstripning; README siger "opgradér serveren først" som ved 2.1. Web-appen hentes fra serveren og passer altid til den.
- **Statistikken regnes ud i klienterne** fra de synkroniserede smagninger, som i dag (`CollectionStats`/`ServerView` på telefonen, `web/js/core/stats.js`). Intet nyt endpoint.
- **Hvilke smagninger tæller:** samme valg som den øvrige statistik — "mine" eller "hele samlingen"; ved hele samlingen tæller hvert medlems egne smagsord og svar. Gennemsnitskarakteren pr. smagsord regnes kun af smagninger med karakter > 0. Listen viser de 8 hyppigste *(mit valg, som `collectionStats(top = 8)`)*.
- **Ukendte smagsnøgler bevares** *(mit valg)*: en klient slår kun de nøgler til og fra, den kender, og gemmer resten uændret, så en ældre klient ikke sletter en nyeres data. De vises ikke.
- **Rettigheder:** serveren lader allerede kun en bruger skrive sin egen smagning; `can_proxy`-skrivning fjerner stille alle felter undtagen `rating` (+ `date`), så `tags` og `buy_again` droppes uden fejl.
- **AI-søgningen** *(mit valg)*: samme modeller som etiketlæsningen (Gemini `gemini-flash-latest` med `google_search`, Claude `claude-opus-5-5` med web-søgeværktøjet). Svaret læses som fri tekst med JSON i (parseLabel tåler allerede ``` omkring), da Google-søgning ikke kan kombineres med tvunget JSON. Fejl som forkert nøgle og kvote vises som ved etiketlæsningen; andre fejl som "søgningen mislykkedes".
- **På telefonen** er én `Beer`-række én smagning, så felterne ligger direkte på `Beer`.
- **Migration:** nye kolonner får tom tekst og null; ingen udfyldning af gamle rækker.

## Overladt til bygherren

Præcis layout af smagsknapperne og "køb igen" på telefon og web, hvordan statistik-sektionerne ser ud, de præcise nøglenavne, oversættelserne på de 11 sprog, prompten til søgningen og hvordan de nye felter skrives i backup-XML'en (så længe den gamle app stadig kan læse den).
