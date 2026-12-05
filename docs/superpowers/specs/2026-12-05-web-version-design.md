# Hop Diary på nettet: fælles samlinger, web-app og server-synk

Dato: 2026-12-05. Status: klar til godkendelse.

## Hvorfor

Hop Diary bruges af Magnum Opus-logen. Logen vil have **én fælles samling**, som alle medlemmer kan se og bidrage til fra både telefon og browser, og hvor **hvert medlem giver sin egen bedømmelse**. Lord Puddi har også **sin egen samling** ved siden af. I dag ligger hver telefons samling for sig, og den eneste deling er en backup-fil, som én telefon ad gangen kan skrive til. Det dur ikke til en hel loge.

Succes: et medlem smager en øl på en bar, skriver sin bedømmelse på telefonen, og de andre ser øllen og bedømmelsen på deres telefon eller på hjemmesiden lidt senere. Ingen øl bliver dobbelte, og ingens bedømmelse overskriver en andens.

## Mål

- En **web-app** på brugerens eget webhotel (PHP + MySQL), som kan det samme som telefonen for samlingen: liste og søgning, se og rette øl, egen smagning, billeder, statistik, kort, kalender, achievements, ønskeliste, import og eksport.
- En **server** (PHP-API + MySQL), som web og telefon begge taler med. Den er den fælles sandhed.
- **Samlinger med medlemmer**: logens fælles samling, Puddis egen, og flere senere uden ny kode.
- **Login** pr. medlem. En administrator opretter medlemmer og samlinger og bestemmer, hvem der er med i hvad.
- **Telefonen synkroniserer med serveren** og virker stadig uden net. Ændringer sendes, når der er forbindelse.
- **Import/eksport** i Beer Library-formatet (`_BeersDatabase.xml` i zip med billeder) fra både web og telefon, så intet låses inde.

## Ikke-mål (denne omgang)

- Stregkodescanning og "Læs etiket" i browseren. Det klarer telefonen. Catalog.beer-opslag på web kan komme senere.
- Offentlig tilmelding. Medlemmer oprettes af administratoren.
- Samtidig redigering i realtid (live-opdatering mens to har samme øl åben). Synk sker ved åbning, ved gem og periodisk.
- Google Play eller en app-butik. Udgivelse forbliver GitHub-releases.

## Anti-mål (ville være en fiasko, selv hvis det teknisk virker)

- At et medlems bedømmelse eller noter kan overskrives af et andet medlem.
- At data går tabt, fordi to enheder gemmer samtidig, eller fordi en telefon har været offline længe.
- At billeder eller samlinger kan ses af folk uden login, eller af medlemmer der ikke er med i samlingen.
- At brugeren skal give mig (Claude) sine adgangskoder til webhotellet. Brugeren uploader selv.
- At den nuværende telefon-app holder op med at virke for nogen uden server (appen er offentlig på GitHub).

## Begrænsninger

- Webhotel med PHP og MySQL. Ingen Node, ingen baggrundsprocesser, ingen cron forudsat. Alt kører i almindelige PHP-forespørgsler.
- Upload sker med FTP/SFTP eller webhotellets filhåndtering. Opsætning skal kunne klares uden kommandolinje på serveren.
- Hosting: `sideneksistererikke.dk` (Apache med HTTPS, DNS hos dns-123.net), i en undermappe. *(Claudes valg)* `https://sideneksistererikke.dk/hopdiary/`. Alle adresser er relative, så mappen kan omdøbes.
- *(Claudes valg, for at tåle et ukendt webhotel)* Kræver PHP 8.1+ og MySQL 5.7+ eller MariaDB 10.3+. Ingen JSON-kolonner, ingen PHP-udvidelser ud over PDO-MySQL. API'et nås via `api/index.php?r=...`, så det ikke afhænger af mod_rewrite. Billeder skaleres på klienten (telefonen gør det allerede: højst 1600 px JPEG, og web bruger canvas), så serveren behøver ikke GD. Den tjekker kun, at filen er et gyldigt JPEG under 5 MB. `install.php` tester PHP-version og databaseforbindelse og siger tydeligt, hvis noget mangler.
- Projektet har ingen data endnu, så der er ingen eksisterende fælles samling at flytte. Medlemmerne starter tomt eller importerer deres gamle Beer Library-backups.
- Telefon-appen er Kotlin/Compose med Room (DB v5). Den eksisterende fil-synk (`Sync.merge`) og backup skal fortsat virke for brugere uden server.
- 11 sprog. Teksterne genereres fra `tools/i18n/`.

## Tilgange, der blev overvejet

| | Tilgang | Afvejning |
|---|---|---|
| **A (valgt)** | PHP-API (JSON) + MySQL. Web-appen er statiske filer, der kører i browseren og bruger API'et. Telefonen bruger samme API. | Én server-kode til alle klienter. Web føles som appen. Mest JavaScript at skrive. |
| B | Klassisk server-renderet PHP-side + separat API til telefonen | Simpel teknik, men to veje ind til samme data. Gammeldags at bruge, og grafer, kort og kalender bliver tungere. |
| C | Appens Kotlin-UI i browseren (Compose for Web) | Eksperimentelt, tungt at hente, og serveren skal alligevel skrives i PHP. |
| (fravalgt tidligere) | Serveren gemmer bare backup-zip'en, og klienterne fletter | Kan ikke rumme bedømmelser pr. medlem uden en ny model, og flere skrivere samtidig giver tab. Brugeren valgte en rigtig database. |

Brugeren valgte **A**.

## Det, brugeren har besluttet

- Hele logen bruger den, med login pr. medlem.
- Én fælles samling for logen. Lord Puddi har også sin egen.
- Hvert medlem giver sin egen bedømmelse af en øl i en fælles samling.
- En rigtig database, som web og telefon taler med.
- Webhotel med PHP og MySQL.
- Tilgang A.

## Datamodel (forslag, accepteret i samtalen)

En øl i en samling har **fælles fakta**. Hvert medlem har sin egen **smagning** af øllen.

- **Fælles for øllen (alle i samlingen kan rette):** navn, bryggeri, stil, land, alkohol %, IBU, °Blg, EBC, størrelse, stregkode, billeder.
- **Pr. medlem (smagning, kun medlemmet selv kan rette):** bedømmelse, noter, dato, sted, lat/lng, antal smagt, pris, valuta, `wish` (på medlemmets ønskeliste).
- **Visning:** listen viser logens gennemsnit og din egen bedømmelse, fx "★ 3,8 (5) · din: 4".
- **Statistik, kalender, kort og achievements** viser som standard dine egne smagninger. Man kan skifte til "hele samlingen". Ønskelisten er personlig: en øl er på din ønskeliste, når din smagning har `wish = 1`.
- Er man med i flere samlinger, vælger man samling øverst i appen og på web.

Tabeller (MySQL, InnoDB, utf8mb4):

- `users`: id, username (unik), display_name, password_hash (`password_hash()`), is_admin, created.
- `tokens`: token-hash, user_id, label (enhed), created, last_used. Login giver et langlivet token (Bearer). Log ud sletter det.
- `collections`: id, name, created.
- `members`: collection_id, user_id.
- `beers`: uid (UUID, primærnøgle), collection_id, de fælles felter, images (JSON-liste af filnavne), created_by, updated_by, deleted (tombstone), rev.
- `tastings`: (beer_uid, user_id) unik, de personlige felter, deleted, rev.
- `images`: filnavn = SHA-256 af indholdet + `.jpg`, collection_id. Filen ligger i en mappe uden direkte webadgang og udleveres af PHP efter adgangstjek.
- `rev` er en global, stigende tæller (fx en `counters`-tabel eller AUTO_INCREMENT i en log), sat af serveren ved hver ændring. Den er synk-markøren.

## Synk-protokol (forslag)

- **Hent:** `GET /api/sync?collection=X&since=REV` returnerer alle øl og smagninger i samlingen med `rev > since` (inklusiv sletninger) og den nye markør. Første gang er `since=0`.
- **Send:** `POST /api/sync` med de ændringer, der er lavet lokalt siden sidste synk. *(Builderens/Claudes valg, se nedenfor.)*
  - **Fletning pr. felt, ikke pr. post, og uden at stole på telefonens ur.** Klienten sender for hver øl kun de felter, den selv har ændret. Serveren skriver dem ind og giver posten en ny `rev`. Retter to medlemmer forskellige felter af samme øl offline, beholdes begges rettelser. Retter de samme felt, vinder den, der når serveren sidst. Billedlisten flettes som tilføjelser og fjernelser, ikke som en hel liste.
  - En smagning kan kun sendes for sin egen bruger, så et medlems bedømmelse kan aldrig overskrives af et andet.
- **Sletning:** Et medlem kan altid slette sin egen smagning. En hel øl kan kun slettes (tombstone), når ingen *andre* medlemmer har en smagning af den, eller af en administrator. Ellers tilbyder appen "Fjern min smagning". Sender en telefon, der har været offline, en smagning af en øl, der er blevet slettet imens, genopstår øllen. Data går ikke tabt.
- **Billeder:** upload først (`PUT /api/images/{sha256}.jpg`, idempotent), så synk øllen med filnavnet. Hent med `GET /api/images/{name}`.
- **Dubletter:** to medlemmer opretter den samme øl offline. Serveren parrer ikke automatisk. Web og telefon viser i stedet en advarsel ved oprettelse, når navn og bryggeri matcher en eksisterende øl i samlingen (som stregkode-advarslen i dag). *Builderens valg:* om og hvordan en "slå sammen"-funktion laves.
- Telefonen synker ved start, efter gem (med lille forsinkelse) og når den kommer tilbage fra baggrunden. Web henter ved åbning og efter hver gem.

## Telefon-appen

- Ny indstilling **Server**: adresse, brugernavn, adgangskode, valg af samling. Uden server opfører appen sig som i dag, med lokal samling og fil-synk.
- Med server er den lokale database en kopi af de samlinger, man er med i, plus egne ikke-synkede ændringer.
- *(Claudes valg)* Den eksisterende lokale samling bliver en samling ved navn "På telefonen" i samlingsvælgeren. Den synker aldrig til serveren, medmindre man uploader den. Fil-backup og fil-synk gælder kun den. Log ud sender først ikke-sendte ændringer. Kan det ikke lade sig gøre, advarer appen, før server-kopierne slettes fra telefonen.
- Room-migration fra v5: den nuværende `Beer` deles i øl og smagning. Eksisterende lokale øl bliver ved med at virke i "lokal" tilstand.
- **Første login:** appen tilbyder at uploade den lokale samling til en valgt samling. Bedømmelser, noter, dato og sted bliver medlemmets egne smagninger.
- Edit-skærmen viser fælles felter øverst og "Din smagning" nedenunder, plus en liste over de andre medlemmers bedømmelser og noter (kun læsning).

## Web-appen

- Statiske filer (HTML/JS/CSS), bygget fra `web/` i repoet.
- Samme funktioner og udseende som appen (Material-agtigt, lys/mørk, 11 sprog fra `tools/i18n`, som også skal generere web-tekster).
- Kort med Leaflet og OpenStreetMap. Grafer, kalender og achievements følger appens regler (logikken i `CollectionStats.kt`, `Achievements.kt` og `Continents.kt` skal porteres).
- Import og eksport af Beer Library-zip i browseren og på telefonen. *(Claudes valg)* Import i en fælles samling **parrer med eksisterende øl på navn + bryggeri** (uden forskel på store og små bogstaver og mellemrum) og lægger kun importørens egen smagning på. Den gamle backups bedømmelse, noter, dato og sted bliver importørens egne. Findes øllen ikke, oprettes den. Importerer flere medlemmer hver deres gamle Beer Library-samling, bliver resultatet én øl med flere medlemmers smagninger. Eksport giver de fælles felter plus *ens egen* smagning i det gamle format.
- En **admin-side** (kun administratorer): opret og slå medlemmer fra, nulstil adgangskode, opret samlinger og vælg medlemmer.

## Opsætning på webhotellet

- Repoet får en mappe `server/` (PHP) og `web/` (kilde til web-appen). Et build giver én mappe `hopdiary-web/`, som brugeren uploader.
- `config.example.php` → brugeren kopierer til `config.php` og udfylder MySQL-oplysninger fra webhotellets kontrolpanel. `config.php` committes aldrig.
- `install.php` opretter tabellerne og den første administrator (brugeren vælger selv adgangskode i browseren) og skal slettes bagefter. Den nægter at køre, hvis der allerede findes brugere.
- README får en trin-for-trin-vejledning.

## Sikkerhed

- Kun HTTPS. Adgangskoder hashes med `password_hash`. Tokens gemmes hashet.
- Simpel begrænsning af loginforsøg pr. brugernavn og IP.
- Alle forespørgsler med prepared statements.
- Billeder valideres som JPEG/PNG/WebP, skaleres til højst 1600 px og gemmes uden for webroden eller i en mappe med `Deny from all`.
- Adgang tjekkes pr. samling på hver forespørgsel.

## Overladt til builderen

- Valg af JavaScript-værktøj og eventuelt et lille framework, så længe resultatet er statiske filer, der kan uploades. Brug få afhængigheder.
- Præcis URL-struktur, tabelindekser og fejlformat.
- Hvordan web-appens tekster genereres fra `tools/i18n`.
- Hvordan Room-migrationen opdeles.
- Test: PHP-API'et skal have automatiske tests af synk og adgangsregler. Fletning og migration på telefonen skal have enhedstests.

## Rækkefølge (forslag)

1. Server og database med login, samlinger, synk og billeder samt tests.
2. Web-appen.
3. Server-synk i telefon-appen og migrationen.
4. Ende-til-ende-test: web og emulator mod en lokal PHP/MySQL, derefter udgivelse (app v2.0) og upload-vejledning.
