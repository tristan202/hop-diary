# Hop Diary

En moderne Android-afløser for den udgåede **Beer Library** (`pl.hoper.mariusz.beerlibrary`), skrevet i Kotlin, Jetpack Compose og Material 3. Den bruger Material You-farver på Android 12+ og en ravfarvet palet på ældre versioner.
Data ligger i Room (SQLite), og billederne gemmes i appens egen mappe.

## Flyt samlingen fra Beer Library

1. I den gamle app: *Indstillinger → Backup → Eksportér*. Det skriver `BeerLibrary/Backup/_BeersDatabase.xml`.
2. I Hop Diary: **⋮ → Importér fra Beer Library-mappe**. Vælg mappen `BeerLibrary` og tryk *Brug denne mappe*.
   XML-filen findes automatisk, og billederne bliver matchet på filnavn i mappen og dens undermapper.
3. Du kan godt importere igen: øl med samme navn, bryggeri og dato bliver sprunget over.

**⋮ → Eksportér backup** laver en `.zip` med `_BeersDatabase.xml` i det originale format plus alle billeder.
Du kan importere den igen via **Importér backup-fil**.

**Automatisk backup**, fx til Google Drive: gå til **⋮ → Indstillinger → Opret fil**. Vælg Drive (eller en anden placering) i Androids filvælger, og gem `hopdiary-backup.zip`.
Når du forlader appen efter ændringer, skriver Hop Diary filen igen. Indstillingssiden viser, hvornår det sidst lykkedes.
Det sker gennem Androids egen filvælger, så appen behøver ikke Google-login eller et Google Cloud-projekt. Formatet er beskrevet i `LegacyBackup.kt` og blev fundet ved reverse engineering af APK'en.

## Søg online

🌐-knappen i navnefeltet åbner et ark med to dele:

- **Hent data fra Catalog.beer.** Søger i [Catalog.beer](https://catalog.beer)s API (ca. 60.000 øl). Når du trykker på et resultat, udfyldes navn, bryggeri, stil, alkohol % og IBU, og beskrivelsen kommer i noter, hvis de er tomme.
  Det kræver en gratis personlig API-nøgle med 1.000 opslag om måneden. Opret en konto på catalog.beer, og sæt nøglen ind under **⋮ → Indstillinger** eller direkte i søgearket. Nøglen gemmes kun på telefonen.
- **Åbn i browseren.** Søgningen på Untappd, BeerAdvocate, Catalog.beer og Google med bryggeri og navn udfyldt.
  Untappds API kræver godkendte app-nøgler, og BeerAdvocate har intet offentligt API.

Søger du i listen, er der en knap "Søg online efter …" under resultaterne. Når du trykker på et Catalog.beer-resultat dér, åbnes en ny øl med felterne udfyldt.

## Scan stregkode

Scan-knappen over "Tilføj øl" på forsiden åbner en ny øl og starter scanneren med det samme. Stregkodeknappen øverst på redigeringsskærmen scanner EAN/UPC med Googles kodescanner. Den kræver Google Play-tjenester, men appen behøver ikke kameratilladelse.
Koden slås op i [Open Food Facts](https://world.openfoodfacts.org), som er gratis og ikke kræver nøgle. Navn, bryggeri, alkohol %, størrelse og forsidebillede bliver udfyldt.
Første gang henter Google Play scanner-modulet. Hvis scanneren ikke er klar, eller telefonen ikke har Google Play, kan du skrive cifrene ind i stedet.
Stregkoden gemmes på øllen og kommer med i backuppen. Scanner du en øl, du allerede har, advarer appen og tilbyder at åbne den eksisterende, og du kan også søge på stregkoden i listen.
Open Food Facts mangler mange øl. Hvis en øl ikke findes, så prøv 🌐-søgningen på navnet eller **Læs etiket**.

## Læs etiket

**Læs etiket** på redigeringsskærmen tager et billede af etiketten og lader en AI-model udfylde navn, bryggeri, stil, land, alkohol %, IBU og størrelse. Billedet gemmes også på øllen. Felter, som modellen ikke kan se, bliver ikke rørt.
Finder scanneren ikke stregkoden i Open Food Facts, tilbyder appen selv at læse etiketten.
Vælg tjeneste under **⋮ → Indstillinger → Læsning af etiketter**, og indsæt din egen API-nøgle:

- **Gemini** (Google, `gemini-flash-latest`): nøgle fra [Google AI Studio](https://aistudio.google.com/apikey). Har en gratis kvote.
- **Claude** (Anthropic, `claude-opus-5-5`): nøgle fra [Claude Console](https://platform.claude.com/settings/keys). Betales pr. brug.

Billedet sendes direkte fra telefonen til den valgte tjeneste. Nøglerne gemmes kun på telefonen.

## Søg på nettet

**Søg på nettet** på redigeringsskærmen lader samme AI-tjeneste og nøgle som **Læs etiket** søge efter øllen på nettet ud fra stregkode, navn og bryggeri: Gemini med Google-søgning, Claude med Anthropics web-søgning. Kun tomme felter udfyldes; det, du har skrevet, bliver stående. Finder scanneren ikke stregkoden i Open Food Facts, tilbyder appen både søgning og at læse etiketten. Søgningen kører kun, når du trykker.

I web-appen er knappen der, når serveren har en nøgle: tilføj `'ai' => ['provider' => 'gemini', 'key' => 'DIN-NØGLE'],` i `config.php` (eller `'claude'`). Så sender serveren stregkode, navn og bryggeri til den tjeneste med serverens nøgle, og alle medlemmer bruger den kvote. Uden nøgle vises knappen ikke. Serveren skal have PHP's curl-udvidelse (det har de fleste webhoteller).

Med nøglen på serveren kan web-appen også **Læs etiket** fra et foto, og telefonen bruger serverens nøgle til **Læs etiket** og **Søg på nettet**, når man er logget ind og ikke har lagt sin egen nøgle i Indstillinger. Hver bruger kan højst lave 30 AI-opslag om dagen; skriv fx `'daily' => 50` i `'ai'` for et andet loft. I Chrome på Android kan web-appen også **Scan stregkode** fra et foto og slå den op i Open Food Facts.

Web-appen kan installeres som en app: i Chrome på telefonen vælges **Installér app** (eller **Føj til startskærm**) i menuen. Den åbner også uden net, men viser så kun det, den kan hente.

## Filtrér listen

Under søgefeltet kan listen filtreres på stil, land, smag og **Ville købe igen** (de to sidste ud fra din egen smagning), og den kan sorteres efter **Stærkeste** og **Flest smagt** ud over nyeste, bedste, navn og bryggeri. På telefonen og i web-appen.

## Smage og "ville købe igen"

Under din smagning kan du trykke på faste smagsord (citrus, kaffe, syrlig …) og svare **Ja** eller **Nej** til **Ville købe igen**. Et tryk på det valgte svar fjerner det igen. Statistikken viser de hyppigste smage med deres gennemsnitlige karakter og hvor mange der ville købe øllen igen. På telefonen og i web-appen; i en fælles samling er det din egen smagning, og de andres står under deres smagninger.

## Synkronisering mellem flere telefoner

Logens fælles samlinger synkroniseres via serveren (se **Telefonen og serveren** under *Hop Diary på nettet*). Backup-filen herunder gælder kun samlingen **På telefonen**.

Synkroniseringen bruger den samme fil som den automatiske backup:
1. Opret backup-filen på den første telefon, fx på Google Drive.
2. På den anden telefon: **⋮ → Indstillinger → Brug eksisterende fil**, og vælg den samme fil.

Når du åbner appen, henter den de andre telefoners ændringer fra filen. Når du forlader appen efter ændringer, skriver den dine ændringer til filen.
Nye øl, rettelser, sletninger og billeder kommer med. Retter to telefoner den samme øl, vinder den seneste rettelse.
Har begge telefoner importeret den samme Beer Library-samling, bliver øllene parret efter navn, bryggeri og dato i stedet for at blive dobbelte.
Telefonerne skriver ikke til filen på samme tid, så hvis to telefoner gemmer i samme øjeblik, kan den ene ændring gå tabt. Google Drive kan også være et par minutter om at vise en ændring fra en anden telefon.

## Statistik

📊-knappen øverst i listen viser antal øl, smagninger, lande, bryggerier og gennemsnitlig bedømmelse.
Derunder er der grafer over øl pr. år, bedømmelser og alkohol %, og toplister over lande, bryggerier og stilarter.

## Kort

🗺-knappen øverst i listen viser et OpenStreetMap-kort med en nål for hvert sted, du har smagt øl. Tryk på en nål for at se øllene fra det sted.
Øl, der kun har en tekst i "Sted" (fx fra Beer Library), slås op med telefonens Geocoder, første gang kortet åbnes. Land bruges som hjælp til opslaget. Det er samme metode, som den gamle app brugte.
📍 i "Sted"-feltet bruger telefonens placering og udfylder stedets navn. Appen beder først om adgang til placering, når du trykker på knappen.
Koordinaterne kommer med i backuppen.

## Achievements

🏆-knappen viser de samme 41 achievements som i Beer Library, med de samme mål og point. De gives for antal øl, lande, bryggerier og stilarter, for en øl fra hvert kontinent, for bedømmelser og for samlingens alder.
Når en achievement bliver låst op, vises en besked med pointene. Det sker også, første gang appen åbnes efter en import.
Lande genkendes både som ISO-kode (som den gamle app gemte dem) og som navn på dansk, engelsk, tysk, polsk og flere andre sprog.
Én ændring: i Beer Library fik man "Den værste øl" for 0 stjerner, men i Hop Diary betyder 0 "ikke bedømt". Derfor gives den for ½ stjerne.

## Kalender

Kalenderen ligger i ⋮-menuen. Den viser hver måned fra din første øl til i dag, og de dage, hvor du har smagt øl, er markeret. Står der et tal under datoen, er det antal øl den dag.
Knapperne med årstal øverst hopper direkte til et år og viser, hvor mange aktive dage året har. Tryk på en dag for at se dagens øl. Knappen øverst skifter til en liste med kun de aktive dage og viser antal øl, lande og gennemsnitlig bedømmelse for hver dag, ligesom i Beer Library.

## Ønskeliste

Skift mellem Samling og Ønskeliste under søgefeltet. Tilføj øl, du gerne vil smage, til ønskelisten. Når du har smagt en, så åbn den og tryk på "Smagt! Flyt til samlingen". Så flyttes den til samlingen med dags dato. Ønsker tæller ikke med i statistik, kort, kalender og achievements, men de kommer med i backup og synkronisering. Scanner du en stregkode for en øl, der står på ønskelisten, får du besked om det.

## Del en øl

Åbn en øl og tryk på del-ikonet øverst. Vælg hvilke felter og billeder der skal med. Øllen deles som tekst og billeder til fx Messenger, mail eller SMS. Appen husker dine valg til næste gang.

## Mørk tilstand

Under **⋮ → Indstillinger → Udseende** vælger du System, Lys eller Mørk. System følger telefonens indstilling. I mørk tilstand er kortet også mørkt.

## Sprog

Appen findes på engelsk, dansk, tysk, svensk, norsk, finsk, hollandsk, fransk, spansk, italiensk og polsk. Den følger telefonens sprog. På Android 13 og nyere kan du også vælge et andet sprog kun til Hop Diary under Indstillinger → Apps → Hop Diary → Sprog. Andre sprog falder tilbage til engelsk.

Teksterne ligger i `tools/i18n/t_*.py`, én fil pr. sprog. `strings.xml` genereres ud fra dem med `python tools/i18n/gen.py app/src/main/res`. Scriptet stopper, hvis et sprog mangler en tekst eller har andre pladsholdere end den engelske.

## Opdateringer og Om

Appen tjekker højst én gang om dagen, om der er kommet en ny version under [Releases](https://github.com/tristan202/hop-diary/releases). Er der det, spørger den, om den skal hente og installere den. Første gang beder Android om lov til, at Hop Diary må installere apps. Du kan også søge selv under **⋮ → Om → Søg efter opdateringer**.

Om-siden viser versionen, og at appen er udviklet til Magnum Opus-logen på Sjælland, Danmark, med logens medlemmer.

**Ny version:** hæv `versionCode` og `versionName` i `app/build.gradle.kts`, byg med `.\gradlew assembleRelease`, og udgiv APK'en med tagget `v<versionName>`:

```
gh release create v1.2 app/build/outputs/apk/release/app-release.apk#HopDiary-1.2.apk --title "Hop Diary 1.2" --notes "Hvad er nyt"
```

APK'en skal være signeret med den samme nøgle. Ellers nægter Android at installere den oven på den gamle.

## Hop Diary på nettet

Logens fælles database ligger på webhotellet under `https://sideneksistererikke.dk/hopdiary/`. Serveren er almindelig PHP (8.1 eller nyere) med MySQL. Telefonerne og web-appen synkroniserer med den.

**Sæt den op første gang:**

1. Opret en MySQL-database og en databasebruger i webhotellets kontrolpanel. Skriv databasens navn, brugernavn og adgangskode ned.
2. Byg upload-mappen med `bash tools/web/package.sh`. Den lægger alt i `build/hopdiary/` og tabellerne som SQL i `build/hopdiary.sql`.
3. Vælg den tomme database i phpMyAdmin, og importér `build/hopdiary.sql` under **Importér**. Så findes de 9 tabeller. Filen skal kun importeres én gang, og den skal ikke uploades. Springer du trinnet over, opretter `install.php` tabellerne i stedet.
4. Kopiér `build/hopdiary/config.example.php` til `config.php` i samme mappe, og udfyld databaseoplysningerne. `config.php` må aldrig lægges i git.
5. Upload hele indholdet af `build/hopdiary/` til mappen `/hopdiary/` på webhotellet, også de skjulte `.htaccess`-filer.
6. Åbn `https://sideneksistererikke.dk/hopdiary/install.php`. Siden tjekker PHP og databasen, opretter de tabeller, der mangler, og beder om den første administrator.
7. Slet `install.php` fra webhotellet bagefter.
8. Log ind i Hop Diary. Så længe du ikke er med i nogen samling, viser den administrationssiden. Opret en samling, sæt flueben ved dig selv, og tryk **Gem**.

Logget ind som administrator i web-appen opretter du derefter medlemmerne og samlingerne: den fælles logesamling og Lord Puddis egen.

**Web-appen** ligger på `https://sideneksistererikke.dk/hopdiary/`. Log ind med det brugernavn og den adgangskode, administratoren har givet dig. Den virker i alle nyere browsere, også på telefonen, og kan:

- vise og rette samlingen og ønskelisten, med billeder, din egen smagning og de andres smagninger
- vise statistik, achievements, kalender og kort, for dine egne øl eller hele samlingen
- importere en Beer Library-backup (.zip med `_BeersDatabase.xml` og billederne, eller kun XML-filen; øl uden billeder får dem fra zip-filen, hvis du importerer igen) og eksportere dine øl i samme format, så telefon-appen kan læse filen
- skifte sprog, tema og adgangskode under Indstillinger
- oprette og rette medlemmer og samlinger under Administration (kun administratorer)
- sætte de andre medlemmers stemmer under **Stemmer** på øl-siden, hvis du må indtaste for andre

Web-appen kræver forbindelse til serveren. Alt, du gemmer, ligger straks i den fælles database.

**Telefonen og serveren:** på telefonen logger du ind under **⋮ → Indstillinger → Server** med serverens adresse og dit brugernavn og din adgangskode.

- Har telefonen øl i forvejen, tilbyder appen at uploade dem til en samling. Øl, der allerede findes dér (samme navn og bryggeri), får bare din smagning lagt på. Øllene på telefonen bliver liggende urørt i samlingen **På telefonen**.
- Titlen øverst i listen er en vælger: **På telefonen** eller en af logens samlinger.
- I en fælles samling viser stjernerne i listen logens karakter: gennemsnittet af alle stemmer, rundet til nærmeste halve stjerne. Linjen ved siden af viser antal stemmer og din egen. Når du retter en øl, er navn, bryggeri, stil og billeder fælles, mens bedømmelse, dato, sted, pris og noter er din egen smagning. De andres smagninger står nederst. Statistik, kort, kalender og achievements kan vise dine egne øl eller hele samlingen.
- Du kan rette uden net. Ændringerne sendes, når der er forbindelse igen. Har en anden imens rettet et andet felt i samme øl, står begge rettelser bagefter.
- **Stemmer** på øl-siden viser alle medlemmers stemmer. Har du retten **Må indtaste for andre** (sættes af administratoren under Administration), kan du sætte og fjerne de andres stemmer dér, på telefonen og i web-appen. En ny stemme får dagens dato, og medlemmets egne noter røres ikke. Din egen stemme sætter du under din smagning.
- Når du opretter en ny øl på telefonen, henter appen selv stedet. Første gang spørger telefonen om lov til at bruge placeringen.
- En øl, som andre har smagt, kan kun slettes af en administrator. Du kan altid fjerne din egen smagning.
- Import og eksport i menuen virker på den valgte samling. I en fælles samling eksporterer du dine egne øl og ønsker.
- **Log ud** sender først, hvad der mangler. Er der ændringer, der ikke kan sendes, spørger appen, før de slettes. Samlingen **På telefonen** røres aldrig.

- Når du skriver bryggeri, stil, land, størrelse, sted eller valuta, foreslås det, der allerede findes i samlingen.
- Tryk på et billede på øl-siden for at se det i fuld skærm. Et tryk mere lukker det.
- **Smagt: Privat / Loge** på øl-siden viser, om du selv har smagt øllen privat, i logen eller begge dele. Det kan stå tomt, og alle stemmer tæller med i logens karakter uanset valget. Listen kan filtreres på det. I web-appen under **Indstillinger → Privat eller loge efter sted** markerer du alle dine øl fra et sted på én gang.
- **Flyt eller kopiér øl** mellem dine samlinger på serveren (når du har mindst to). I web-appen er knappen over listen; på telefonen holder du fingeren på en øl eller vælger det i menuen ⋮. Sæt flueben, vælg samling, og tryk **Flyt** eller **Kopiér**. Det kræver forbindelse til serveren. Øllen, billederne og din egen smagning følger med. Har andre også smagt øllen, bliver den hos dem. Har du allerede en anden smagning af øllen i den anden samling, bliver intet overskrevet.
- **Send øl til en andens samling:** I samme menu kan du vælge samlinger, som andre ejer. De er mærket "kræver godkendelse", og du ser kun samlingens og ejerens navn. Ejeren får en besked over listen, næste gang appen åbnes, og kan se øllene og trykke **Godkend** eller **Afvis**. Indtil da ændres intet, og du kan fortryde. Din smagning følger med under dit navn. Administratoren vælger ejeren under **Administration → Samlinger**. En samling uden ejer kan kun få øl fra sine egne medlemmer, og det kræver ingen godkendelse.

**Opgradering til 2.9:** upload den nye pakke, før telefonerne opdateres; serveren tilføjer selv det nye i databasen, første gang den bruges. Vælg derefter ejere under Administration. Telefoner med 2.8 eller ældre kan ikke sende til andres samlinger, og de spørger ikke om godkendelse, når de flytter øl til en samling, de selv er medlem af.

**Opgradering fra 2.5:** upload den nye pakke, før telefonerne opdateres; ældre servere afviser en øl, der er markeret som begge dele. Telefoner med 2.5 viser ikke markeringen på sådan en øl.

**Opgradering fra 2.4:** upload den nye pakke, før telefonerne opdateres; serveren tilføjer selv det nye felt, første gang den bruges. En nyere telefon kan ikke sende "Privat / Loge" til en ældre server, men ændringen venter og sendes, når serveren er opgraderet.

**Opgradering fra 2.1 til 2.2:** upload den nye pakke som nedenfor; serveren tilføjer selv de nye felter første gang, den bruges (eller importér `build/hopdiary-upgrade-2.2.sql` i phpMyAdmin). Opgradér serveren før telefonerne: en telefon med 2.2 kan ikke synkronisere mod en server med 2.1, men dens ændringer venter og sendes, når serveren er opgraderet.

**Opgradering fra 2.0 til 2.1:** importér `build/hopdiary-upgrade-2.1.sql` i phpMyAdmin i den database, Hop Diary bruger, én gang. Den tilføjer retten **Må indtaste for andre**. Upload derefter den nye pakke som nedenfor.

**Ny version:** kør `bash tools/web/package.sh` igen, og upload hele `build/hopdiary/` igen, undtagen `install.php`. Lad `config.php` og `data/` blive, hvor de er: `config.php` findes ikke i pakken, og `data/` indeholder billederne.

## Byg

Kræver JDK 17+ (fx Temurin 21) og Android SDK 35.

```
$env:JAVA_HOME = "C:\Program Files\Eclipse Adoptium\jdk-21.0.13.10002-hotspot"
.\gradlew assembleDebug testDebugUnitTest
```

APK'en lander i `app/build/outputs/apk/debug/app-debug.apk`.

Til telefonen bygges en signeret release med `.\gradlew assembleRelease`, som lander i `app/build/outputs/apk/release/app-release.apk`.
Den signeres med `humlebog-release.jks` og `keystore.properties` i projektmappen. De to filer er ikke i git, så **tag backup af dem**.
Uden dem kan en ny version ikke installeres oven på den gamle: så skal appen afinstalleres, og dens data forsvinder.
