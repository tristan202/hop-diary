# Hop Diary på telefonen mod serveren (del 3 af 3) Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Telefon-appen logger ind på serveren fra plan 1, viser logens samlinger med fælles fakta og egen smagning pr. medlem, virker offline og sender ændringer, når der er net. Den lokale samling ("På telefonen") virker præcis som i v1.3.

**Architecture:** Den nuværende Room-tabel `beers` bliver urørt og er samlingen "På telefonen" (fil-backup, fil-synk, import og eksport som i dag). Server-samlingerne får tre nye tabeller i samme database (v6): `server_collections`, `server_beers` og `server_tastings`. Hver række husker, hvilke felter der er ændret lokalt og ikke sendt (`dirty`), så synk kan flette pr. felt. Ren Kotlin-logik (JSON, fletning, visning, import-plan) ligger i `data/server/` og testes med JUnit. `ServerRepo` binder HTTP, DAO og billeder sammen. View-modellen vælger kilde ("På telefonen" eller en server-samling) og giver skærmene den samme `List<Beer>` som i dag, plus gennemsnit og de andres smagninger til listen og redigeringen.

**Afvigelse fra spec (Claudes valg, til godkendelse):** spec'en siger, at den nuværende `Beer` deles i øl og smagning. Planen deler i stedet kun server-samlingerne (nye tabeller). Den lokale tabel forbliver hel, fordi en lokal øl kun har én smagning (din). Så kan v5→v6-migrationen ikke ødelægge eksisterende data, og fil-synk og backup bliver ved med at virke uændret. Det, det koster: to datamodeller i appen i stedet for én.

**Tech Stack:** Kotlin, Compose, Room 2.6.1 (KSP), `HttpURLConnection` + `org.json` (som `CatalogBeer.kt`), JUnit 4. Nye test-afhængigheder (kun til test, skal godkendes til download sammen med planen): `androidx.room:room-testing:2.6.1`, `androidx.test.ext:junit:1.2.1`, `androidx.test:runner:1.6.2`. Migrationstesten kører på emulatoren.

**Spec:** `docs/superpowers/specs/2026-12-05-web-version-design.md` (afsnittene "Datamodel", "Synk-protokol" og "Telefon-appen")

## Global Constraints

- Uden server opfører appen sig som v1.3: samme liste, samme fil-backup og fil-synk (`Sync.merge`), samme import og eksport. Ingen eksisterende test må ændres for at blive grøn.
- API'et fra plan 1, uændret: `login` (`{username, password, device}` → `{token, user}`), `logout`, `me`, `sync` (GET `?collection=&since=` og POST), `image` (PUT/GET `?collection=&name=<sha256>.jpg`). Token sendes som `Authorization: Bearer <token>` **og** `X-Hopdiary-Token: <token>`.
- Felter: øl `name brewery style country abv ibu blg ebc bottle_size barcode images`. Smagning `rating notes date place lat lng count price currency wish`. Push sender kun ændrede felter (`set`), billeder som `images_add`/`images_remove`, sletning som `delete: true`.
- Fletning pr. felt: et felt, der er ændret lokalt og ikke sendt, overskrives aldrig af en hentning. Andre felter tager serverens værdi. Telefonens ur bruges aldrig til at afgøre noget.
- Billeder til serveren hedder sha256 af filens bytes + `.jpg` og uploades med PUT, før øllen pushes. Billeder fra serveren gemmes under samme navn i `filesDir/images`.
- Token og serveradresse gemmes i SharedPreferences-filen `server`, som er udelukket fra Androids sky-backup og enhedsoverførsel. Adgangskoden gemmes aldrig.
- Kun HTTPS i release. Debug-buildet må tale klartekst-HTTP med `10.0.2.2` (emulatorens vej til pc'en), og kun den.
- Tekster: ingen tekst i koden. Nye nøgler i `tools/i18n/t_server.py` (alle 11 sprog), `gen.py` regenererer `strings.xml` og web-JSON. Genbrug nøgler fra `t_web.py`, hvor de passer (`log_in`, `username`, `password`, `bad_login`, `session_expired`, `others_tastings`, `your_tasting`, `remove_my_tasting`, `rating_line`, `rating_mine`, `scope_mine`, `scope_all`, `rejected_*`).
- Tests: `./gradlew -q testDebugUnitTest` grøn. Web og server forbliver grønne: `node --test "web/tests/*.test.js"` og `php -d extension=pdo_sqlite server/tests/run.php`.
- Commits slutter med `Co-Authored-By: Claude Opus 5.5 <noreply@anthropic.com>`.

## Begreber, alle tasks bruger

- **Kilde:** `Source.Local` (tabellen `beers`) eller `Source.Server(collectionId)`. Valget gemmes i prefs og vises som samlingsvælger øverst i listen, når man er logget ind.
- **Dirty:** `ServerBeer.dirty` og `ServerTasting.dirty` er en kommasepareret liste af API-feltnavne, der er ændret lokalt og ikke bekræftet af serveren. `pendingAdd`/`pendingRemove` er billednavne, der venter. `pendingDelete` er en sletning, der venter. `edits` tælles op ved hver lokal ændring af rækken.
- **Kvittering:** når en push er svaret, ryddes `dirty` kun på rækker, hvis `edits` er det samme som da push'en blev bygget. Ellers blev rækken rettet imens, og den sendes igen næste gang.
- **Række (ServerRow):** som web-appens `toRows`: den projicerede `Beer` (fælles felter + min smagning, `id` = `ServerBeer.id`, `created` = 0), `avg` og `n` over alle smagninger med `rating > 0`, og `others` (de andres smagninger med navn).
- **Mine / hele samlingen:** samme regler som web-appens `tasted(rows, scope)` (plan 2, "Begreber"). Valget gemmes i prefs og gælder statistik, kort, kalender og achievements. Som på web sender serveren ikke oprettelsestidspunktet, så øl uden dato tæller ikke med i alders-achievements for server-samlinger.

## Review Focus

1. **Offline-rettelse mod en andens rettelse:** jeg retter navnet offline, en anden retter stilen. Efter synk har øllen begges rettelser. Retter vi begge navnet, vinder den, der når serveren sidst, og min ændring forsvinder ikke ved en hentning *før* min push. Test i Task 3.
2. **Rettelse mens en push kører:** et felt, der rettes igen, mens push'en er undervejs, er stadig dirty bagefter og sendes igen. Test i Task 3 (`edits`).
3. **Opgradering fra v1.3 med data:** lokale øl, billeder og fil-synk er urørte efter migrationen, også uden server. Test i Task 1 (migrationstest) og Task 9 (rigtig opgradering på emulatoren).
4. **Log ud med ikke-sendte ændringer:** appen prøver at sende først. Lykkes det ikke, advarer den, før server-kopierne slettes. Intet forsvinder i stilhed. Test i Task 5 (`hasUnsent`) og røgtest i Task 8.
5. **Afviste ændringer:** serveren afviser en sletning (`has_other_tastings`) eller en smagning (`unknown_beer`). Telefonen viser grunden og henter samlingen forfra, så den ikke bliver hængende med en lokal tilstand, serveren aldrig får. Test i Task 3.

---

### Task 1: Room v6 med server-tabeller og migrationstest

**Files:**
- Modify: `app/build.gradle.kts` (KSP-argument `room.schemaLocation` = `$projectDir/schemas`, `sourceSets["androidTest"].assets` med schemas, `testInstrumentationRunner`, de tre test-afhængigheder fra Tech Stack), `app/src/main/java/dk/hopdiary/data/Beer.kt`
- Create: `app/schemas/dk.hopdiary.data.BeerDb/5.json` og `6.json` (genereres), `app/src/main/java/dk/hopdiary/data/server/ServerEntities.kt`, `app/src/androidTest/java/dk/hopdiary/data/MigrationTest.kt`

**Interfaces:**
- Produces:
  - `@Entity("server_collections") ServerCollection(id: Long (PK, serverens id), name: String, rev: Long = 0, members: String = "")`. `members` er `"<id>\t<navn>"` pr. linje.
  - `@Entity("server_beers", indices=[unique uid, collectionId]) ServerBeer(id: Long autogen, uid: String, collectionId: Long, name, brewery, style, country: String, abv, ibu, blg: Double?, ebc, bottleSize, barcode: String, images: List<String>, createdBy: Long, rev: Long, dirty: String = "", pendingAdd: List<String> = emptyList(), pendingRemove: List<String> = emptyList(), pendingDelete: Boolean = false, edits: Int = 0)`
  - `@Entity("server_tastings", primaryKeys=[beerUid, userId], indices=[collectionId]) ServerTasting(beerUid: String, userId: Long, collectionId: Long, rating: Double, notes, date, place: String, lat, lng: Double?, count: Int, price: Double?, currency: String, wish: Boolean, rev: Long, dirty: String = "", pendingDelete: Boolean = false, edits: Int = 0)`
  - `@Dao ServerDao`: `collections(): Flow<List<ServerCollection>>`, `beers(c): Flow<List<ServerBeer>>`, `tastings(c): Flow<List<ServerTasting>>`, snapshot-varianter `beersNow(c)`, `tastingsNow(c)`, `collectionsNow()`, `beer(uid)`, `tasting(uid, user)`, `@Upsert` for alle tre, `deleteBeers(uids)`, `deleteTastings(c, keys)` og `clearAll()` (sletter alle tre tabeller i én `@Transaction`).
  - `BeerDb` version 6, `entities = [Beer, ServerCollection, ServerBeer, ServerTasting]`, `abstract fun server(): ServerDao`, migration `ADD_SERVER` (5→6) med de `CREATE TABLE`/`CREATE INDEX`-sætninger, Room skriver i `6.json`. Tabellen `beers` røres ikke.

- [ ] **Step 1: Eksportér v5-skemaet, før noget ændres.** Sæt `room.schemaLocation`, byg (`./gradlew -q :app:kspDebugKotlin`), og commit `app/schemas/.../5.json` alene: `chore(app): export Room schema v5`.
- [ ] **Step 2: Skriv migrationstesten** (`MigrationTest`, `MigrationTestHelper` med `BeerDb::class.java`):
  - `migrate5to6KeepsLocalBeers`: opret v5, indsæt en øl med alle felter (`uid`, `images = "a.jpg\nb.jpg"`, `wish = 1`, `lat`). Kør `runMigrationsAndValidate(6, true, ADD_SERVER)`. Rækken er uændret, og `server_beers`, `server_tastings` og `server_collections` findes og er tomme.
  - `serverTablesAcceptRows`: efter migrationen kan en `ServerBeer` og en `ServerTasting` indsættes og læses gennem `BeerDb.server()`.
- [ ] **Step 3: Kør den, og se den fejle.** `./gradlew -q connectedDebugAndroidTest` på emulatoren. Forventet: FAIL, fordi version 6 og `ADD_SERVER` ikke findes.
- [ ] **Step 4: Implementér** entiteterne, DAO'en, version 6 og `ADD_SERVER`. Byg én gang, kopiér SQL'en fra den genererede `6.json` ind i migrationen, og commit `6.json`.
- [ ] **Step 5: Kør igen.** Forventet: PASS. `./gradlew -q testDebugUnitTest`: PASS (de gamle tests er uændrede).
- [ ] **Step 6: Commit** `feat(app): Room v6 with server tables`

### Task 2: JSON til og fra serveren

**Files:**
- Create: `app/src/main/java/dk/hopdiary/data/server/ServerJson.kt`, `app/src/test/java/dk/hopdiary/data/server/ServerJsonTest.kt`

**Interfaces:**
- Consumes: entiteterne fra Task 1.
- Produces:
  - `data class Me(val user: User, val collections: List<ServerCollection>)` og `data class User(val id: Long, val username: String, val displayName: String, val isAdmin: Boolean)`.
  - `data class Pull(val rev: Long, val beers: List<ServerBeer>, val tastings: List<ServerTasting>, val deletedBeers: Set<String>, val deletedTastings: Set<Pair<String, Long>>)`. Rækker med `deleted: true` kommer kun i de to sæt.
  - `data class Rejected(val uid: String, val reason: String)` og `data class PushResult(val rev: Long, val rejected: List<Rejected>)`. `uid` læses fra `uid` eller `beer_uid`.
  - `object ServerJson`: `parseMe(s): Me`, `parseLogin(s): Pair<String, User>`, `parsePull(s, collectionId): Pull`, `parsePush(s): PushResult`, `errorCode(s): String?`, og `push(collection: Long, beers: List<ServerBeer>, tastings: List<ServerTasting>): String`.
  - `push` sender for hver øl `{uid, set}` med *kun* felterne i `dirty` (API-navne, fx `bottle_size`), `images_add`/`images_remove` fra `pendingAdd`/`pendingRemove`, eller `{uid, delete: true}`. For hver smagning gælder det samme med `beer_uid`. Tal uden værdi sendes som JSON `null`, `count` som heltal, `wish` som boolean.

- [ ] **Step 1: Skriv testene:**
  - `parsePullSplitsDeleted`: en pull med én levende øl, én slettet øl og én slettet smagning giver de rigtige lister og sæt. `images` læses, og `bottle_size` lander i `bottleSize`.
  - `pushSendsOnlyDirtyFields`: øl med `dirty = "name,abv"`, `abv = null` giver `{"uid":…,"set":{"name":…,"abv":null}}` og intet andet felt.
  - `pushImagesAndDelete`: `pendingAdd = ["x.jpg"]` giver `images_add`. `pendingDelete = true` giver `{"uid":…,"delete":true}` uden `set`.
  - `pushTastingTypes`: `count` = `2` (ikke `2.0`), `wish` = `true`, `date` = `""`.
  - `parsePushRejected`: `{"rev":9,"rejected":[{"uid":"u","reason":"has_other_tastings"},{"beer_uid":"v","reason":"unknown_beer"}]}`.
  - `errorCode`: `{"ok":false,"error":"bad_login"}` → `bad_login`. Tekst, der ikke er JSON, → `null`.
- [ ] **Step 2: Kør** `./gradlew -q testDebugUnitTest --tests '*ServerJsonTest'`. Forventet: FAIL (findes ikke).
- [ ] **Step 3: Implementér** `ServerJson` med `org.json`.
- [ ] **Step 4: Kør igen.** Forventet: PASS.
- [ ] **Step 5: Commit** `feat(app): server JSON`

### Task 3: Fletning og kvittering

**Files:**
- Create: `app/src/main/java/dk/hopdiary/data/server/ServerMerge.kt`, `app/src/test/java/dk/hopdiary/data/server/ServerMergeTest.kt`

**Interfaces:**
- Consumes: `Pull`, `PushResult`, entiteterne.
- Produces: `object ServerMerge`:
  - `applyPull(localBeers: List<ServerBeer>, localTastings: List<ServerTasting>, pull: Pull): Changes`, hvor `Changes(upsertBeers, upsertTastings, deleteBeers: Set<String>, deleteTastings: Set<Pair<String, Long>>)`.
    - En hentet øl uden lokal række indsættes.
    - En hentet øl med lokal række tager serverens værdi i alle felter, *undtagen* dem i `dirty`. `images` = serverens liste + `pendingAdd` − `pendingRemove`. `rev` og `createdBy` tages altid. Den lokale `id`, `dirty`, `pending*` og `edits` beholdes.
    - En slettet øl fjernes lokalt (med dens smagninger), medmindre den lokale række har `dirty` eller `pendingAdd`. Så beholdes den, og push'en bringer den tilbage (spec: "øllen genopstår").
    - Smagninger flettes på samme måde.
  - `ack(sent: List<Pair<String, Int>>, current: List<ServerBeer>): List<ServerBeer>` og samme for smagninger (`sent` er nøgle + `edits` ved afsendelse). Rækker med samme `edits` får `dirty = ""` og `pending* = tom`. Sendte sletninger fjernes. Andre rækker returneres ikke.
  - `needsFullPull(result: PushResult): Boolean` = der er mindst én afvist ændring.
  - `pending(beers, tastings): Boolean`: om der er noget at sende.

- [ ] **Step 1: Skriv testene:**
  - `pullKeepsMyDirtyField`: lokal `name = "Mit"`, `dirty = "name"`. Serveren har `name = "Andet"`, `style = "IPA"`. Resultat: `name = "Mit"`, `style = "IPA"`, `dirty = "name"` (Review Focus 1).
  - `pullTakesCleanFields`: uden `dirty` tages serverens navn.
  - `pullKeepsPendingImages`: serveren har `["a"]`, lokalt `pendingAdd = ["b"]`, `pendingRemove = ["a"]` → `images = ["b"]`.
  - `deletedOnServerIsRemovedUnlessEdited`: ren række fjernes med smagningerne. Række med `dirty = "notes"` på min smagning beholdes.
  - `ackClearsOnlyUnchangedRows`: to rækker sendt med `edits = 3`. Den ene har nu `edits = 4` → kun den anden ryddes (Review Focus 2).
  - `rejectedMeansFullPull`: `PushResult(9, [Rejected("u","has_other_tastings")])` → `true`. Tom liste → `false` (Review Focus 5).
- [ ] **Step 2: Kør**, og se dem fejle.
- [ ] **Step 3: Implementér** `ServerMerge`.
- [ ] **Step 4: Kør igen.** Forventet: PASS.
- [ ] **Step 5: Commit** `feat(app): field-level merge for server sync`

### Task 4: Visning (rækker, mine og hele samlingen) og import-plan

**Files:**
- Create: `app/src/main/java/dk/hopdiary/data/server/ServerView.kt`, `app/src/main/java/dk/hopdiary/data/server/ServerImport.kt`, tests `ServerViewTest.kt` og `ServerImportTest.kt` i `app/src/test/java/dk/hopdiary/data/server/`

**Interfaces:**
- Produces:
  - `data class Other(val name: String?, val tasting: ServerTasting)` og `data class ServerRow(val beer: Beer, val avg: Double?, val n: Int, val mine: ServerTasting?, val others: List<Other>, val source: ServerBeer)`.
  - `object ServerView`: `rows(beers, tastings, meId, members: Map<Long, String>): List<ServerRow>` (øl med `pendingDelete` udelades; smagninger med `pendingDelete` tæller ikke) og `tasted(rows, all: Boolean): List<Beer>` efter "Mine / hele samlingen". `beer.wish` = min smagnings `wish`. En øl uden min smagning har `rating = 0` og `wish = false`.
  - `object ServerImport`: `plan(entries: List<Pair<Beer, List<String>>>, rows: List<ServerRow>, meId: Long): Plan` med samme regler som web-appens `planImport`: par på navn + bryggeri (små bogstaver, trim, sammenpressede mellemrum), samme øl flere gange giver én smagning fra tidligste dato med antal lagt sammen, værdier gøres gyldige som serveren kræver, kun nye øl får billeder, og en eksisterende smagning af min røres ikke. `Plan(items: List<Item>, newBeers, matched, tastings)`. `Item(uid, isNew, beer: ServerBeer?, tasting: ServerTasting?, images: List<String>)` har `dirty` sat på alle felter, så den sendes som en almindelig lokal ændring.
  - `normKey(name, brewery)` deles af `plan` og dublet-advarslen i Task 7.

- [ ] **Step 1: Skriv testene:**
  - `rowShowsAverageAndMine`: min 4, Puddis 3 → `avg = 3.5`, `n = 2`, `beer.rating = 4.0`, `others` = Puddi med navn.
  - `wishIsMine`: kun når min smagning har `wish`.
  - `allScopeUsesEarliestDate`: to smagninger (2024-05-01 og 2023-01-01) → `date = "2023-01-01"`, `count` lagt sammen, `rating = avg`.
  - `pendingDeleteIsHidden`.
  - `importMatchesAndSkipsMine` og `importTwiceAddsNothing` (som web-appens tests).
  - `importOnlyNewBeersGetPhotos`.
- [ ] **Step 2: Kør**, og se dem fejle.
- [ ] **Step 3: Implementér.**
- [ ] **Step 4: Kør igen.** Forventet: PASS.
- [ ] **Step 5: Commit** `feat(app): server rows, scopes and import plan`

### Task 5: ServerRepo (HTTP, synk, billeder, login)

**Files:**
- Create: `app/src/main/java/dk/hopdiary/data/server/ServerApi.kt`, `app/src/main/java/dk/hopdiary/data/server/ServerRepo.kt`, `app/src/main/res/xml/backup_rules.xml`, `app/src/main/res/xml/data_extraction_rules.xml`, `app/src/debug/res/xml/network_security_config.xml`, `app/src/debug/AndroidManifest.xml`, test `ServerRepoTest.kt`
- Modify: `app/src/main/AndroidManifest.xml` (`android:fullBackupContent`, `android:dataExtractionRules`), `app/src/main/java/dk/hopdiary/data/Library.kt` (`addPhoto(uri, sha = false)`)

**Interfaces:**
- Consumes: Task 1–4.
- Produces:
  - `class ApiError(val status: Int, val code: String) : Exception(code)`. Status 0 betyder ingen forbindelse.
  - `class ServerApi(base: String, token: () -> String?)`: `login`, `logout`, `me`, `pull(c, since)`, `push(json)`, `putImage(c, name, file)`, `getImage(c, name, to: File)`. 15 s timeout. Base-adressen normaliseres til at slutte på `/`, og `api/index.php?r=` lægges på.
  - `class ServerRepo(ctx, dao, library)`:
    - `val signedIn: StateFlow<User?>`.
    - `login(base, username, password)` gemmer adresse og token i prefs `server`, henter `me` og samlingerne.
    - `logout(force: Boolean): LogoutResult`. Den synker først. Er der stadig noget usendt og `force` er falsk, gives `LogoutResult.Unsent(n)`, og intet slettes. Ellers kaldes `logout` på serveren (fejl ignoreres), `dao.clearAll()` køres, server-billeder slettes, og prefs ryddes.
    - `sync(collection): SyncOutcome(rejected: List<Rejected>)` under en `Mutex`:
      1. upload `pendingAdd`-filer;
      2. push, hvis `ServerMerge.pending`;
      3. ack;
      4. pull `since = rev`, eller fuld pull (`since = 0`, og rækker, der ikke kom med og ikke er dirty, fjernes), hvis `needsFullPull`;
      5. hent manglende billeder.
    - En 401 fra et hvilket som helst kald logger lokalt ud uden at slette data og sætter `signedIn = null`. Data slettes først, når brugeren logger ud.
    - `hasUnsent(collection?)`.
    - `save(row: ServerRow?, beer: Beer, isNewBeer)` og `removeMine(uid)`, `deleteBeer(uid)` skriver lokalt med `dirty`/`edits` og returnerer straks. View-modellen sætter synk i gang bagefter.
  - `Library.addPhoto(uri, sha = true)` navngiver filen `<sha256>.jpg` efter komprimeringen.

- [ ] **Step 1: Skriv testene** (JVM, uden net): `ServerRepo.diffBeer(old: ServerBeer?, new: Beer): Set<String>` og `diffTasting(old: ServerTasting?, new: Beer): Set<String>` er rene og testes. Kun ændrede felter kommer med, og tal sammenlignes uden afrundingsfejl (`6.5` mod `6.50`). `hasUnsent` testes over en liste med og uden `dirty`/`pending*`.
- [ ] **Step 2: Kør**, og se dem fejle.
- [ ] **Step 3: Implementér** `ServerApi`, `ServerRepo` og backup- og netværksreglerne. Backup-reglerne udelukker `sharedpref/server.xml`. Debug-netværksreglen tillader klartekst for domænet `10.0.2.2` alene. Debug-manifestet peger på den.
- [ ] **Step 4: Kør igen.** Forventet: PASS. Tjek release: `./gradlew -q :app:processReleaseManifest` og `grep -c "networkSecurityConfig\|usesCleartextTraffic" app/build/intermediates/merged_manifests/release/**/AndroidManifest.xml`. Forventet: `0`.
- [ ] **Step 5: Commit** `feat(app): server repository with offline queue`

### Task 6: View-modellen vælger kilde

**Files:**
- Modify: `app/src/main/java/dk/hopdiary/BeerViewModel.kt`, `app/src/main/java/dk/hopdiary/MainActivity.kt`

**Interfaces:**
- Consumes: `ServerRepo`, `ServerView`.
- Produces i `BeerViewModel`:
  - `source: StateFlow<Source>` og `setSource(s)` (gemmes i prefs).
  - `rows: StateFlow<List<ServerRow>?>` (null for `Source.Local`).
  - `all` = lokale øl eller `rows.map { it.beer }`, så `beers`, `wishlist`, `wishCount` og søgning virker uændret.
  - `scopeAll: StateFlow<Boolean>`. `tasted` følger det for server-kilder (`ServerView.tasted`) og er uændret for den lokale.
  - `save`, `delete`, `removeMine` går til `Library` eller `ServerRepo` efter kilde og sætter synk i gang 3 s efter sidste gem.
  - Synk kører ved start, i `onStart` (som fil-synk i dag) og efter gem. Afviste ændringer vises som besked med `rejected_<reason>`.
  - `autoBackup`/`syncOnStart` for fil-backuppen gælder kun den lokale samling, som i dag.
  - `row(id)` giver `ServerRow` til redigeringen.

- [ ] **Step 1: Ingen ny ren logik** (den er testet i Task 3–5). Bliver en hjælper ren, får den en test først.
- [ ] **Step 2: Implementér.** `./gradlew -q assembleDebug testDebugUnitTest`. Forventet: PASS.
- [ ] **Step 3: Røgtest** på emulatoren uden login: listen, redigering, fil-backup og statistik opfører sig som v1.3.
- [ ] **Step 4: Commit** `feat(app): choose between the phone and server collections`

### Task 7: Liste, redigering og "mine / hele samlingen"

**Files:**
- Modify: `app/src/main/java/dk/hopdiary/ui/ListScreen.kt`, `ui/EditScreen.kt`, `ui/StatsScreen.kt`, `ui/MapScreen.kt`, `ui/CalendarScreen.kt`, `ui/AchievementsScreen.kt`, `MainActivity.kt`
- Create: `tools/i18n/t_server.py` (nøglerne til denne og de næste tasks), regenerér med `python tools/i18n/gen.py app/src/main/res --web web/i18n`

**Interfaces:**
- Consumes: `source`, `rows`, `row(id)`, `scopeAll` fra Task 6.
- Produces:
  - **Samlingsvælger** i listens topbjælke, kun når man er logget ind: "På telefonen" + server-samlingerne.
  - **Listelinjen** for server-samlinger: `rating_line` + `rating_mine` som på web, fx "★ 3,5 (2) · din: 4".
  - **Redigering** for server-samlinger:
    - fælles felter øverst, "Din smagning" under, og de andres smagninger (navn, stjerner, dato, sted, noter) som læsning;
    - "Fjern min smagning";
    - "Slet" kun når ingen andre har en smagning, eller for administratorer;
    - dublet-advarsel på navn + bryggeri (`normKey`) med den eksisterende `duplicate_title`, ved siden af stregkode-advarslen.
  - **Skift mine / hele samlingen** (to chips, `scope_mine`/`scope_all`) i statistik, kort, kalender og achievements for server-samlinger.

- [ ] **Step 1: Ingen ny ren logik.** Røgtesten er beviset. Opstår der en ren hjælper, får den en test først.
- [ ] **Step 2: Implementér.**
- [ ] **Step 3: Røgtest** på emulatoren mod den lokale PHP-server (SQLite, `http://10.0.2.2:8090/`, brugeren `allan`/`hemmelig1` fra fixtures):
  - listen viser samme linjer som web-appen;
  - Puddis smagning (lavet på web) vises som læsning;
  - slet-knappen er skjult;
  - "Fjern min smagning" virker;
  - chips skifter statistikken.
- [ ] **Step 4: Commit** `feat(app): server collections in list, editor and stats`

### Task 8: Indstillinger: server, første upload, import og eksport

**Files:**
- Modify: `ui/SettingsScreen.kt`, `ui/ListScreen.kt` (menuens import og eksport), `BeerViewModel.kt`, `MainActivity.kt`, `tools/i18n/t_server.py`

**Interfaces:**
- Produces:
  - **Afsnittet "Server"** i Indstillinger:
    - Logget ud: adresse (forudfyldt `https://sideneksistererikke.dk/hopdiary/`), brugernavn, adgangskode og "Log ind". Fejl vises med samme tekster som web (`bad_login`, `too_many_attempts`, `network_error`).
    - Logget ind: "Logget ind som <navn> på <vært>", "Synk nu", sidste synk-status og "Log ud". Ved `Unsent(n)` vises en dialog: "n ændringer er ikke sendt. Log ud alligevel?" med "Log ud og slet" (kalder `logout(force = true)`) og "Annullér".
  - **Første login:** har "På telefonen" øl, tilbyder en dialog at uploade dem til en valgt samling. Den bruger `ServerImport.plan`, og lokale billeder kopieres til `<sha256>.jpg`. Teksten viser `import_preview` med tallene. Den lokale samling bliver liggende urørt.
  - **Import og eksport** i menuen virker på den valgte kilde. Server: import via `ServerImport.plan`, eksport af mine øl som Beer Library-zip (`LegacyBackup.write` på `ServerView.tasted(rows, all = false)` + ønsker). Lokal: som i dag.
  - Fil-backup-afsnittet får linjen "Gælder samlingen På telefonen", når man er logget ind.

- [ ] **Step 1: Skriv testen** for den rene del: `ServerImport.localEntries(beers: List<Beer>): List<Pair<Beer, List<String>>>`. Den giver lokale øl i import-planens form, så første upload og fil-import bruger samme plan.
- [ ] **Step 2: Kør**, og se den fejle. **Step 3: Implementér.** Kør igen: PASS.
- [ ] **Step 4: Røgtest** på emulatoren mod den lokale server:
  - log ind, upload 3 lokale øl med billeder, og se dem på web med billeder;
  - flytilstand, ret en øl, prøv at logge ud → advarslen vises → annullér;
  - net på → synk → log ud uden advarsel;
  - "På telefonen" er urørt.
- [ ] **Step 5: Commit** `feat(app): server sign-in, first upload, import and export`

### Task 9: Ende-til-ende mod MariaDB, opgradering og vejledning

**Files:**
- Modify: `README.md` ("Synkronisering mellem flere telefoner" og "Hop Diary på nettet": telefonens server-login), `app/build.gradle.kts` (`versionName = "2.0"`, `versionCode` + 1)

- [ ] **Step 1: Opgradering:** installér v1.3-release-APK'en fra GitHub på emulatoren, tilføj 3 øl med billeder og fil-backup, og installér det nye build ovenpå. Forventet: samme 3 øl, billeder og backup-status, og ingen server krævet (Review Focus 3).
- [ ] **Step 2: Ende-til-ende** mod MariaDB (database `hopdiary_e2e`, `php -d extension=pdo_mysql -S 0.0.0.0:8081`), med appen på `http://10.0.2.2:8081/` og web-appen på `http://localhost:8081/`:
  - to medlemmer retter forskellige felter af samme øl, det ene offline → begge rettelser står bagefter (Review Focus 1);
  - Puddi har en smagning, og allan prøver at slette øllen på telefonen → beskeden `rejected_has_other_tastings`, og øllen er tilbage efter synk (Review Focus 5);
  - billeder taget på telefonen ses på web og omvendt.
- [ ] **Step 3: Kør alle tests:** `./gradlew -q testDebugUnitTest connectedDebugAndroidTest`, `node --test "web/tests/*.test.js"`, `php -d extension=pdo_sqlite server/tests/run.php`. Forventet: grønt.
- [ ] **Step 4: Opdatér README.**
- [ ] **Step 5: Commit** `docs(app): server sync on the phone; version 2.0`

Udgivelsen af v2.0 (GitHub-release med APK) og upload til webhotellet sker bagefter, efter brugerens ja.
