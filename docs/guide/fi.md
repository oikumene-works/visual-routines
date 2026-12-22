# Visual Routines – käyttöohje

Versio 1.0.0

Visual Routines on maksuton Android-sovellus, joka opastaa arjen rutiineissa askel kerrallaan.

[Kokeile esimerkkirutiinia](#kokeile-esimerkkirutiinia)

Codex laati ohjeen yhdessä sovelluksen ylläpitäjän kanssa.

**Sisällys**

- [Tee rutiini askel kerrallaan](#tee-rutiini-askel-kerrallaan)
  - [Kokeile esimerkkirutiinia](#kokeile-esimerkkirutiinia)
  - [Palaa edelliseen askeleeseen](#palaa-edelliseen-askeleeseen)
  - [Keskeytä rutiini ja palaa etusivulle](#keskeytä-rutiini-ja-palaa-etusivulle)
  - [Tee rutiini loppuun](#tee-rutiini-loppuun)
- [Jatka kesken jäänyttä rutiinia tai aloita se alusta](#jatka-kesken-jäänyttä-rutiinia-tai-aloita-se-alusta)
  - [Haluatko aloittaa rutiinin alusta?](#haluatko-aloittaa-rutiinin-alusta)
- [Kun jokin ei onnistu](#kun-jokin-ei-onnistu)
  - [Miksi en voi muokata rutiinia?](#miksi-en-voi-muokata-rutiinia)
  - [Mitä teen, jos tallennus epäonnistuu?](#mitä-teen-jos-tallennus-epäonnistuu)
  - [Miksi suoritus ei näy kalenterissa?](#miksi-suoritus-ei-näy-kalenterissa)
  - [Miksi esimerkkirutiini katosi etusivulta?](#miksi-esimerkkirutiini-katosi-etusivulta)
  - [Mitä voin itse kokeilla, jos ongelma toistuu?](#mitä-voin-itse-kokeilla-jos-ongelma-toistuu)
  - [Mitä teen, jos rutiineilla on sama nimi?](#mitä-teen-jos-rutiineilla-on-sama-nimi)
- [Omat rutiinit – luo, muokkaa ja poista](#omat-rutiinit--luo-muokkaa-ja-poista)
  - [Salli muokkaus tai kytke se pois päältä](#salli-muokkaus-tai-kytke-se-pois-päältä)
  - [Luo oma rutiini tyhjästä](#luo-oma-rutiini-tyhjästä)
  - [Muokkaa omaa rutiinia](#muokkaa-omaa-rutiinia)
  - [Lisää askeleeseen valmis kuva](#lisää-askeleeseen-valmis-kuva)
  - [Milloin kuva tarvitsee kuvauksen?](#milloin-kuva-tarvitsee-kuvauksen)
  - [Lisää askeleeseen oma valokuva](#lisää-askeleeseen-oma-valokuva)
  - [Poista kuva askeleesta](#poista-kuva-askeleesta)
  - [Poistitko kuvan vahingossa?](#poistitko-kuvan-vahingossa)
  - [Askeleen tarkennus – lisää, muokkaa tai poista](#askeleen-tarkennus--lisää-muokkaa-tai-poista)
  - [Lisää rutiiniin uusi askel](#lisää-rutiiniin-uusi-askel)
  - [Muuta askelten järjestystä](#muuta-askelten-järjestystä)
  - [Poista tarpeeton askel](#poista-tarpeeton-askel)
  - [Luo oma rutiini toisen pohjalta](#luo-oma-rutiini-toisen-pohjalta)
  - [Muuta rutiinien järjestystä etusivulla](#muuta-rutiinien-järjestystä-etusivulla)
  - [Poista oma rutiini](#poista-oma-rutiini)
- [Suoritushistoria ja kalenterit](#suoritushistoria-ja-kalenterit)
  - [Ota suoritusten tallennus käyttöön](#ota-suoritusten-tallennus-käyttöön)
  - [Mitä suorituksesta tallennetaan?](#mitä-suorituksesta-tallennetaan)
  - [Katso yhden rutiinin suoritukset kalenterista](#katso-yhden-rutiinin-suoritukset-kalenterista)
  - [Mitä luvut yhden rutiinin kalenterin yläpuolella tarkoittavat?](#mitä-luvut-yhden-rutiinin-kalenterin-yläpuolella-tarkoittavat)
  - [Katso kaikkien rutiinien suoritukset samasta kalenterista](#katso-kaikkien-rutiinien-suoritukset-samasta-kalenterista)
  - [Miten avaan kesken jääneen rutiinin suoritushistorian?](#miten-avaan-kesken-jääneen-rutiinin-suoritushistorian)
  - [Mitä eroa on keskeneräisellä, kirjaamista odottavalla ja kirjatulla suorituksella?](#mitä-eroa-on-keskeneräisellä-kirjaamista-odottavalla-ja-kirjatulla-suorituksella)
  - [Kuinka kauan sovellus säilyttää tiedot suorituksistani?](#kuinka-kauan-sovellus-säilyttää-tiedot-suorituksistani)
  - [Muuta suoritusten säilytysaikaa](#muuta-suoritusten-säilytysaikaa)
  - [Kytke suoritusten tallennus pois päältä](#kytke-suoritusten-tallennus-pois-päältä)
  - [Poista kirjaamista odottavia suorituksia](#poista-kirjaamista-odottavia-suorituksia)
  - [Poista yhden rutiinin suoritushistoria](#poista-yhden-rutiinin-suoritushistoria)
- [Esimerkkirutiinien näkyvyys, teema, kieli ja TalkBack](#esimerkkirutiinien-näkyvyys-teema-kieli-ja-talkback)
  - [Piilota tai näytä esimerkkirutiinit](#piilota-tai-näytä-esimerkkirutiinit)
  - [Vaihda sovelluksen teema](#vaihda-sovelluksen-teema)
  - [Vaihda sovelluksen kieli](#vaihda-sovelluksen-kieli)
  - [Valitse askelohjeiden lukukieli (TalkBack)](#valitse-askelohjeiden-lukukieli-talkback)
- [Tietosuoja, tekninen virheloki ja palaute](#tietosuoja-tekninen-virheloki-ja-palaute)
  - [Tarvitsenko käyttäjätilin tai verkkoyhteyden?](#tarvitsenko-käyttäjätilin-tai-verkkoyhteyden)
  - [Tietojen tallennus, varmuuskopiointi ja laitteen vaihto](#tietojen-tallennus-varmuuskopiointi-ja-laitteen-vaihto)
  - [Mihin teknistä virhelokia käytetään?](#mihin-teknistä-virhelokia-käytetään)
  - [Anna palautetta tai ilmoita virheestä](#anna-palautetta-tai-ilmoita-virheestä)

## Tee rutiini askel kerrallaan

### Kokeile esimerkkirutiinia

1. Valitse etusivulta **Liinavaatteiden vaihto**. Näet, että rutiinissa
   on yhdeksän askelta.

   Jos et löydä *Liinavaatteiden vaihto* -rutiinia etusivulta, katso kohta
   [**Piilota tai näytä esimerkkirutiinit**](#piilota-tai-näytä-esimerkkirutiinit).

   Suoritusten tallennus on aluksi pois päältä. Jos haluat tämän suorituksen
   historiaan, [**ota suoritusten tallennus käyttöön**](#ota-suoritusten-tallennus-käyttöön)
   ennen kuin aloitat. Et voi lisätä suoritusta jälkikäteen.

2. Valitse **Aloita**. Ensimmäinen ohje on *Ota päiväpeite pois sängyltä.*
3. Kun olet ottanut päiväpeitteen pois, valitse **Tehty → seuraava askel**.
   Jos sängyssäsi ei ole päiväpeitettä, valitse **Ohita**.

Kummallakin valinnalla pääset toiseen askeleeseen. Näet kuvan ja ohjeen
*Ota peitto pois pussilakanasta.*

### Palaa edelliseen askeleeseen

Voit palata edelliseen askeleeseen valitsemalla **Edellinen**. Palaaminen
ei muuta askelmerkintöjä.

**Miten korjaan vahingossa ohittamani askeleen?**

Teet *Liinavaatteiden vaihto* -esimerkkirutiinia.

Valitsit toisessa askeleessa vahingossa **Ohita**. Näet nyt kolmannen
askeleen ohjeen *Ota tyyny pois tyynyliinasta.*

1. Valitse **Edellinen**. Palaat toiseen askeleeseen. Näet merkinnän
   ”*Merkitty ohitetuksi*” ja ohjeen *Ota peitto pois pussilakanasta.*
2. Kun olet ottanut peiton pois pussilakanasta, valitse **Tehty → seuraava askel**.

Toinen askel on nyt merkitty tehdyksi ja olet jälleen kolmannessa askeleessa.

### Keskeytä rutiini ja palaa etusivulle

Voit keskeyttää rutiinin missä tahansa askeleessa.

1. Valitse **Etusivulle**. Sovellus kysyy ”*Haluatko palata etusivulle?*”

   Kysymyksen alapuolella lukee tavallisesti ”*Voit jatkaa myöhemmin tästä
   askeleesta.*”

   Jos sovellus varoittaa, että **jatkamiskohta voi kadota**, kirjoita
   tarvittaessa muistiin, mihin askeleeseen jäit.

2. Jos haluat keskeyttää rutiinin, valitse **Palaa etusivulle**. Jos haluat
   jatkaa heti, valitse **Jatka rutiinia**.

Etusivulla tunnistat kesken jääneen rutiinin otsikosta
**Keskeneräinen suoritus**.

Jos esimerkiksi keskeytit *Liinavaatteiden vaihto* -rutiinin kolmannessa
askeleessa, voit jatkaa sitä myöhemmin valitsemalla **Jatka askeleesta 3**.

### Tee rutiini loppuun

Kun olet tehnyt askeleen, valitse **Tehty → seuraava askel**. Jos haluat
jättää askeleen väliin, valitse **Ohita**.

Valitse viimeisen askeleen kohdalla **Tehty** tai **Ohita**.

**Milloin suoritus kirjataan historiaan?**

Suoritusten tallennus on aluksi pois päältä. Silloin sovellus ei kysy
kirjaamisesta eikä kirjaa suoritusta historiaan.

Voit [**ottaa suoritusten tallennuksen käyttöön**](#ota-suoritusten-tallennus-käyttöön)
jokaiselle rutiinille erikseen.

Kun suoritusten tallennus on käytössä tälle rutiinille,

- jos merkitsit kaikki askeleet tehdyiksi, sovellus kirjaa suorituksen
  historiaan automaattisesti.
- jos yksikin askel jäi ohitetuksi, sovellus kysyy ”*Kirjataanko suoritus
  historiaan?*” Valitse **Kirjaa suoritus** tai **Älä kirjaa**.

Jos valitset **Älä kirjaa**, et voi lisätä kyseistä suoritusta historiaan
jälkikäteen.

Jos valitsit **Aloita ilman tallennusta**, sovellus ei kysy kirjaamisesta
eikä kirjaa suoritusta historiaan.

Lopuksi näet tekstin ”*Rutiini päättyi*”. Tavallisesti voit valita
**Palaa etusivulle** tai **Tee tämä rutiini uudelleen**.

Jos kirjaaminen ei onnistu, katso kohta
[**Mitä teen, jos tallennus epäonnistuu?**](#mitä-teen-jos-tallennus-epäonnistuu)

## Jatka kesken jäänyttä rutiinia tai aloita se alusta

1. Etsi etusivulta rutiini, jota haluat jatkaa. Kesken jääneet rutiinit
   näkyvät ennen muita rutiineja. Tunnistat ne otsikosta **Keskeneräinen suoritus**.
2. Valitse rutiinin nimen alta painike, jossa lukee **Jatka askeleesta**
   ja askeleen numero.

Jos esimerkiksi *Liinavaatteiden vaihto* jäi kesken toisessa askeleessa,
sen kohdalla näkyy painike **Jatka askeleesta 2**.

Rutiini jatkuu painikkeessa mainitusta askeleesta. Merkinnät tehdyistä
ja ohitetuista askeleista säilyvät.

Jos rutiinin tilalla näkyy **Tarkista nimet**, [**korjaa nimet**](#mitä-teen-jos-rutiineilla-on-sama-nimi)
ennen kuin jatkat. Jatkamiskohta säilyy.

**Miksi rutiini jatkuu eri askeleesta kuin mihin jäin?**

Jos sovellus sulkeutui ennen kuin etenemisesi tallentui, rutiini voi
jatkua viimeksi tallennetusta kohdasta. Myös viimeisimmät askelmerkinnät
voivat puuttua.

### Haluatko aloittaa rutiinin alusta?

Poista ensin keskeneräinen suoritus. Tämän kerran jatkamiskohta ja
askelmerkinnät poistuvat. Rutiini ja sen suoritushistoria säilyvät.

1. Valitse etusivulla rutiinin kohdalta **Poista keskeneräinen suoritus**.
2. Tarkista rutiinin nimi. Jos valitsit väärän rutiinin tai haluat säilyttää
   keskeneräisen suorituksen, valitse **Älä poista**. Jos haluat vahvistaa
   poiston, valitse uudelleen **Poista keskeneräinen suoritus**.

   Jos näet jommankumman seuraavista ilmoituksista, voit yrittää
   poistamista uudelleen.

   - ”*Keskeneräisen suorituksen poistaminen ei onnistunut.*”
   - ”*Sovellus ei pystynyt varmistamaan, poistuiko keskeneräinen suoritus.*”

   Jos haluat edelleen poistaa keskeneräisen suorituksen, valitse
   **Yritä poistaa uudelleen**. Sovellus ei pyydä uutta vahvistusta.

3. Valitse rutiini uudelleen etusivulta ja paina **Aloita**.

**Jos et pääse aloittamaan alusta**

- Jos esimerkkirutiini katosi etusivulta, katso ohje
  [**Näin saat esimerkkirutiinit takaisin näkyviin**](#miksi-esimerkkirutiini-katosi-etusivulta).
- Jos valitsit **Aloita ilman tallennusta** lukuvirheen vuoksi, sovellus
  voi myöhemmin löytää saman rutiinin aiemmin tallennetun jatkamiskohdan.
  Silloin aikaisempi keskeneräinen suoritus palaa etusivulle, kun poistat
  uudemman suorituksen. **Älä poista aikaisempaa suoritusta, jos haluat
  jatkaa sitä myöhemmin.**

## Kun jokin ei onnistu

### Miksi en voi muokata rutiinia?

**Etusivulta puuttuu kynäpainike**

Muokkaus on pois päältä. Katso kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

**Rutiinin tilalla näkyy ”Tarkista nimet”**

Voit [**antaa samannimisille rutiineille eri nimet**](#mitä-teen-jos-rutiineilla-on-sama-nimi),
vaikka suoritus olisi kesken. Sitä ei tarvitse poistaa.

**Rutiinin suoritus on kesken**

Voit muokata rutiinin askeleita, kun olet tehnyt rutiinin loppuun.

Jos et halua jatkaa keskeneräistä suoritusta, voit poistaa sen valitsemalla
etusivulta kyseisen rutiinin kohdalta **Poista keskeneräinen suoritus**.

Tämän kerran jatkamiskohta ja askelmerkinnät poistuvat. Rutiini ja sen
suoritushistoria säilyvät.

**Kyseessä on esimerkkirutiini**

Et voi muokata alkuperäistä esimerkkirutiinia. Voit kuitenkin
[**luoda oman rutiinin esimerkkirutiinin pohjalta**](#luo-oma-rutiini-toisen-pohjalta).

**”Hallitse rutiineja” -sivulla näkyy virheilmoitus**

Jos sovellus ei pysty lukemaan omia rutiinejasi, ne eivät näy luettelossa.

Kynäpainike voi puuttua rutiinin kohdalta myös silloin, kun sovellus ei
pysty tarkistamaan, onko kyseisen rutiinin suoritus kesken.

Jos näet jonkin seuraavista ilmoituksista, valitse **Yritä uudelleen**.

- ”*Sovellus ei pystynyt lukemaan omia rutiinejasi. Siksi ne eivät näy luettelossa.*”
- ”*Sovellus ei pystynyt lukemaan tallennettuja jatkamiskohtia ja askelmerkintöjä.*”
- ”*Kaikkia keskeytyneitä rutiineja ei voitu näyttää.*”

### Mitä teen, jos tallennus epäonnistuu?

**Poistitko väärän askeleen?**

Älä vielä paina **Tallenna** uudelleen. Poisto on voinut tallentua, vaikka
sait virheilmoituksen. Katso kohta [**Poista tarpeeton askel**](#poista-tarpeeton-askel).

**Kun luot tai muokkaat rutiinia**

Valitse uudelleen **Tallenna**. Voit myös jatkaa muokkaamista ja yrittää
tallennusta myöhemmin.

Jos poistut muokkauksesta tallentamatta, voit menettää tekemäsi muutokset.

**Kun etusivulla ei näy, onko suoritus kesken**

Jos sovellus ei saanut luettua suoritushistoriaa, valitse rutiinin
kohdalta **Yritä uudelleen**. Tarkistaminen ei kirjaa suoritusta.

Jos suoritus on kesken, voit jatkaa sitä. Jos se on jo kirjattu tai
odottaa kirjaamista, voit aloittaa uuden suorituksen. Jos tarkistus ei
onnistu, voit käyttää muita rutiineja ja yrittää myöhemmin uudelleen.

**Kun aloitat rutiinin**

Valitse **Yritä tallentaa uudelleen**.

Jos sovellus tarjoaa vaihtoehdon **Aloita ilman tallennusta**, voit tehdä
rutiinin loppuun. Jos sovellus sulkeutuu kesken rutiinin, jatkamiskohta
ei säily. Suoritusta ei myöskään kirjata historiaan.

**Kun teet rutiinia**

Voit jatkaa rutiinin tekemistä. Sovellus yrittää tallentaa etenemisesi
uudelleen, kun siirryt toiseen askeleeseen tai palaat etusivulle.

Jos sovellus sulkeutuu ennen tallennuksen onnistumista, viimeisimmät
askelmerkinnät ja jatkamiskohta voivat kadota.

**Kun rutiini päättyy**

Katso, miten sovelluksen ilmoitus alkaa.

- ”*Tallennusasetuksia ei voitu lukea. Suoritusta ei kirjattu historiaan.*”\
  Valitse **Yritä uudelleen** ennen kuin poistut loppunäkymästä. Kun
  asetusten lukeminen onnistuu, sovellus noudattaa rutiinin tallennusasetusta.
  Jos ilmoitus toistuu, voit yrittää uudelleen.

- ”*Suorituksen kirjaamisen onnistumista ei nyt voitu varmistaa.*”\
  Valitse **Tarkista, onko suoritus kirjattu**.

- ”*Suorituksen kirjaaminen historiaan ei nyt onnistunut.*”\
  Valitse **Yritä kirjata uudelleen**.

Jos sovellus tarjoaa vaihtoehdon **Jätä odottamaan ja siirry etusivulle**,
voit yrittää kirjaamista myöhemmin. Odottavat suoritukset löydät
etusivulta kohdasta **Kirjaamista odottavat suoritukset**.

Jos sovellus varoittaa, että **suorituksen tiedot voivat kadota**, tarkista
kirjaamisen onnistuminen tai yritä kirjaamista uudelleen ennen etusivulle
siirtymistä.

Jos sovellus kysyy ”*Siirrytäänkö etusivulle?*”, voit palata tarkistamaan
tilanteen valitsemalla **Jää loppunäkymään**.

[**Mitä voin itse kokeilla, jos ongelma toistuu?**](#mitä-voin-itse-kokeilla-jos-ongelma-toistuu)

### Miksi suoritus ei näy kalenterissa?

Kalenterissa näkyvät vain suoritushistoriaan kirjatut suoritukset.

**Oliko suoritusten tallennus käytössä?**

Suoritusta ei kirjata historiaan, jos

- tallennus oli pois päältä rutiinin päättyessä
- valitsit **Aloita ilman tallennusta**
- valitsit **Älä kirjaa**.

Tallennuksen ottaminen käyttöön myöhemmin ei lisää aiempia suorituksia
historiaan.

**Katsotko oikeaa päivää?**

Tässä esimerkissä aloitit liinavaatteiden vaihdon lauantaina ja teit sen
loppuun sunnuntaina.

- Jos sovellus kirjasi suorituksen automaattisesti, suoritus näkyy
  sunnuntain kohdalla.
- Jos sovellus kysyi ”*Kirjataanko suoritus historiaan?*”, suoritus näkyy
  sen päivän kohdalla, jolloin valitsit **Kirjaa suoritus**.

Jos esimerkiksi jätit kysymyksen auki sunnuntai-iltana ja valitsit
**Kirjaa suoritus** vasta maanantaiaamuna, suoritus näkyy maanantain
kohdalla.

**Jäikö suoritus odottamaan kirjaamista?**

Jos etusivulla näkyy **Kirjaamista odottavat suoritukset**, valitse se.

Jos odottavia suorituksia on vain yhdestä rutiinista, tarkista rutiinin
nimi ja valitse **Yritä kirjata suoritus** tai **Yritä kirjata suoritukset**.

Jos odottavia suorituksia on useasta rutiinista, sovellus kysyy
”*Mitä odottavia suorituksia yritetään kirjata?*”

- Valitse **Kaikkien rutiinien** ja sitten **Yritä kirjata suoritukset**.
- Tai valitse **Yksittäisen rutiinin**. Valitse haluamasi rutiini
  luettelosta ja sitten **Yritä kirjata rutiinin suoritus** tai
  **Yritä kirjata rutiinin suoritukset**.

Jos sovellus pyytää tarkistamaan nimet, [**korjaa nimet**](#mitä-teen-jos-rutiineilla-on-sama-nimi).
Palaa sitten etusivulta kirjaamista odottaviin suorituksiin ja valitse
uudelleen, mitä suorituksia haluat kirjata.

Kun kirjaamista odottaa yksi suoritus, näet sen suorituspäivän.
Uusi kirjaamisyritys ei muuta suorituspäivää.

Jos esimerkiksi valitsit **Kirjaa suoritus** jo sunnuntaina, suoritus
näkyy kalenterissa sunnuntain kohdalla, vaikka kirjaaminen onnistui vasta
maanantaina.

Jos kirjaaminen ei onnistunut, voit valita **Yritä kirjata odottava
suoritus** tai **Jätä odottamaan ja siirry etusivulle**.

Jos kirjaamisen onnistumista ei voitu varmistaa, valitse **Tarkista,
onko suoritus kirjattu**. Tarkistus ei yritä kirjata suoritusta uudelleen.

[**Mitä voin itse kokeilla, jos ongelma toistuu?**](#mitä-voin-itse-kokeilla-jos-ongelma-toistuu)

**Onko suorituksen säilytysaika päättynyt?**

Voit tarkistaa säilytysajan rutiinin suoritushistoriasta. Säilytysaika
koskee myös kirjaamista odottavia suorituksia.

Kun säilytysaika päättyy, kirjattu suoritus ei enää näy kalenterissa eikä
kirjaamista odottavaa suoritusta voi enää kirjata historiaan.
Katso myös kohta [**Kuinka kauan sovellus säilyttää tiedot suorituksistani?**](#kuinka-kauan-sovellus-säilyttää-tiedot-suorituksistani)

### Miksi esimerkkirutiini katosi etusivulta?

Jos esimerkkirutiinit on piilotettu, keskeneräinen esimerkkirutiini näkyy
silti etusivulla, jotta voit jatkaa sitä myöhemmin.

Kun teet rutiinin loppuun tai poistat keskeneräisen suorituksen, rutiini
katoaa etusivulta.

Piilottaminen ei poista rutiinia eikä sen suoritushistoriaa.

**Näin saat esimerkkirutiinit takaisin näkyviin**

1. Valitse etusivulta **Asetukset** (hammasratas).
2. Valitse **Etusivu**.

   Jos asetuksissa ei näy kohtaa **Etusivu**, muokkaus on pois päältä.
   Tee kohdan [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä)
   vaiheet 2 ja 3.

   Kun olet sallinut muokkauksen, valitse **Takaisin** kerran.
   Palaat asetuksiin. Valitse nyt **Etusivu**.

3. Kytke **Näytä esimerkkirutiinit** päälle.
4. Valitse **Takaisin** kahdesti.

### Mitä voin itse kokeilla, jos ongelma toistuu?

Jos näet virheilmoituksen, noudata ensin ilmoituksessa annettua ohjetta.

**Ennen kuin poistut sovelluksesta**

Tallentamattomat tiedot voivat kadota, jos sovellus sulkeutuu. Jos
tallennus ei onnistu, kirjoita muistiin esimerkiksi tekemäsi muutokset
tai se, mihin askeleeseen jäit.

**Jos tallennus epäonnistuu**

**Älä tyhjennä Visual Routinesin tallennustilaa äläkä poista sovellusta.**
Voit menettää omat rutiinisi ja suoritushistoriasi.

Avaa laitteesi asetukset ja hae sanalla *tallennustila*. Tarkista,
paljonko laitteellasi on vapaata tilaa.

Jos tilaa on vähän, voit esimerkiksi poistaa lataamiasi tiedostoja, joita
et enää tarvitse. Yritä sitten tallentaa uudelleen.

**Jos näit rutiinin lopussa tämän ilmoituksen**

> ”*Tallennusasetuksia ei voitu lukea. Suoritusta ei kirjattu historiaan.*”

Jos olet vielä loppunäkymässä, valitse **Yritä uudelleen**. Jos asetusten
lukeminen ei onnistu ja siirryt etusivulle, suoritus ei jää odottamaan
kirjaamista. Et voi enää kirjata sitä. Voit kuitenkin tarkistaa etusivulta,
onnistuuko asetusten lukeminen nyt.

1. Valitse etusivun yläreunasta painike, jossa on kello ja sitä kiertävä
   nuoli. Se on ensimmäinen painike myös silloin, kun kynäpainiketta ei näy.
   TalkBack lukee painikkeen nimen **Avaa suoritushistoria**.
2. Valitse **Yritä uudelleen**, jos näet ilmoituksen ”*Suoritushistoriaa ei
   nyt voitu lukea.*”

Jos yhteinen kalenteri avautuu, sovellus onnistui tällä kertaa lukemaan
tallennusasetukset.

**Mitä muuta voin kokeilla?**

Kun sinulla ei ole mitään kesken, sulje Visual Routines ja avaa sovellus
uudelleen. Jos ongelma jatkuu, kokeile käynnistää laite uudelleen.

Tarkista myös, onko Visual Routinesiin saatavilla päivitys sieltä,
mistä asensit sovelluksen.

**Jos ongelma jatkuu**

Kiinnitä huomiota siihen, milloin ongelma ilmenee. Epäonnistuuko esimerkiksi
vain yhden tietyn kuvan lisääminen vai käykö samoin muillakin kuvilla?

Voit ilmoittaa ongelmasta ilman virhelokin tietoja. Katso kohta
[**Anna palautetta**](#anna-palautetta-tai-ilmoita-virheestä).

Lue halutessasi myös [**Mihin teknistä virhelokia käytetään?**](#mihin-teknistä-virhelokia-käytetään)

### Mitä teen, jos rutiineilla on sama nimi?

Kun avaat sovelluksen päivityksen jälkeen, näet vertailussa ne omat
rutiinisi, joilla on sama nimi. Nimet muuttuvat vasta, kun tallennat ne.

Jos sinulla on esimerkiksi kaksi rutiinia nimeltä *Aamutoimet*, anna
toiselle uusi nimi. Voit kirjoittaa nimen itse tai antaa sovelluksen
lisätä nimeen numeron. Sen jälkeen voit taas käyttää molempia rutiineja.

Voit käyttää muita rutiineja ja avata asetukset. Jos haluat korjata nimet
myöhemmin, valitse **Etusivulle**. Pääset takaisin vertailuun valitsemalla
etusivulta **Tarkista nimet – 2 rutiinia nimeltä Aamutoimet**.

**Miten erotan rutiinit toisistaan?**

Vertaa rutiinien 1 ja 2 askelia. Jos samannimisiä rutiineja on vähintään
neljä, valitse **Näytä askeleet** kunkin vertailtavan rutiinin kohdalta.

**Jos muokkaus on pois päältä**

Valitse **Avaa asetukset** ja [**salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).
Kun valitset **Takaisin** kahdesti, palaat vertailuun.

**Miten vaihdan nimen itse?**

1. Jos haluat vaihtaa ensimmäisen rutiinin nimen, valitse
   **Vaihda rutiinin 1 nimi**.
2. Kentässä **Rutiinin 1 uusi nimi** lukee *Aamutoimet*. Muuta se
   esimerkiksi muotoon *Aamutoimet arkipäivinä*.
3. Valitse **Tallenna**. Rutiinin 2 nimeksi jää *Aamutoimet*.

Jos nimi on jo käytössä, kokeile esimerkiksi lisätä nimeen sana.
Pelkkä kirjainkoon muuttaminen tai ylimääräinen välilyönti ei riitä.
Uudessa nimessä voi olla enintään 60 merkkiä.

Jos usealla rutiinilla on vielä sama nimi, voit jatkaa yksi kerrallaan
tai numeroida loput. Jo tallentamasi nimet säilyvät.

**Miten numeroin nimet?**

1. Valitse **Numeroi nimet**.
2. Valitse rutiini, joka **säilyttää nimensä**. Jos haluat säilyttää
   rutiinin 1 nimen *Aamutoimet*, paina **Valitse rutiini 1**.
3. Tarkista rutiinin 2 uusi nimi, esimerkiksi *Aamutoimet (2)*.
   Valitse **Tallenna uusi nimi** tai **Peruuta**.

Jos samannimisiä rutiineja on esimerkiksi kymmenen, valitse **Näytä
kaikki uudet nimet (9)**. Sovellus ohittaa jo käytössä olevat nimet.
Tarkista ehdotukset ja valitse **Tallenna 9 uutta nimeä**.

Jos numero ei mahdu nimeen, kirjoita kenttään **Nimi ennen numeroa**
lyhyempi nimi ja valitse **Tarkista uudet nimet**. Valitsemasi rutiini
säilyttää alkuperäisen nimensä.

Jos sovellus ei pysty varmistamaan tallennusta, valitse **Tarkista ja
yritä tarvittaessa uudelleen**.

**Mitä tapahtuu, kun olen korjannut nimet?**

Valitse **Etusivulle**. Voit taas käyttää rutiineja. Jokaisella rutiinilla
säilyvät sen omat askeleet, jatkamiskohta, askelmerkinnät, suoritushistoria
ja kirjaamista odottavat suoritukset.

Jos olit kirjaamassa tai poistamassa odottavia suorituksia, palaa
kohtaan **Kirjaamista odottavat suoritukset** ja tee valinta uudelleen.

Muokkaus pysyy sallittuna, kunnes kytket sen pois päältä asetuksissa.

## Omat rutiinit – luo, muokkaa ja poista

### Salli muokkaus tai kytke se pois päältä

Jos etusivun yläreunassa näkyy kynäpainike **Hallitse rutiineja**,
muokkaus on jo sallittu. Kynä on suoritushistorian ja asetusten välissä.
Kun muokkaus on pois päältä, nämä kaksi painiketta ovat vierekkäin.

Jos kynäpainiketta ei näy, toimi näin.

1. Valitse etusivulta **Asetukset** (hammasratas). Jos valitsit jo
   **Avaa asetukset** nimiä korjatessasi, jatka kohdasta 2.
2. Etsi sivun yläreunasta **Asetukset**-otsikko.

   - Napauta otsikkoa kolme kertaa.
   - Jos käytät TalkBackia, siirry otsikon kohdalle ja aktivoi se kolme kertaa.

   Voit edetä rauhassa. Älä napauta välillä muualle tai vieritä sivua.

3. **Muokkaus**-sivu avautuu. Jos TalkBack sanoo **Takaisin**, kohdistus on
   Takaisin-painikkeessa. Siirry kohtaan **Salli muokkaus** ja kytke se päälle.
4. Valitse **Takaisin** kahdesti. Jos tulit korjaamaan nimiä, palaat
   rutiinien vertailuun. Muuten näet nyt etusivun yläreunassa kynäpainikkeen.

Muokkaus pysyy sallittuna, kunnes kytket sen pois päältä.

**Miten kytken muokkauksen pois päältä?**

Avaa **Muokkaus**-sivu uudelleen toistamalla vaiheet 1 ja 2. Kytke
**Salli muokkaus** pois päältä.

Voit edelleen käyttää rutiineja.

Kuka tahansa laitetta käyttävä voi sallia muokkauksen uudelleen.

### Luo oma rutiini tyhjästä

Tässä esimerkissä luot kolmen askeleen rutiinin nimeltä *Kotoa lähtö*.
Rutiini auttaa sinua muistamaan, mitä otat mukaasi.

Jos etusivun yläreunassa ei näy kynäpainiketta, muokkaus on pois päältä.
Katso silloin ensin kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta **Hallitse rutiineja** (kynäpainike).
2. Valitse otsikon **Luo rutiini** alta **Tyhjästä**.
3. Kirjoita kenttään **Rutiinin nimi** nimeksi *Kotoa lähtö*.
4. Kirjoita kenttään **Askel 1** ohje *Ota puhelin mukaan.*
5. Valitse **Lisää askel** ja kirjoita kenttään **Askel 2** ohje *Ota avaimet mukaan.*
6. Valitse uudelleen **Lisää askel** ja kirjoita kenttään **Askel 3** ohje
   *Ota lompakko mukaan.*
7. Valitse **Tallenna**.

Palaat etusivulle, jossa näet nyt oman rutiinisi *Kotoa lähtö*. Voit
kokeilla sitä heti.

Rutiinissa voi olla myös vain yksi askel. Tallentamista varten rutiinilla
pitää olla nimi ja jokaisella askeleella ohje.

Anna jokaiselle omalle rutiinillesi eri nimi. Uudessa nimessä voi olla
enintään 60 merkkiä. Pelkkä kirjainkoon vaihtaminen tai ylimääräisten
välilyöntien lisääminen ei riitä erottamaan nimiä toisistaan.

Jos nimi on jo käytössä, vaihda se ja valitse uudelleen **Tallenna**.
Kirjoittamasi askelohjeet säilyvät.

### Muokkaa omaa rutiinia

Jos sinulla ei vielä ole omaa rutiinia, katso ensin kohta
[**Luo oma rutiini tyhjästä**](#luo-oma-rutiini-tyhjästä).

1. Valitse etusivulta **Hallitse rutiineja** (kynäpainike).
2. Etsi luettelosta rutiini, jota haluat muokata. Valitse rutiinin
   kohdalta kynäpainike.

   Esimerkiksi *Kotoa lähtö* -rutiinin kohdalla painikkeen nimi on
   **Muokkaa rutiinia ”Kotoa lähtö”**.

Jos kynäpainiketta ei näy etusivulla tai rutiinin kohdalla, katso kohta
[**Miksi en voi muokata rutiinia?**](#miksi-en-voi-muokata-rutiinia)

Voit nyt muuttaa rutiinin nimeä ja askelohjeita sekä lisätä, poistaa
ja järjestää askeleita. Voit myös lisätä askeleisiin kuvia.

Jos vaihdat nimen, valitse enintään 60 merkin pituinen nimi, jota muilla
omilla rutiineillasi ei ole.

Kun olet tehnyt haluamasi muutokset, valitse **Tallenna**.
Jos tallennus onnistuu, palaat sivulle **Hallitse rutiineja**.

Jos et ole vielä painanut **Tallenna**, voit perua kaikki tekemäsi
muutokset. Valitse **Poistu muokkauksesta** ja sen jälkeen
**Poistu tallentamatta**.

Rutiinin suoritushistoria säilyy, vaikka muuttaisit rutiinin nimeä,
lisäisit askeleita tai poistaisit niitä. Jos suoritusten tallennus on
käytössä, uudet suoritukset kirjataan samaan suoritushistoriaan kuin
ennen muokkausta.

### Lisää askeleeseen valmis kuva

Voit käyttää sovelluksen mukana tulevia kuvia myös omissa rutiineissasi.

Tässä esimerkissä lisäät avainten kuvan *Kotoa lähtö* -rutiiniin.
Jos sinulla ei vielä ole omaa rutiinia, katso kohta
[**Luo oma rutiini tyhjästä**](#luo-oma-rutiini-tyhjästä).

1. Avaa haluamasi rutiini muokattavaksi. Katso tarvittaessa kohta
   [**Muokkaa omaa rutiinia**](#muokkaa-omaa-rutiinia).
2. Etsi askel, johon haluat lisätä kuvan. Tässä esimerkissä se on
   **Askel 2**, jonka ohje on *Ota avaimet mukaan.*
3. Valitse askeleen kohdalta **Lisää kuva**. Jos askeleessa on jo kuva,
   valitse **Vaihda kuva**.

   Tässä esimerkissä avautuu sivu **Valitse kuva askeleeseen 2**.

4. Vieritä kohtaan **Valmiit kuvat** ja valitse askeleeseen sopiva kuva.
   Valitse *Kotoa lähtö* -rutiinin toiseen askeleeseen **Avaimet**.

Palaat rutiinin muokkaukseen.

Kun teet rutiinia, kuvan kuvaus ei näy tekstinä. Ruudunlukija, kuten
TalkBack, lukee kuvauksen ääneen, kun siirryt kuvan kohdalle.

Kuvan alapuolella on kysymys
”*Onko kuvassa tärkeää lisätietoa?*”

- Jos kuva kertoo saman asian kuin askelohje, valitse **Ei, askelohje
  riittää**. Näin voit tehdä avainten kuvan kohdalla. Kuva jää näkyviin,
  mutta ruudunlukija ohittaa sen.
- Jos kuvassa on tärkeää tietoa, jota askelohjeessa ei kerrota, valitse
  **Kyllä, kuva tarvitsee kuvauksen**. Katso kohta
  [**Milloin kuva tarvitsee kuvauksen?**](#milloin-kuva-tarvitsee-kuvauksen)

Vastaa kysymykseen jokaisen lisäämäsi kuvan kohdalla, jotta voit
tallentaa rutiinin.

Jos haluat lisätiedon näkyviin askelohjeen alle,
[**lisää askeleeseen tarkennus**](#askeleen-tarkennus--lisää-muokkaa-tai-poista).

Valitse lopuksi **Tallenna**. Jos tallennus onnistuu, palaat sivulle
**Hallitse rutiineja**.

### Milloin kuva tarvitsee kuvauksen?

Kuva tarvitsee kuvauksen, jos se antaa rutiinin käyttäjälle hyödyllistä
tietoa, jota askelohjeessa ei kerrota. Ruudunlukijan käyttäjä saa tämän
tiedon kuvan kuvauksesta.

Kummassakin esimerkissä askelohjeena on *Ota avaimet mukaan.*

**Kuvassa näkyvät vain avaimet.**

Askelohje kertoo jo, mitä pitää ottaa mukaan. Valitse **Ei, askelohje riittää**.

**Valokuvassa näkyy myös, missä avaimia säilytetään.**

Askelohje ei kerro, mistä avaimet löytyvät. Valitse **Kyllä, kuva tarvitsee
kuvauksen** ja kirjoita kenttään **Ääneen luettava kuvaus** esimerkiksi

*Avaimet riippuvat eteisen naulakon vasemmanpuoleisessa koukussa.*

Jos käytät sovelluksen valmista kuvaa, voit käyttää sen valmista kuvausta
tai valita **Kirjoita oma kuvaus**.

Pidä kuvaus lyhyenä ja kerro siinä askeleen kannalta olennainen tieto.

### Lisää askeleeseen oma valokuva

Tässä esimerkissä lisäät *Kotoa lähtö* -rutiiniin valokuvan, jossa avaimet
riippuvat eteisen naulakossa. Voit käyttää myös muuta rutiinia ja siihen
sopivaa valokuvaa.

Jos sinulla ei vielä ole sopivaa valokuvaa, ota se ensin laitteesi kameralla.

1. Avaa haluamasi rutiini muokattavaksi. Katso tarvittaessa kohta
   [**Muokkaa omaa rutiinia**](#muokkaa-omaa-rutiinia).
2. Etsi askel, johon haluat lisätä valokuvan. Tässä esimerkissä se on
   **Askel 2**, jonka ohje on *Ota avaimet mukaan.*
3. Valitse askeleen kohdalta **Lisää kuva**. Jos askeleessa on jo kuva,
   valitse **Vaihda kuva**.
4. Valitse **Valitse kuva laitteelta**. Laitteesi tiedostonvalitsin avautuu.
5. Etsi valokuva ja valitse se.

Jos kuvan kopiointi onnistuu, palaat rutiinin muokkaukseen. Tarkista,
että valokuvan tärkeät yksityiskohdat erottuvat tässä koossa.

Kun teet rutiinia, kuvan kuvaus ei näy tekstinä. Ruudunlukija, kuten
TalkBack, lukee kuvauksen ääneen, kun siirryt kuvan kohdalle.

Vastaa valokuvan alla olevaan kysymykseen ”*Onko kuvassa tärkeää lisätietoa?*”

- Jos valokuva kertoo saman asian kuin askelohje, valitse **Ei, askelohje
  riittää**.
- Jos valokuvassa on tärkeää tietoa, jota askelohjeessa ei kerrota, valitse
  **Kyllä, kuva tarvitsee kuvauksen**. Tässä esimerkissä valokuvasta selviää,
  mistä avaimet löytyvät. Kirjoita kenttään **Ääneen luettava kuvaus**
  esimerkiksi *Avaimet riippuvat eteisen naulakon vasemmanpuoleisessa koukussa.*

Jos haluat lisätiedon näkyviin askelohjeen alle,
[**lisää askeleeseen tarkennus**](#askeleen-tarkennus--lisää-muokkaa-tai-poista).

Valitse lopuksi **Tallenna**. Jos tallennus onnistuu, palaat sivulle
**Hallitse rutiineja**.

Voit käyttää JPEG- ja PNG-kuvia. Animoidut PNG-kuvat eivät käy.

Sovellus tallentaa kuvasta oman kopion ja pienentää kopiota tarvittaessa.
Alkuperäinen valokuva säilyy ennallaan.

**Jos kuvan lisääminen tai vaihtaminen ei onnistu**

Näet virheilmoituksen kuvanvalintasivulla. Tässä esimerkissä sivun nimi on
**Valitse kuva askeleeseen 2**.
Jos askeleessa oli jo kuva, se säilyy ennallaan.

- Jos kuvaa ei voi avata tai kuvamuoto ei käy, valitse toinen kuva.
- Jos kuva on liian suuri, valitse pienempi kuva. Tiedoston koko saa olla
  enintään 32 MiB (noin 33,6 megatavua). Kuvassa saa olla enintään
  100 miljoonaa pikseliä.
- Jos kopion tallennus epäonnistuu, tarkista, onko laitteella vapaata
  tallennustilaa.

Voit yrittää uudelleen painamalla **Valitse kuva laitteelta**.
Voit myös valita **Palaa valitsematta kuvaa**.

[**Mitä voin itse kokeilla, jos ongelma toistuu?**](#mitä-voin-itse-kokeilla-jos-ongelma-toistuu)

### Poista kuva askeleesta

1. Avaa haluamasi rutiini muokattavaksi. Katso tarvittaessa kohta
   [**Muokkaa omaa rutiinia**](#muokkaa-omaa-rutiinia).
2. Etsi askel, josta haluat poistaa kuvan.
3. Valitse askeleen kohdalta **Poista kuva askeleesta**.

Kuva poistuu heti näkyvistä. Askelohje ja mahdollinen tarkennus säilyvät
ennallaan. Kuvan poistaminen askeleesta ei poista alkuperäistä valokuvaa
laitteeltasi.

- Jos poistit kuvan vahingossa, valitse saman askeleen kohdalta
  **Palauta kuva** ennen kuin tallennat rutiinin.

  Jos **Palauta kuva** -painiketta ei enää näy, katso kohta
  [**Poistitko kuvan vahingossa?**](#poistitko-kuvan-vahingossa)

- Jos haluat jättää kuvan pois askeleesta, valitse **Tallenna**.
  Jos tallennus onnistuu, palaat sivulle **Hallitse rutiineja**.

### Poistitko kuvan vahingossa?

Jos askeleen kohdalla näkyy **Palauta kuva**, valitse se. Saat takaisin
kuvan, sen mahdollisen kuvauksen ja ruudunlukijaa koskevan valintasi.

**Jos ”Palauta kuva” -painiketta ei enää näy**

Painike poistuu näkyvistä, kun rutiinin tallennus onnistuu, lopetat
muokkaamisen tai valitset askeleeseen uuden kuvan.

Jos et enää muokkaa rutiinia,
[**avaa rutiini uudelleen muokattavaksi**](#muokkaa-omaa-rutiinia).
Tarkista ensin, onko haluamasi kuva jo paikallaan.

- Jos askeleessa ei ole kuvaa, valitse **Lisää kuva**.
- Jos askeleessa on toinen kuva, valitse **Vaihda kuva**.

Valitse haluamasi kuva. Oman valokuvan voit valita uudelleen, jos se on
edelleen laitteellasi.

Vastaa kysymykseen ”*Onko kuvassa tärkeää lisätietoa?*” Kirjoita
tarvittaessa kuvalle uusi kuvaus.

Valitse lopuksi **Tallenna**.

### Askeleen tarkennus – lisää, muokkaa tai poista

Kun teet rutiinia, tarkennus näkyy askelohjeen alla.
Jos askeleessa on kuva, se säilyy, kun lisäät tarkennuksen.

Esimerkiksi *Kotoa lähtö* -rutiinissa tarkennus voi kertoa, mitkä avaimet
pitää ottaa mukaan.

> **Ota avaimet mukaan.**
>
> Kotiavain ja pyörän avain.

1. Jos et vielä muokkaa rutiinia,
   [**avaa rutiini muokattavaksi**](#muokkaa-omaa-rutiinia).
2. Etsi askel, jonka ohjetta haluat tarkentaa. Tässä esimerkissä se on
   **Askel 2**, jonka ohje on *Ota avaimet mukaan.*
3. Jos askelohjeen alla ei näy **Tarkennus**-kenttää, valitse
   **Lisää tarkennus**.
4. Kirjoita haluamasi teksti kenttään **Tarkennus**. Voit myös muokata
   kentässä jo olevaa tekstiä.
5. Valitse **Tallenna**. Jos tallennus onnistuu, palaat sivulle
   **Hallitse rutiineja**.

**Jos haluat poistaa tarkennuksen**

Valitse askeleen kohdalta **Poista tarkennus** ja sitten **Tallenna**.

Jos pyyhit pelkän tekstin pois, kenttä jää tyhjäksi etkä voi tallentaa
rutiinia. Valitse silloin **Poista tarkennus** tai kirjoita kenttään uusi
tarkennus.

### Lisää rutiiniin uusi askel

1. Jos et vielä muokkaa rutiinia,
   [**avaa rutiini muokattavaksi**](#muokkaa-omaa-rutiinia).
2. Vieritä tarvittaessa rutiinin loppuun ja valitse **Lisää askel**.
   Rutiinin loppuun ilmestyy tyhjä kenttä uutta askelohjetta varten.
3. Kirjoita uuteen kenttään haluamasi askelohje.

   Jos rutiinissa on ennestään kolme askelta, uuden kentän nimi on
   **Askel 4**. Esimerkiksi *Kotoa lähtö* -rutiiniin voit kirjoittaa
   ohjeen *Ota kirjastokirjat mukaan.*

- Jos haluat jättää uuden askeleen viimeiseksi, valitse **Tallenna**.
  Jos tallennus onnistuu, palaat sivulle **Hallitse rutiineja**.
- Jos haluat siirtää uuden askeleen toiseen kohtaan, jatka ennen
  tallentamista kohdasta [**Muuta askelten järjestystä**](#muuta-askelten-järjestystä).

### Muuta askelten järjestystä

Jos et vielä muokkaa rutiinia,
[**avaa rutiini muokattavaksi**](#muokkaa-omaa-rutiinia).

Etsi askel, jonka haluat siirtää.

- Jos haluat siirtää askelta aikaisemmaksi, valitse ylöspäin osoittava
  nuolipainike.
- Jos haluat siirtää askelta myöhemmäksi, valitse alaspäin osoittava
  nuolipainike.

Jokainen painallus siirtää askelta yhden paikan. Myös askeleeseen liitetty
kuva ja tarkennus siirtyvät mukana.

Jos haluat siirtää samaa askelta uudelleen, etsi ensin askelohje sen
uudesta paikasta. Valitse sitten haluamasi nuolipainike.

Tässä esimerkissä *Kotoa lähtö* -rutiinin neljäs askel on *Ota kirjastokirjat
mukaan.* Kun valitset tämän askeleen kohdalta ylöspäin osoittavan
nuolipainikkeen kerran, askeleet ovat seuraavassa järjestyksessä.

1. Ota puhelin mukaan.
2. Ota avaimet mukaan.
3. Ota kirjastokirjat mukaan.
4. Ota lompakko mukaan.

Valitse lopuksi **Tallenna**. Jos tallennus onnistuu, palaat sivulle
**Hallitse rutiineja**.

### Poista tarpeeton askel

Kun olet palauttanut kirjat kirjastoon, voit esimerkiksi poistaa
*Kotoa lähtö* -rutiinista askeleen *Ota kirjastokirjat mukaan.*

1. Jos et vielä muokkaa rutiinia,
   [**avaa rutiini muokattavaksi**](#muokkaa-omaa-rutiinia).
2. Etsi askel, jonka haluat poistaa. Tässä esimerkissä askelohje on
   *Ota kirjastokirjat mukaan.*
3. Valitse askeleen kohdalta roskakoripainike. Askel poistuu heti näkyvistä
   ilman erillistä vahvistusta.

   Jos rutiinissa on vain yksi askel, askeleen roskakoripainike ei ole
   käytettävissä.

4. Tarkista, mikä askel poistui. Jos poistit oikean askeleen, valitse
   **Tallenna**.

Jos tallennus onnistuu, palaat sivulle **Hallitse rutiineja**.

**Poistitko väärän askeleen?**

Jos et ole vielä painanut **Tallenna**, voit perua poiston. Samalla menetät
muutkin tallentamattomat muutokset.

Jos haluat perua poiston, valitse **Poistu muokkauksesta** ja sen jälkeen
**Poistu tallentamatta**.

Jos olet jo painanut **Tallenna**, poisto on voinut tallentua, vaikka
olisit saanut virheilmoituksen. Voit tarvittaessa
[**lisätä askeleen uudelleen**](#lisää-rutiiniin-uusi-askel).

### Luo oma rutiini toisen pohjalta

Voit kopioida oman rutiinisi tai esimerkkirutiinin. Saat muokattavaksesi
kopion kuvineen. Alkuperäinen rutiini säilyy ennallaan.

Voit kopioida myös rutiinin, jonka suoritus on kesken. Keskeneräinen
suoritus ja suoritushistoria jäävät alkuperäiseen rutiiniin.

*Liinavaatteiden vaihto* -esimerkkirutiinissa on kaksi päiväpeitettä
koskevaa askelta. Jos et käytä päiväpeitettä, voit poistaa molemmat
askeleet rutiinin kopiosta.

Jos etusivun yläreunassa ei näy kynäpainiketta, muokkaus on pois päältä.
Katso silloin ensin kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta **Hallitse rutiineja** (kynäpainike).
2. Valitse otsikon **Luo rutiini** alta **Toisen pohjalta**.
3. Jos käytät pohjana omaa rutiiniasi, valitse se ryhmästä **Omat rutiinit**.
   Tässä esimerkissä valitse **Esimerkkirutiinit** ja sitten
   **Liinavaatteiden vaihto**. Löydät esimerkkirutiinit täältä myös silloin,
   kun ne on piilotettu etusivulta.
4. Kentässä **Rutiinin nimi** lukee valmiiksi *Liinavaatteiden vaihto (kopio)*.
   Jos nimi on jo käytössä, sovellus lisää siihen numeron. Voit pitää
   ehdotetun nimen tai vaihtaa sen esimerkiksi nimeksi
   *Liinavaatteiden vaihto ilman päiväpeitettä*.
5. Etsi ensimmäinen askel *Ota päiväpeite pois sängyltä.* Valitse tämän
   askeleen kohdalta roskakoripainike. Askel poistuu heti näkyvistä ilman
   erillistä vahvistusta.
6. Vieritä rutiinin loppuun. Poista samalla tavalla viimeinen askel
   *Levitä päiväpeite sängylle.*
7. Tarkista, että viimeinen askel on **Askel 7** ja sen ohje on
   *Pujota peitto puhtaaseen pussilakanaan.* Valitse **Tallenna**.

Kun kopio on tallennettu, näet uuden rutiinisi aloitusnäkymän.
Jos haluat ensimmäisen suorituksen mukaan historiaan, ota tallennus
käyttöön ennen kuin aloitat rutiinin.

Valitse **Suoritushistoria** ja sitten **Ota tallennus käyttöön**.
Kun olet valinnut säilytysajan, valitse uudelleen **Ota tallennus käyttöön**.

### Muuta rutiinien järjestystä etusivulla

Voit muuttaa omien rutiiniesi järjestystä, kun sinulla on vähintään kaksi
omaa rutiinia. Esimerkkirutiinien järjestystä ei voi muuttaa.

Jos etusivun yläreunassa ei näy kynäpainiketta, muokkaus on pois päältä.
Katso silloin ensin kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta **Hallitse rutiineja** (kynäpainike).
2. Valitse sivun yläreunasta **Muuta rutiinien järjestystä**. Painikkeessa
   on kaksi nuolta, joista toinen osoittaa ylöspäin ja toinen alaspäin.
3. Etsi rutiini, jonka haluat siirtää. Rutiinin nimen vieressä on kaksi
   nuolipainiketta.

   - Jos haluat siirtää rutiinia lähemmäs luettelon alkua, valitse ylöspäin
     osoittava nuolipainike.
   - Jos haluat siirtää rutiinia lähemmäs luettelon loppua, valitse alaspäin
     osoittava nuolipainike.

   Jokainen painallus siirtää rutiinia yhden paikan. Jos haluat siirtää
   samaa rutiinia uudelleen, etsi se ensin uudelta paikaltaan.

   Sovellus tallentaa uuden järjestyksen jokaisen siirron jälkeen.

   Jos ilmoitus alkaa näin, näet edelleen aiemman järjestyksen. Voit
   yrittää samaa siirtoa uudelleen.

   - ”*Sovellus ei pystynyt tallentamaan uutta järjestystä.*”
   - ”*Tallennusta ei voitu varmistaa.*”

4. Kun rutiinit ovat haluamassasi järjestyksessä, valitse **Takaisin**.
   Palaat sivulle **Hallitse rutiineja**.

   Jos haluat palata etusivulle, valitse uudelleen **Takaisin**.

**Miksi rutiinit eivät näy etusivulla siinä järjestyksessä, jonka valitsin?**

Kesken jääneet rutiinit näkyvät etusivulla aina ennen muita rutiineja.
Tunnistat ne otsikosta **Keskeneräinen suoritus**.

Tässä esimerkissä olet valinnut rutiineille seuraavan järjestyksen.

1. Liinavaatteiden vaihto ilman päiväpeitettä
2. Kotoa lähtö

Jos vain *Kotoa lähtö* on kesken, se näkyy näistä kahdesta ensimmäisenä.
Muulloin rutiinit näkyvät valitsemassasi järjestyksessä.

### Poista oma rutiini

**Mitä rutiinin mukana poistuu?**

Tältä laitteelta poistuvat

- rutiini kaikkine askeleineen
- rutiinin koko suoritushistoria
- rutiinin kaikki kirjaamista odottavat suoritukset.

Muiden rutiinien tiedot säilyvät ennallaan.

**Poistamista ei voi perua.**

Jos haluat säilyttää rutiinin ja poistaa vain sen suoritushistorian,
katso kohta [**Poista yhden rutiinin suoritushistoria**](#poista-yhden-rutiinin-suoritushistoria).

**Mitä kuville tapahtuu?**

Kun lisäät rutiiniin oman valokuvan, sovellus tekee siitä kopion.
Alkuperäinen valokuva säilyy tallennuspaikassaan, vaikka poistat rutiinin.

Sovellus voi poistaa kopion, jos sitä ei enää tarvita muissa rutiineissa
tai luonnoksissa.

Myös sovelluksen mukana tulleet kuvat ovat edelleen käytettävissäsi.

**Näin poistat rutiinin**

Jos etusivun yläreunassa ei näy kynäpainiketta, muokkaus on pois päältä.
Katso silloin ensin kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta **Hallitse rutiineja** (kynäpainike).
2. Etsi rutiini, jonka haluat poistaa. Valitse rutiinin kohdalta
   roskakoripainike.

   Esimerkiksi *Kotoa lähtö* -rutiinin kohdalla painikkeen nimi on
   **Poista rutiini ”Kotoa lähtö”**.

3. Sovellus kysyy ”*Poistetaanko tämä rutiini?*” Tarkista, että kysymyksen
   yläpuolella näkyy oikean rutiinin nimi. Jos rutiinilla on kirjattuja tai
   kirjaamista odottavia suorituksia, näet myös niiden lukumäärät.
4. Jos haluat säilyttää rutiinin, valitse **Älä poista**. Jos haluat
   poistaa sen, valitse **Poista rutiini**.

**Mitä teen, jos rutiinin poistamisessa on ongelmia?**

- ”*Suoritushistoriaa ei nyt voitu tarkistaa. Rutiinia ei ole poistettu.*”

  - Jos et halua jatkaa, valitse **Sulje**.
  - Jos haluat jatkaa, valitse **Yritä uudelleen**. Jos suoritushistorian
    tarkistus onnistuu, sovellus pyytää vielä vahvistamaan poistamisen.

- ”*Suoritushistoria on muuttunut. Tarkista tiedot ennen poistamista.*”\
  Rutiinia ei ole poistettu. Tarkista rutiinin nimi ja näkyvissä olevat
  suoritusten lukumäärät.

  - Jos haluat säilyttää rutiinin, valitse **Älä poista**.
  - Jos haluat edelleen poistaa rutiinin, valitse **Poista rutiini**.

- ”*Sovellus ei pystynyt poistamaan rutiinia. Voit yrittää uudelleen.*”

  - Jos haluat säilyttää rutiinin, valitse **Älä poista**.
  - Jos haluat yrittää poistamista uudelleen, valitse **Poista rutiini**.

- ”*Poistamista ei voitu varmistaa. Voit tarkistaa, onko rutiini vielä tallessa.*”\
  Rutiini on voinut jo poistua. Valitse **Tarkista tilanne**.
  Tarkistus ei poista rutiinia.

  Jos tilanne jää epäselväksi, valitse **Sulje**. Sovellus tarkistaa vielä
  kerran, poistuiko rutiini.

  Jos asia ei vieläkään selviä, palaat etusivulle. Rutiini ei silloin näy
  etusivun rutiiniluettelossa, vaikka se olisi tallessa. Valitse
  **Hallitse rutiineja** (kynäpainike), niin sovellus tarkistaa tilanteen
  uudelleen.

Etusivulla voi näkyä seuraava ilmoitus.

> ”*Rutiinin poistaminen keskeytyi. Jos rutiini poistui, myös sen
> suoritushistoria poistetaan. Jos rutiini säilyi, sen historiakin säilyy.*”

Valitse ilmoituksen alapuolelta **Viimeistele suoritushistorian päivitys**.

Sovellus tarkistaa, poistuiko rutiini.

Kirjaamista odottavat suoritukset poistuvat vain, jos rutiini poistui.

[**Mitä voin itse kokeilla, jos ongelma toistuu?**](#mitä-voin-itse-kokeilla-jos-ongelma-toistuu)

**Miksi roskakoripainiketta ei näy?**

Roskakoripainiketta ei näy, jos rutiinin suoritus on kesken. Voit
poistaa rutiinin vasta, kun olet tehnyt sen loppuun tai poistanut
keskeneräisen suorituksen.

Kun poistat keskeneräisen suorituksen, tämän kerran jatkamiskohta ja
askelmerkinnät poistuvat. Rutiini ja sen suoritushistoria säilyvät.

1. Jos olet sivulla **Hallitse rutiineja**, palaa etusivulle valitsemalla
   **Takaisin**. Etsi rutiini ja valitse sen kohdalta **Poista keskeneräinen
   suoritus**.
2. Tarkista rutiinin nimi. Jos valitsit väärän rutiinin tai haluat säilyttää
   keskeneräisen suorituksen, valitse **Älä poista**. Jos haluat vahvistaa
   poiston, valitse uudelleen **Poista keskeneräinen suoritus**.
3. Jos haluat poistaa myös rutiinin, valitse etusivulta **Hallitse rutiineja**
   (kynäpainike). Etsi rutiini ja valitse sen kohdalta roskakoripainike.

Roskakoripainike voi puuttua myös silloin, kun sovellus ei pysty
tarkistamaan, onko rutiinin suoritus kesken.

Jos näet jommankumman seuraavista ilmoituksista, valitse **Yritä uudelleen**.
Tarkistus ei poista rutiinia.

- ”*Sovellus ei pystynyt lukemaan tallennettuja jatkamiskohtia ja askelmerkintöjä.*”
- ”*Kaikkia keskeytyneitä rutiineja ei voitu näyttää.*”

## Suoritushistoria ja kalenterit

### Ota suoritusten tallennus käyttöön

Valitset itse, minkä rutiinien suoritukset sovellus tallentaa. Voit ottaa
tallennuksen käyttöön myös esimerkkirutiineille.

**Ota tallennus käyttöön ennen ensimmäistä suoritusta, jonka haluat
mukaan historiaan.** Aikaisempia suorituksia ei lisätä historiaan jälkikäteen.

Jos haluat esimerkiksi pitää kirjaa koirasi ulkoilutuksista, voit
[**luoda oman rutiinin**](#luo-oma-rutiini-tyhjästä) nimeltä
*Koiran ulkoilutus*. Kun tallennus on käytössä, näet rutiinin kalenterista,
montako ulkoilutusta kullekin päivälle on kirjattu.

Voit ottaa suoritusten tallennuksen käyttöön vain, jos muokkaus on sallittu.
Katso tarvittaessa kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta rutiini, jonka suoritukset haluat tallentaa.

   [**Miten avaan kesken jääneen rutiinin suoritushistorian?**](#miten-avaan-kesken-jääneen-rutiinin-suoritushistorian)

2. Valitse **Suoritushistoria**. Painikkeessa voi lukea myös
   **Tallennettuja suorituksia**, vaikka tallennus olisi tällä hetkellä
   pois päältä.
3. Valitse **Ota tallennus käyttöön**.

   Jos rutiinilla on kirjattuja tai kirjaamista odottavia suorituksia,
   painike on kalenterin alapuolella. Muussa tapauksessa se on kalenterin
   yläpuolella.

   Vieritä sivua tarvittaessa alaspäin.

4. Sovellus kysyy ”*Kuinka kauan tämän rutiinin suorituksia säilytetään?*”

   Valitse säilytysaika.

   - **30 päivää**
   - **90 päivää**
   - **1 vuosi (365 päivää)**
   - **Kunnes poistan historian**

   Ensimmäisellä kerralla sovellus ehdottaa säilytysajaksi **90 päivää**.
   Jos otat tallennuksen uudelleen käyttöön, sovellus ehdottaa tälle
   rutiinille viimeksi valitsemaasi säilytysaikaa. Voit hyväksyä ehdotuksen
   tai valita toisen vaihtoehdon.

   Jos valitset rajatun säilytysajan, sovellus poistaa vanhentuneet
   suoritukset automaattisesti. Sama säilytysaika koskee myös kirjaamista
   odottavia suorituksia.

   [**Kuinka kauan sovellus säilyttää tiedot suorituksistani?**](#kuinka-kauan-sovellus-säilyttää-tiedot-suorituksistani)

5. Valitse uudelleen **Ota tallennus käyttöön**.

   Jos säilytysajan lyhentäminen poistaisi suorituksia, sovellus kertoo
   niiden lukumäärän ja pyytää sinulta vahvistuksen.

   **Poistamista ei voi perua.**

   - Jos haluat säilyttää suoritukset, valitse **Peruuta**. Tallennus pysyy
     pois päältä. Voit palata kohtaan 3 ja valita pidemmän säilytysajan.
   - Jos hyväksyt poistamisen, valitse **Lyhennä aikaa ja poista suorituksia**.

Kun tallennuksen käyttöönotto onnistuu, palaat rutiinin suoritushistoriaan.
Näet siellä tekstin ”*Tässä rutiinissa tallennus on päällä.*”

Voit muuttaa valintojasi myöhemmin.

[**Muuta suoritusten säilytysaikaa**](#muuta-suoritusten-säilytysaikaa)

[**Kytke suoritusten tallennus pois päältä**](#kytke-suoritusten-tallennus-pois-päältä)

### Mitä suorituksesta tallennetaan?

Sovellus tallentaa suoritushistoriaan tiedon siitä, minkä rutiinin teit ja
mille päivälle suoritus kirjattiin.

- Jos sovellus kirjasi suorituksen automaattisesti, suoritus näkyy
  kalenterissa sen päivän kohdalla, jolloin teit rutiinin loppuun.
- Jos sovellus kysyi kirjaamisesta, suoritus näkyy sen päivän kohdalla,
  jolloin valitsit **Kirjaa suoritus**.

Suorituksen päivämäärä ei muutu, vaikka yrittäisit kirjaamista uudelleen
toisena päivänä.

Jokainen kirjattu suoritus saa oman tunnisteen. Näin sovellus erottaa
suoritukset toisistaan, vaikka tekisit saman rutiinin monta kertaa samana
päivänä.

Suoritushistoriaan ei tallenneta kellonaikaa, suorituksen kestoa eikä
tietoa siitä, mitkä askeleet teit ja mitkä ohitit.

**Esimerkki kolmesta suorituksesta samana päivänä**

Tässä esimerkissä olet ottanut suoritusten tallennuksen käyttöön
*Koiran ulkoilutus* -rutiinille.

Ulkoilutat koiran lauantaina kolme kertaa. Aloitat rutiinin jokaisen
lenkin alussa.

Aamulla ja illalla merkitset kaikki askeleet tehdyiksi, joten sovellus
kirjaa suoritukset automaattisesti.

Päivällä ohitat yhden askeleen. Kun sovellus kysyy ”*Kirjataanko suoritus
historiaan?*”, valitset **Kirjaa suoritus**.

Jokaisen ulkoilutuksen jälkeen näet tekstin ”*Suoritus kirjattiin historiaan.*”

Kun valitset *Koiran ulkoilutus* -rutiinin kalenterista kyseisen lauantain,
näet kalenterin alapuolella päivämäärän ja tekstin ”*3 suoritusta*”.

### Katso yhden rutiinin suoritukset kalenterista

Voit avata rutiinin oman kalenterin joko rutiinin aloitussivulta tai
kaikkien rutiinien yhteisestä kalenterista.

[**Katso kaikkien rutiinien suoritukset samasta kalenterista**](#katso-kaikkien-rutiinien-suoritukset-samasta-kalenterista)

1. Valitse etusivulta rutiini, jonka suorituksia haluat katsoa.

   [**Miten avaan kesken jääneen rutiinin suoritushistorian?**](#miten-avaan-kesken-jääneen-rutiinin-suoritushistorian)

2. Valitse **Suoritushistoria**. Jos rutiinilla on tallennettuja suorituksia,
   painikkeessa näkyy myös teksti **Tallennettuja suorituksia**.

   Kun avaat suoritushistorian rutiinin aloitussivulta, näet kuluvan
   kuukauden kalenterin. Tämä päivä on valmiiksi valittuna.

3. Voit valita kalenterista myös jonkin muun päivän.

Kalenterin alapuolella näet, mikä päivä on valittuna ja montako suoritusta
sille päivälle on kirjattu.

Jos kirjattuja suorituksia ei ole, näet lukumäärän sijasta tekstin
”*Tälle päivälle ei ole kirjattu suorituksia.*”

**Mitä päivän numeron alla oleva piste tarkoittaa?**

Piste tarkoittaa, että kyseiselle päivälle on kirjattu vähintään yksi
suoritus.

Tässä esimerkissä *Koiran ulkoilutus* -rutiinista on kirjattu lauantaille
kolme suoritusta.

Lauantain kohdalla on silti vain yksi piste. Kun valitset lauantain, näet
kalenterin alapuolella tekstin ”*3 suoritusta*”.

**Miten näen aikaisempien kuukausien suoritukset?**

Kalenterin yläreunassa on kaksi nuolipainiketta. Niiden välissä näkyvät
kuukauden nimi ja vuosiluku.

- Vasemmalle osoittava nuoli vie edelliseen kuukauteen.
- Oikealle osoittava nuoli vie seuraavaan kuukauteen.

Voit selata kalenteria taaksepäin siihen kuukauteen asti, jolta rutiinin
vanhin säilynyt suoritus on peräisin. Eteenpäin voit selata kuluvaan
kuukauteen asti.

Kun katselet aikaisempaa kuukautta, voit palata suoraan tähän päivään
valitsemalla **Tänään**.

### Mitä luvut yhden rutiinin kalenterin yläpuolella tarkoittavat?

Kun katsot [**yhden rutiinin kalenteria**](#katso-yhden-rutiinin-suoritukset-kalenterista),
näet kuukauden nimen ja vuosiluvun alapuolella, montako suoritusta
rutiinista on kirjattu kyseiselle kuukaudelle.

Jos rutiinilla on tallennettuja suorituksia, näet myös, kuinka monena
päivänä peräkkäin rutiinista on kirjattu vähintään yksi suoritus.

**Esimerkki suoritusten ja niiden peräkkäisten kirjauspäivien laskemisesta**

Tässä esimerkissä on kuukauden toinen sunnuntai. Otit eilen aamulla
*Koiran ulkoilutus* -rutiinin suoritusten tallennuksen käyttöön ensimmäistä
kertaa.

Ulkoilutit koiran eilen kolme kertaa, ja kaikki kolme suoritusta kirjattiin
lauantaille.

Kun avaat rutiinin kalenterin ennen sunnuntain ensimmäistä ulkoilutusta,
näet seuraavat tiedot.

> **3 suoritusta**
>
> Peräkkäisiä kirjattuja päiviä nyt · 1 päivä

Kun sunnuntain ensimmäinen ulkoilutus on kirjattu, luvut muuttuvat näin.

> **4 suoritusta**
>
> Peräkkäisiä kirjattuja päiviä nyt · 2 päivää

Jos ulkoilutat koiran sunnuntaina vielä kahdesti ja molemmat lenkit
kirjataan, suoritusten määrä kasvaa kuuteen. Peräkkäisiä kirjattuja päiviä
on edelleen kaksi.

**Milloin peräkkäisten kirjauspäivien laskeminen alkaa alusta?**

Jos maanantaille ei kirjata yhtään suoritusta, peräkkäisten kirjauspäivien
määrä pysyy kahdessa maanantain loppuun asti.

Jos tiistaille ei ole vielä kirjattu yhtään suoritusta, näet rutiinin
kalenterissa tekstin ”*Ei peräkkäisiä kirjattuja päiviä tällä hetkellä.*”

Kun tiistaille kirjataan ensimmäinen suoritus, päivien laskeminen alkaa
uudelleen yhdestä ja kalenterissa näkyy teksti ”*Peräkkäisiä kirjattuja
päiviä nyt · 1 päivä*”.

**Mitä kalenterin luvut kertovat, kun selaan aikaisempia kuukausia?**

Näet, montako suoritusta rutiinista on kirjattu valitsemallesi kuukaudelle.
Peräkkäisten kirjauspäivien määrä kertoo kuitenkin aina tämänhetkisen
tilanteen.

**Miksi kirjauspäivien määrän edessä lukee joskus ”Vähintään”?**

Tässä esimerkissä otit rutiinin suoritusten tallennuksen käyttöön neljä
kuukautta sitten ja valitsit säilytysajaksi 90 päivää. Viimeisten 90 päivän
aikana rutiinista on kirjattu ainakin yksi suoritus joka päivä, myös tänään.
Rutiinin kalenterissa lukee ”*Peräkkäisiä kirjattuja päiviä nyt · Vähintään
90 päivää*”.

Sana ”Vähintään” kertoo, että peräkkäisiä kirjauspäiviä voi olla enemmän
kuin 90. Sovellus ei voi enää laskea niiden tarkkaa määrää, koska vanhempien
suoritusten säilytysaika on päättynyt.

### Katso kaikkien rutiinien suoritukset samasta kalenterista

Yhteisestä kalenterista voit tarkistaa, montako suoritusta kustakin
rutiinista on kirjattu valitsemallesi päivälle.

1. Valitse etusivun yläreunasta painike, jossa on kello ja sitä kiertävä
   nuoli. Se on ensimmäinen painike myös silloin, kun kynäpainiketta ei näy.
   TalkBack lukee painikkeen nimen **Avaa suoritushistoria**.

   Kaikkien rutiinien yhteinen kalenteri avautuu. Kuukauden nimen ja
   vuosiluvun alapuolella näet, kuinka monesta eri rutiinista kuukaudelle
   on kirjattu suorituksia ja montako suoritusta on yhteensä. Jos valitulle
   kuukaudelle ei ole kirjattu yhtään suoritusta, lukujen tilalla on teksti
   ”*Ei tallennettuja suorituksia*”.

2. Valitse kalenterista päivä, jonka suorituksia haluat katsoa.

Valitsemasi päivän tiedot avautuvat omalle sivulleen. Jos valitset päivän,
jonka numeron alla ei ole pistettä, sivulla lukee ”*Tälle päivälle ei ole
kirjattu suorituksia.*”

**Esimerkki kahden rutiinin suorituksista samana päivänä**

Valitset kalenterista viime lauantain. Päivämäärän alapuolella näet
seuraavat tiedot.

> **2 eri rutiinia · yhteensä 4 suoritusta**
>
> Koiran ulkoilutus · 3
>
> Liinavaatteiden vaihto ilman päiväpeitettä · 1

Rutiinit ovat aakkosjärjestyksessä. Nimen jäljessä oleva luku kertoo,
montako suoritusta rutiinista on kirjattu valitsemallesi päivälle.

**Miten pääsen valitsemani päivän tiedoista yhden rutiinin suoritushistoriaan?**

Jos rivillä lukee **Tarkista nimet**, valitse rivi ja
[**korjaa nimet**](#mitä-teen-jos-rutiineilla-on-sama-nimi). Suoritukset
säilyvät kalenterissa. Avaa sen jälkeen sama päivä uudelleen.

Voit avata suoritushistorian valitsemalla alleviivatun rutiinin nimen.

1. Valitse luettelosta haluamasi rutiini. Voit painaa sen riviä mistä
   kohdasta tahansa.

   Jos valitset lauantain luettelosta esimerkiksi **Koiran ulkoilutus**
   -rutiinin, sen oma kalenteri avautuu. Lauantai on valmiiksi valittuna,
   ja kalenterin alapuolella lukee ”*3 suoritusta*”.

2. Jos haluat palata saman päivän suoritusten luetteloon, valitse **Takaisin**.
3. Luettelosta pääset kaikkien rutiinien yhteiseen kalenteriin
   valitsemalla uudelleen **Takaisin**.

### Miten avaan kesken jääneen rutiinin suoritushistorian?

Kun rutiini on kesken, et pääse sen aloitussivulle suoraan etusivulta.

Voit kuitenkin avata rutiinin suoritushistorian yhteisestä kalenterista.
Siihen riittää, että kalenterissa näkyy yksikin tämän rutiinin suoritus.
Suoritus voi olla miltä kuukaudelta tahansa. Jatkamiskohta ja askelmerkinnät
säilyvät.

1. Valitse etusivun yläreunasta painike, jossa on kello ja sitä kiertävä
   nuoli. Se on ensimmäinen painike myös silloin, kun kynäpainiketta ei näy.
   TalkBack lukee painikkeen nimen **Avaa suoritushistoria**.

2. Valitse yhteisestä kalenterista päivä, jolle on kirjattu etsimäsi rutiinin
   suoritus.

   Jos et muista päivämäärää, kokeile päivää, jonka numeron alla on piste.
   Näet luettelon rutiineista, joista on kirjattu suorituksia valitsemallesi
   päivälle.

   Jos etsimääsi rutiinia ei ole luettelossa, valitse **Takaisin** ja
   kokeile toista päivää. Voit vaihtaa kuukautta kalenterin yläreunassa
   olevilla nuolipainikkeilla.

   Jos rivillä lukee **Tarkista nimet**, valitse rivi ja
   [**korjaa nimet**](#mitä-teen-jos-rutiineilla-on-sama-nimi).
   Palaa sitten saman päivän luetteloon. Jatkamiskohta säilyy.

3. Valitse luettelosta etsimäsi rutiini. Voit painaa sen riviä mistä
   kohdasta tahansa. Rutiinin oma suoritushistoria avautuu. Kalenterissa
   on valmiiksi valittuna sama päivä kuin yhteisessä kalenterissa.

**Entä jos yhteisessä kalenterissa ei näy yhtäkään etsimäni rutiinin
suoritusta?**

Silloin et pääse rutiinin suoritushistoriaan kesken suorituksen. Kun olet
tehnyt rutiinin loppuun, pääset taas sen aloitussivulle valitsemalla
rutiinin etusivulta.

Voit jatkaa rutiinia siitä, mihin jäit. Jos suoritusten tallennus on pois
päältä rutiinin päättyessä, suoritusta ei kirjata historiaan eikä sitä voi
lisätä sinne jälkikäteen.

Voit [**ottaa tallennuksen käyttöön**](#ota-suoritusten-tallennus-käyttöön)
seuraavia suorituksia varten.

### Mitä eroa on keskeneräisellä, kirjaamista odottavalla ja kirjatulla suorituksella?

Tässä esimerkissä olet ottanut suoritusten tallennuksen käyttöön
*Koiran ulkoilutus* -rutiinille.

**Keskeneräinen suoritus**

Olet aloittanut rutiinin, mutta et ole tehnyt sitä loppuun.

Lauantaina keskeytät *Koiran ulkoilutus* -rutiinin toisessa askeleessa ja
palaat etusivulle. Rutiinin nimen yläpuolella lukee **Keskeneräinen suoritus**.

Kun haluat jatkaa siitä, mihin jäit, valitse **Jatka askeleesta 2**.

**Kirjaamista odottava suoritus**

Myöhemmin samana lauantaina jatkat rutiinia ja teet sen loppuun.

Sovellus yrittää kirjata suorituksen historiaan. Jos kirjaaminen ei
onnistu, saatat nähdä seuraavan ilmoituksen.

> ”*Suorituksen kirjaaminen historiaan ei nyt onnistunut.*\
> *Suorituksen tiedot säilyvät säilytysajan loppuun asti. Voit yrittää
> kirjaamista myöhemmin.*”

Valitset **Jätä odottamaan ja siirry etusivulle**.

Sinun ei tarvitse tehdä rutiinia uudelleen.

Jos et halua kirjata suoritusta historiaan, katso kohta
[**Poista kirjaamista odottavia suorituksia**](#poista-kirjaamista-odottavia-suorituksia).

Sunnuntaina yrität kirjaamista uudelleen. Esimerkissä lauantain ulkoilutus
on ainoa kirjaamista odottava suoritus.

1. Valitse etusivulta **Kirjaamista odottavat suoritukset (1)**.
2. Tarkista, että rutiinin nimi on *Koiran ulkoilutus* ja että kohdassa
   **Suorituspäivä** näkyy lauantain päivämäärä.
3. Valitse **Yritä kirjata suoritus**.

[**Mitä voin itse kokeilla, jos ongelma toistuu?**](#mitä-voin-itse-kokeilla-jos-ongelma-toistuu)

**Kirjattu suoritus**

Tässä esimerkissä kirjaaminen onnistuu toisella yrityksellä. Näet seuraavan
ilmoituksen.

> ”*Suoritus on nyt kirjattu historiaan.*”

Suoritus näkyy nyt sekä *Koiran ulkoilutus* -rutiinin omassa kalenterissa
että kaikkien rutiinien yhteisessä kalenterissa.

Vaikka kirjaaminen onnistui vasta sunnuntaina, löydät suorituksen
kummastakin kalenterista lauantain kohdalta.

**Molemmissa kalentereissa lasketaan mukaan vain historiaan kirjatut
suoritukset.**

### Kuinka kauan sovellus säilyttää tiedot suorituksistani?

Voit valita jokaiselle rutiinille erikseen, kuinka kauan sovellus säilyttää
tiedot sen suorituksista.

**Säilytysajan vaihtoehdot**

- **30 päivää**
- **90 päivää**
- **1 vuosi (365 päivää)**
- **Kunnes poistan historian**

Suorituspäivä on ensimmäinen säilytyspäivä.

**Esimerkki 90 päivän säilytysajasta**

Olet valinnut *Koiran ulkoilutus* -rutiinin suoritusten säilytysajaksi
90 päivää.

Lauantaina 12.12.2026 ulkoilutat koiran kolme kertaa, ja kaikki kolme
suoritusta kirjataan samalle päivälle.

- **12.12.2026** on kaikkien kolmen suorituksen ensimmäinen säilytyspäivä.
- **11.3.2027** on 90. ja viimeinen säilytyspäivä.
- **12.3.2027** on ensimmäinen päivä, jolloin nämä kolme lauantain
  suoritusta eivät enää näy suoritushistoriassa.

Vaikka suoritukset eivät enää näy suoritushistoriassa, niiden tiedot voivat
säilyä laitteella vielä jonkin aikaa. Sovellus poistaa tiedot automaattisesti,
joten sinun ei tarvitse poistaa niitä itse.

**Koskeeko säilytysaika myös kirjaamista odottavia suorituksia?**

Kyllä koskee. Säilytysaika lasketaan aina alkuperäisestä suorituspäivästä.

Jos esimerkiksi lauantain ulkoilutuksen kirjaaminen onnistuu vasta
sunnuntaina, lauantai on silti ensimmäinen säilytyspäivä.

Voit yrittää kirjata odottavan suorituksen historiaan vielä säilytysajan
viimeisenä päivänä.

Jos kirjaaminen ei onnistu ennen säilytysajan päättymistä, suoritus
vanhenee eikä sitä voi enää kirjata historiaan.

**Mistä näen valitsemani säilytysajan?**

1. Valitse etusivulta rutiini, jonka suoritusten säilytysajan haluat
   tarkistaa.

   Jos rutiini on kesken, voit avata sen suoritushistorian yhteisestä
   kalenterista. Siihen riittää, että kalenterissa näkyy yksikin tämän
   rutiinin aikaisempi suoritus.

   Kun avaat suoritushistorian tätä kautta, voit ohittaa kohdan 2. Näet
   säilytysajan rutiinin oman kalenterin alapuolella.

   [**Miten avaan kesken jääneen rutiinin suoritushistorian?**](#miten-avaan-kesken-jääneen-rutiinin-suoritushistorian)

2. Valitse rutiinin aloitussivulta **Suoritushistoria**.

Kun rutiinilla on kirjattuja suorituksia, näet sen oman kalenterin
alapuolella esimerkiksi seuraavat tiedot.

> Vanhin merkintä 12.12.2026 · Säilytysaika 90 päivää

Jos suoritusten tallennus on käytössä ja muokkaus on sallittu, näet
säilytysajan silloinkin, kun rutiinilla ei ole yhtään kirjattua suoritusta.

**Entä jos haluan säilyttää rutiinin kaikki suoritukset?**

Valitse säilytysajaksi **Kunnes poistan historian**. Suoritukset eivät
silloin vanhene automaattisesti.

Jos haluat säilyttää myös aiemmat suoritukset, muuta säilytysaikaa ennen
kuin ne vanhenevat. Jo vanhentuneita suorituksia et saa takaisin.

[**Muuta suoritusten säilytysaikaa**](#muuta-suoritusten-säilytysaikaa)

### Muuta suoritusten säilytysaikaa

Voit valita jokaiselle rutiinille oman säilytysajan.

Voit muuttaa säilytysaikaa vain, jos muokkaus on sallittu.
Katso tarvittaessa kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

Jos suoritusten tallennus on pois päältä, et näe **Vaihda säilytysaikaa**
-painiketta. Voit valita uuden säilytysajan, kun
[**otat tallennuksen uudelleen käyttöön**](#ota-suoritusten-tallennus-käyttöön).

1. Valitse etusivulta rutiini, jonka suoritusten säilytysaikaa haluat
   muuttaa.

   Jos rutiini on kesken, voit avata sen suoritushistorian yhteisestä
   kalenterista. Siihen riittää, että kalenterissa näkyy yksikin tämän
   rutiinin aikaisempi suoritus.

   Kun avaat suoritushistorian tätä kautta, jatka tämän ohjeen kohdasta 3.

   [**Miten avaan kesken jääneen rutiinin suoritushistorian?**](#miten-avaan-kesken-jääneen-rutiinin-suoritushistorian)

2. Valitse rutiinin aloitussivulta **Suoritushistoria**.
3. Valitse kalenterin alapuolelta **Vaihda säilytysaikaa**. Vieritä sivua
   tarvittaessa alaspäin.
4. Sovellus kysyy ”*Kuinka kauan tämän rutiinin suorituksia säilytetään?*”

   Nykyinen säilytysaika on valmiiksi valittuna.

   Valitse uusi säilytysaika.

   - **30 päivää**
   - **90 päivää**
   - **1 vuosi (365 päivää)**
   - **Kunnes poistan historian**

5. Valitse **Tallenna**.

   Jos säilytysajan lyhentäminen poistaisi suorituksia, sovellus kertoo
   niiden lukumäärän ja pyytää sinulta vahvistuksen.

   **Poistamista ei voi perua.**

   - Jos haluat säilyttää suoritukset, valitse **Peruuta**. Säilytysaika
     pysyy ennallaan.
   - Jos hyväksyt poistamisen, valitse **Lyhennä aikaa ja poista suorituksia**.

Kun sovellus on tallentanut muutoksen, palaat rutiinin suoritushistoriaan.
Näet uuden säilytysajan kalenterin alapuolella.

**Esimerkki säilytysajan pidentämisestä**

*Koiran ulkoilutus* -rutiinin suorituksia säilytetään 90 päivää.

Tammikuussa 2027 pidennät säilytysajan 365 päivään, ennen kuin joulukuun
suoritukset vanhenevat.

Näin voit vielä syksyllä 2027 tarkistaa kalenterista, kuinka monta
ulkoilutusta joulukuulle 2026 on kirjattu.

Uusi säilytysaika koskee myös aiemmin kirjattuja ja
[**kirjaamista odottavia suorituksia**](#mitä-eroa-on-keskeneräisellä-kirjaamista-odottavalla-ja-kirjatulla-suorituksella).

Säilytysaika lasketaan edelleen alkuperäisestä suorituspäivästä.

**Säilytysajan pidentäminen ei palauta vanhentuneita suorituksia.**

**Mitä tapahtuu, jos lyhennän säilytysaikaa?**

On 11.1.2027. *Koiran ulkoilutus* -rutiinin suorituksia säilytetään vuoden
ajan.

Valitset uudeksi säilytysajaksi 30 päivää.

Näihin 30 päivään lasketaan kuluva päivä eli 11.1.2027 ja sitä edeltävät
29 päivää.

- Sunnuntai **13.12.2026** kuuluu vielä mukaan.
- Sitä edeltävä lauantai **12.12.2026** jää jakson ulkopuolelle.

Lauantaille on kirjattu kolme koiran ulkoilutusta.

Sovellus kertoo, montako suoritusta poistuisi.\
Jos myös kirjaamista odottavia suorituksia poistuisi, näet niiden
lukumäärän erikseen.

Sovellus pyytää sinulta vahvistuksen.\
Jos vahvistat muutoksen, kaikki kolme lauantaille kirjattua suoritusta
poistuvat pysyvästi.

Jos yhtään suoritusta ei poistu, sovellus ottaa uuden säilytysajan
käyttöön kysymättä vahvistusta.

### Kytke suoritusten tallennus pois päältä

Voit edelleen käyttää rutiinia, vaikka kytket suoritusten tallennuksen pois
päältä. Voit itse valita, säilytätkö vai poistatko tiedot aiemmista
suorituksista.

Kun teet rutiinin loppuun, sovellus tarkistaa, onko suoritusten tallennus
käytössä. Jos tallennus on pois päältä, sovellus ei kirjaa suoritusta
historiaan.

Voit kytkeä tallennuksen pois päältä vain, jos muokkaus on sallittu.
Katso tarvittaessa kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

**Tarkista säilytysaika ennen kuin kytket tallennuksen pois päältä**

Näet valitsemasi säilytysajan rutiinin suoritushistoriassa kalenterin
alapuolella.

Kun kytket tallennuksen pois päältä, säilytysaika pysyy ennallaan. Jos
säilytysaika on 30 päivää, 90 päivää tai yksi vuosi, **sovellus poistaa
suoritukset automaattisesti sitä mukaa kuin ne vanhenevat.**

Tämä koskee sekä kirjattuja että kirjaamista odottavia suorituksia.

**Vaihda säilytysaikaa** -painike katoaa, kun tallennus kytketään pois
päältä.

Jos haluat estää suoritusten automaattisen poistamisen, valitse ensin
säilytysajaksi **Kunnes poistan historian**.

[**Muuta suoritusten säilytysaikaa**](#muuta-suoritusten-säilytysaikaa)

Jos olet jo rutiinin suoritushistoriassa, voit siirtyä suoraan kohtaan 3.

1. Valitse etusivulta rutiini, jonka suorituksia et enää halua tallentaa.

   Jos rutiini on kesken, voit avata sen suoritushistorian yhteisestä
   kalenterista. Siihen riittää, että kalenterissa näkyy yksikin tämän
   rutiinin aikaisempi suoritus.

   [**Miten avaan kesken jääneen rutiinin suoritushistorian?**](#miten-avaan-kesken-jääneen-rutiinin-suoritushistorian)

2. Valitse rutiinin aloitussivulta **Suoritushistoria**.
3. Valitse kalenterin alapuolelta **Kytke tallennus pois**. Vieritä sivua
   tarvittaessa alaspäin.

Tarkista, että näet tekstin ”*Tässä rutiinissa tallennus on pois päältä.*”

Jos rutiinilla on kirjattuja tai kirjaamista odottavia suorituksia, näet
seuraavan kysymyksen.

> ”*Poistetaanko tämän rutiinin historia?*”

Jos haluat säilyttää aikaisemmat suoritukset, valitse **Säilytä historia**.

Kirjatut suoritukset näkyvät edelleen kalenterissa. Myös kirjaamista
odottavat suoritukset säilyvät.

**Entä jos valitsen ”Poista historia”?**

Tämän rutiinin kaikki kirjatut ja kirjaamista odottavat suoritukset
poistuvat pysyvästi tältä laitteelta. Itse rutiini säilyy ennallaan.

**Poistamista ei voi perua.**

Tallennus pysyy pois päältä riippumatta siitä, säilytätkö vai poistatko
historian.

**Mitä teen, jos saan virheilmoituksen?**

- ”*Ei voitu varmistaa, kytkettiinkö tallennus pois.*”\
  Valitse **Tarkista tallennuksen tila**. Tarkistaminen ei muuta
  tallennuksen tilaa.

- ”*Tallennusta ei voitu kytkeä pois. Tallennus on edelleen päällä.*”\
  Valitse **Yritä uudelleen**.

Kummassakin tilanteessa voit myös valita **Palaa suoritushistoriaan**.

[**Mitä voin itse kokeilla, jos ongelma toistuu?**](#mitä-voin-itse-kokeilla-jos-ongelma-toistuu)

**Voinko ottaa tallennuksen myöhemmin uudelleen käyttöön?**

Kyllä. Katso kohta [**Ota suoritusten tallennus käyttöön**](#ota-suoritusten-tallennus-käyttöön).

Sovellus ehdottaa säilytysaikaa, jonka viimeksi valitsit tälle rutiinille.

Jos tallennus oli pois päältä rutiinin päättyessä, suoritusta ei voi lisätä
historiaan jälkikäteen.

### Poista kirjaamista odottavia suorituksia

Voit poistaa kaikki kirjaamista odottavat suoritukset joko yhdestä
rutiinista tai kaikista kerralla.

Itse rutiinit ja jo kirjatut suoritukset säilyvät ennallaan.

**Voinko poistaa vain osan saman rutiinin suorituksista?**

Et, sillä saman rutiinin kaikki kirjaamista odottavat suoritukset
poistetaan kerralla.

Tässä esimerkissä kolme suoritusta odottaa kirjaamista. Kaksi niistä on
*Aamukävely*-rutiinista ja yksi *Iltakävely*-rutiinista.

Voit poistaa molemmat *Aamukävelyn* suoritukset ja jättää *Iltakävelyn*
suorituksen odottamaan kirjaamista.

Et kuitenkaan voi poistaa vain toista *Aamukävelyn* suorituksista.

**Poistamista ei voi perua.**

**Näin poistat kirjaamista odottavia suorituksia**

Voit poistaa suorituksia vain, jos muokkaus on sallittu. Katso
tarvittaessa kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta **Kirjaamista odottavat suoritukset**. Suluissa
   näkyy odottavien suoritusten määrä.

2. Valitse sivun lopusta **Poista kirjaamista odottava suoritus** tai
   **Poista kirjaamista odottavia suorituksia**. Vieritä sivua tarvittaessa
   alaspäin.

3. Jos odottavia suorituksia on vain yhdestä rutiinista, sovellus pyytää
   vahvistamaan poiston. Siirry kohtaan 4.

   Jos odottavia suorituksia on useasta rutiinista, sovellus kysyy\
   ”*Mitkä kirjaamista odottavat suoritukset poistetaan?*”

   - Jos haluat poistaa kaikki odottavat suoritukset, valitse
     **Kaikkien rutiinien**.
   - Jos haluat poistaa vain yhden rutiinin odottavat suoritukset, valitse
     **Yksittäisen rutiinin** ja sen jälkeen haluamasi rutiini luettelosta.

   Jos sovellus pyytää tarkistamaan nimet, [**korjaa nimet**](#mitä-teen-jos-rutiineilla-on-sama-nimi).
   Mitään ei poisteta. Jos haluat edelleen poistaa suorituksia, aloita
   uudelleen kohdasta 1. Tämä koskee myös valintaa **Kaikkien rutiinien**.

4. Tarkista, kuinka monta suoritusta poistetaan.

   - Jos poistat suorituksia yhdestä rutiinista, tarkista myös sen nimi.
   - Jos poistat suorituksia useasta rutiinista, tarkista myös rutiinien
     määrä.

5. Vahvista poistaminen valitsemalla **Poista kirjaamista odottava suoritus**
   tai **Poista kirjaamista odottavat suoritukset**. Jos haluat säilyttää
   suoritukset, valitse **Älä poista**.

Kun poistaminen onnistuu, palaat etusivulle. Siellä näkyy hetken ajan
ilmoitus poistettujen suoritusten määrästä.

**Mitä teen, jos poistamisessa on ongelmia?**

- Jos sovellus ilmoittaa, ettei poisto onnistunut, mitään ei poistettu.

  Voit valita **Yritä poistaa uudelleen**. Sovellus ei pyydä uutta
  vahvistusta.

- ”*Poiston tulosta ei nyt voitu varmistaa.*”\
  Valitse **Tarkista poiston tulos**. Tarkistaminen ei poista suorituksia.

- ”*Kirjaamista odottavat suoritukset ovat muuttuneet. Tarkista tilanne
  etusivulta.*”\
  Valitse **Siirry etusivulle**. Jos suorituksia on vielä odottamassa ja
  haluat poistaa niitä, palaa kohtaan 1.

Myös kahdessa ensimmäisessä tilanteessa voit valita **Siirry etusivulle**.

### Poista yhden rutiinin suoritushistoria

Voit poistaa rutiinin suoritushistorian esimerkiksi silloin, kun haluat
aloittaa suoritusten laskemisen nollasta.

Haluatko poistaa vain ne suoritukset, jotka odottavat kirjaamista?

Katso silloin kohta
[**Poista kirjaamista odottavia suorituksia**](#poista-kirjaamista-odottavia-suorituksia).
Jo kirjatut suoritukset säilyvät ennallaan.

**Mitä tapahtuu, jos poistan rutiinin suoritushistorian?**

Tältä laitteelta poistuvat valitsemasi rutiinin

- kaikki kirjatut suoritukset
- kaikki kirjaamista odottavat suoritukset.

Itse rutiini säilyy ennallaan. Jos sen suoritus on kesken, voit jatkaa
siitä, mihin jäit.

Muiden rutiinien suoritushistoria ei muutu.

**Poistamista ei voi perua.**

**Näin poistat suoritushistorian**

Voit poistaa suoritushistorian vain, jos muokkaus on sallittu.
Katso tarvittaessa kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta rutiini, jonka suoritushistorian haluat poistaa.

   Jos rutiinin tilalla näkyy **Tarkista nimet**, [**korjaa nimet**](#mitä-teen-jos-rutiineilla-on-sama-nimi)
   ja valitse rutiini uudelleen. Nimen vaihtaminen säilyttää historian.

   Jos rutiini on kesken, voit avata sen suoritushistorian yhteisestä
   kalenterista. Siihen riittää, että kalenterissa näkyy yksikin tämän
   rutiinin aikaisempi suoritus.

   Kun avaat suoritushistorian tätä kautta, jatka tämän ohjeen kohdasta 3.

   [**Miten avaan kesken jääneen rutiinin suoritushistorian?**](#miten-avaan-kesken-jääneen-rutiinin-suoritushistorian)

2. Valitse rutiinin aloitussivulta **Suoritushistoria**.
3. Valitse kalenterin alapuolelta **Poista tämän rutiinin historia**.
   Vieritä sivua tarvittaessa alaspäin.

   Painike näkyy, jos rutiinilla on vähintään yksi kirjattu tai
   kirjaamista odottava suoritus.

4. Sovellus kysyy ”*Poistetaanko tämän rutiinin historia?*” Tarkista
   rutiinin nimi sekä kirjattujen ja kirjaamista odottavien suoritusten
   lukumäärät.

   Jos et ole varma, minkä rutiinin historiaa olet poistamassa, valitse
   **Säilytä historia**. Mitään ei poisteta.

5. Vahvista poistaminen valitsemalla **Poista historia**.

Kun poistaminen onnistuu, kalenterin yläpuolella näkyy hetken ajan ilmoitus
”*Tämän rutiinin historia on poistettu.*”

**Pitääkö minun ottaa suoritusten tallennus uudelleen käyttöön?**

Ei, suoritushistorian poistaminen ei muuta tallennusasetusta.

**Mitä teen, jos poistamisessa on ongelmia?**

- ”*Tämän rutiinin historian poisto ei onnistunut.*”\
  Voit valita **Yritä poistaa uudelleen**. Sovellus ei pyydä uutta
  vahvistusta.

- ”*Ei voitu varmistaa, poistettiinko tämän rutiinin historia.*”\
  Valitse **Tarkista, poistettiinko historia**. Tarkistaminen ei poista
  suorituksia.

Kummassakin tilanteessa voit myös valita **Palaa suoritushistoriaan**.

Kalenterin yläpuolella voi näkyä myös ilmoitus ”*Suoritushistoria on
muuttunut. Tarkista tiedot ennen kuin yrität uudelleen.*”

Tarkista, onko rutiinilla vielä kirjattuja tai kirjaamista odottavia
suorituksia. Jos haluat poistaa ne, jatka tämän ohjeen kohdasta 3.

## Esimerkkirutiinien näkyvyys, teema, kieli ja TalkBack

### Piilota tai näytä esimerkkirutiinit

Voit valita, näkyvätkö sovelluksen mukana tulleet esimerkkirutiinit
etusivulla.

Esimerkkirutiinien piilottaminen ei poista niitä eikä niiden
suoritushistoriaa.

Kohta **Etusivu** näkyy asetuksissa vain, jos muokkaus on sallittu.
Katso tarvittaessa kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta **Asetukset** (hammasratas).
2. Valitse **Asetukset**-sivulta **Etusivu**.
3. Jos haluat piilottaa esimerkkirutiinit, kytke **Näytä esimerkkirutiinit**
   pois päältä. Jos haluat ne näkyviin, kytke asetus päälle.
4. Palaa sovelluksen etusivulle valitsemalla **Takaisin** kahdesti.

**Mitä omille rutiineilleni tapahtuu, jos piilotan esimerkkirutiinit?**

Omat rutiinisi näkyvät edelleen etusivulla. Tämä koskee myös rutiineja,
jotka olet luonut esimerkkirutiinien pohjalta.

Voit [**luoda oman rutiinin myös piilotetun esimerkkirutiinin pohjalta**](#luo-oma-rutiini-toisen-pohjalta).

**Miksi jokin esimerkkirutiini näkyy edelleen etusivulla?**

Jos esimerkkirutiinin suoritus on kesken, rutiini jää näkyviin etusivulle.
Näin voit jatkaa sitä myöhemmin.

Kun teet rutiinin loppuun tai poistat keskeneräisen suorituksen, rutiini
katoaa etusivulta.

### Vaihda sovelluksen teema

Teema vaikuttaa esimerkiksi sovelluksen taustan ja tekstin väreihin.

Voit vaihtaa sovelluksen teeman myös silloin, kun muokkaus on pois päältä.

1. Valitse etusivulta **Asetukset** (hammasratas).
2. Valitse **Asetukset**-sivulta **Ulkoasu**.
3. Valitse **Ulkoasu**-sivun kohdasta **Teema** yksi seuraavista.

   - **Seuraa laitteen teemaa** – Sovellus käyttää vaaleaa tai tummaa
     teemaa laitteesi asetusten mukaan.
   - **Vaalea** – Sovellus käyttää aina vaaleaa teemaa.
   - **Tumma** – Sovellus käyttää aina tummaa teemaa.

Valintasi tallentuu automaattisesti.

**Mitä eroa on tumman teeman tyyleillä?**

**Ulkoasu**-sivun kohdassa **Tumman teeman tyyli** on kaksi vaihtoehtoa.

- **Tavallinen** – Tausta on tummanharmaa.
- **Täysmusta** – Tausta on musta.

Voit valita tumman teeman tyylin myös silloin, kun käytössä on vaalea
teema. Näet valitsemasi tyylin, kun tumma teema tulee seuraavan kerran
käyttöön.

Jos haluat nähdä tyylin heti, valitse kohdasta **Teema** vaihtoehto
**Tumma**.

**Voiko sovelluksen teema vaihtua automaattisesti?**

Kyllä. Valitse kohdasta **Teema** vaihtoehto **Seuraa laitteen teemaa**.

Jos olet ajastanut teeman vaihtumisen laitteesi asetuksissa, sovellus
noudattaa samaa aikataulua.

### Vaihda sovelluksen kieli

Oletuksena sovellus seuraa laitteen kieliasetuksia. Voit kuitenkin valita
sovellukselle oman kielen muuttamatta laitteen kieltä.

Voit vaihtaa sovelluksen kielen myös silloin, kun muokkaus on pois päältä.

**Näin vaihdat sovelluksen kielen englanniksi**

1. Valitse etusivulta **Asetukset** (hammasratas).
2. Valitse **Asetukset**-sivulta **Ulkoasu**.
3. Valitse **Ulkoasu**-sivulta **Sovelluksen kieli**. Vieritä sivua
   tarvittaessa alaspäin.

   Kielivalinta avautuu Android-version mukaan joko sovelluksessa tai
   laitteen asetuksissa.

4. Valitse **English** tai haluamasi englannin kieliversio, esimerkiksi
   **English (Finland)**.

Jos valitset **English**, laite saattaa vielä kysyä, minkä maan tai
alueen englantia haluat käyttää.

**Miten vaihdan sovelluksen kielen englannista suomeksi?**

1. Valitse etusivulta **Settings** (hammasratas).
2. Valitse **Settings**-sivulta **Appearance**.
3. Valitse **Appearance**-sivulta **App language**. Vieritä sivua
   tarvittaessa alaspäin.
4. Valitse **Suomi**. Laitteen asetuksissa vaihtoehdon nimi voi olla
   esimerkiksi **Suomi (Suomi)**.

**Miten saan sovelluksen seuraamaan laitteen kieltä?**

Valitse edellä olevista ohjeista se, jossa painikkeiden nimet ovat
samalla kielellä kuin sovelluksessasi. Avaa kielivalinta ohjeen kohtien
1–3 mukaan.

- Jos kielivalinta avautuu sovelluksessa, valitse **Laitteen kieli**.
  Englanniksi vaihtoehdon nimi on **Device language**.
- Jos kielivalinta avautuu laitteen asetuksissa, valitse järjestelmän
  oletuskieli. Vaihtoehdon nimi voi olla suomeksi esimerkiksi
  **Järjestelmän oletusarvo** ja englanniksi **System default**.

**Mitä omille rutiineilleni tapahtuu, jos vaihdan sovelluksen kielen?**

Omien rutiiniesi nimet, askelohjeet ja muut kirjoittamasi tekstit säilyvät
ennallaan. Sovellus ei käännä niitä toiselle kielelle.

**Entä esimerkkirutiineille?**

Kun aloitat esimerkkirutiinin, sen nimi ja askelohjeet ovat sovelluksen
kielellä.

Aloitat esimerkiksi *Liinavaatteiden vaihto* -rutiinin suomeksi. Kesken
suorituksen vaihdat sovelluksen kielen englanniksi. Painikkeiden tekstit
vaihtuvat samalla, mutta askelohjeet säilyvät suomenkielisinä suorituksen
loppuun asti.

Jos aloitat myöhemmin saman esimerkkirutiinin alusta ja sovelluksen kieli
on edelleen englanti, myös askelohjeet ovat englanniksi.

### Valitse askelohjeiden lukukieli (TalkBack)

TalkBack on Androidin ruudunlukija. Se lukee ääneen näytöllä olevia tekstejä.

Voit ottaa TalkBackin käyttöön laitteesi asetuksista. Lukukielen
valitseminen Visual Routinesissa ei kytke TalkBackia päälle.

Lukukieli kertoo TalkBackille, millä kielellä sen on tarkoitus lukea ääneen
askelohjeet, niiden tarkennukset ja kuvien kuvaukset.

Voit valita lukukielen jokaiselle omalle rutiinillesi erikseen.

**Milloin lukukieltä kannattaa vaihtaa?**

Esimerkiksi silloin, kun käytät Visual Routinesia suomeksi mutta olet
kirjoittanut yhden rutiinisi askelohjeet englanniksi.

Rutiinin nimi on *Leaving home* (Kotoa lähtö). Sen ensimmäinen askelohje
on *Take your phone with you.* Suomeksi se tarkoittaa ”Ota puhelin mukaan.”

Jos TalkBack ääntää askelohjeen sanat väärin, kokeile valita rutiinin
lukukieleksi **Englanti**.

**Näin vaihdat askelohjeiden lukukielen**

Voit vaihtaa lukukielen vain, jos muokkaus on sallittu.
Katso tarvittaessa kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta **Hallitse rutiineja** (kynäpainike).
2. Etsi luettelosta rutiini, jonka lukukielen haluat vaihtaa. Valitse
   rutiinin kohdalta kynäpainike.

   Esimerkiksi *Leaving home* -rutiinin kohdalla painikkeen nimi on
   **Muokkaa rutiinia ”Leaving home”**.

3. Valitse rutiinin nimen alapuolelta **Askelohjeiden lukukieli (TalkBack)**.
4. Valitse kieli, jolla askelohjeet on kirjoitettu. Valitse tässä
   esimerkissä **Englanti (English)**. Kun valikko sulkeutuu, näet
   nimen **Englanti**.
5. Valitse **Tallenna**. Jos tallennus onnistuu, palaat sivulle
   **Hallitse rutiineja**.

Jos kynäpainiketta ei näy etusivulla tai rutiinin kohdalla, katso kohta
[**Miksi en voi muokata rutiinia?**](#miksi-en-voi-muokata-rutiinia)

Valitsemasi lukukieli koskee rutiinin kaikkia askelia, myös myöhemmin
lisäämiäsi. Se koskee myös itse kirjoittamiasi kuvien kuvauksia. Jos
käytät kuvan valmista kuvausta, saat sen valitsemallasi kielellä.

Lukukielen vaihtaminen ei muuta sovelluksen kieltä eikä käännä
rutiinin tekstejä.

**Mitä vaihtoehto ”TalkBackin oletus” tarkoittaa?**

Sovellus jättää lukukielen valinnan TalkBackille.

**Entä jos TalkBack ääntää sanat edelleen väärin?**

Kun TalkBack lukee tekstiä ääneen, se käyttää laitteen asetuksissa
valittua puheääntä.

Voit valita Visual Routinesissa lukukieleksi **Englanti**, vaikka
TalkBackin käytettävissä ei olisi englanninkielistä puheääntä.

Lukukielen vaihtaminen Visual Routinesissa ei asenna laitteelle uusia
puheääniä.

Tarkista laitteen puheasetuksista, mitä puheääniä TalkBack voi käyttää.

**Voinko valita lukukielen, vaikka TalkBack ei ole käytössä?**

Kyllä. Voit esimerkiksi valmistella rutiinin toiselle henkilölle, joka
käyttää TalkBackia.

## Tietosuoja, tekninen virheloki ja palaute

### Tarvitsenko käyttäjätilin tai verkkoyhteyden?

Et tarvitse kumpaakaan Visual Routinesin käyttämiseen.

Ilman verkkoyhteyttä voit luoda, muokata ja käyttää rutiineja sekä
tarkastella suoritushistoriaasi.

Visual Routinesilla ei ole lupaa käyttää internetiä.

Sovelluksessa ei ole mainoksia eikä käyttäjien seurantaa.

Jos haluat [**lähettää palautetta sähköpostitse**](#anna-palautetta-tai-ilmoita-virheestä),
laitteesi sähköpostisovellus tarvitsee verkkoyhteyden.

### Tietojen tallennus, varmuuskopiointi ja laitteen vaihto

**Mihin tietoni tallennetaan?**

Visual Routines tallentaa tietosi käyttämällesi laitteelle.

Kun lisäät rutiiniin oman kuvan, sovellus tallentaa siitä kopion omaan
tallennustilaansa. Kuva näkyy rutiinissa myös ilman verkkoyhteyttä.

Alkuperäinen kuva säilyy ennallaan siellä, mistä sovellus sen kopioi.

Sovellus ei lähetä kehittäjilleen rutiineja, kuvia eikä suoritushistoriaa.

**Varmuuskopioidaanko tiedot automaattisesti pilveen?**

Ei varmuuskopioida. Sana ”pilvi” tarkoittaa tässä laitteen ulkopuolella
olevaa tallennustilaa, jota käytetään internetin kautta.

**Voinko tehdä varmuuskopion itse?**

Et voi tehdä varmuuskopiota tällä Visual Routinesin versiolla.

**Jos vaihdan laitetta, siirtyvätkö tiedot mukana?**

Jos käytät Androidin tiedonsiirtoa, myös Visual Routinesin tiedot voivat
siirtyä vanhasta laitteesta uuteen. Molempien laitteiden on tuettava siirtoa.

Sovellus voi siirtyä ilman tietojasi.

Tarkista uudella laitteella, että omat rutiinit, kuvat ja suoritushistoria
ovat siirtyneet. Tarkista myös, että voit jatkaa kesken jääneitä rutiineja.

Tee nämä tarkistukset **ennen kuin** tyhjennät vanhan laitteen tai poistat
siitä Visual Routinesin.

**Mistä löydän tietosuojaselosteen?**

1. Valitse etusivulta **Asetukset** (hammasratas).
2. Valitse **Asetukset**-sivulta **Tietosuoja**.

Voit lukea tietosuojaselosteen myös ilman verkkoyhteyttä.

### Mihin teknistä virhelokia käytetään?

Jos sovellus ei toimi niin kuin pitäisi, virhelokiin tallentuneet tiedot
voivat auttaa selvittämään syyn.

Virheloki on oletuksena pois päältä. Sen käyttö on vapaaehtoista.

Voit aina [ilmoittaa ongelmasta omin sanoin](#anna-palautetta-tai-ilmoita-virheestä) **ilman lokitietoja.**

Kun käynnistät sovelluksen ensimmäisen kerran, näkyviin voi tulla
**Tekninen virheloki** -sivu. Voit silloin valita **Ota virheloki käyttöön**
tai **Älä ota virhelokia käyttöön**.

Voit ottaa virhelokin käyttöön tai poistaa sen käytöstä myöhemmin asetuksissa.

**Mitä virhelokiin tallennetaan?**

Tässä esimerkissä muokkaat rutiinia, mutta sovellus ei pysty tallentamaan
muutoksia.

Jos virheloki on käytössä, sovellus voi tehdä virheestä merkinnän laitteen
Android-lokiin. Merkinnästä voi selvitä, missä vaiheessa tallennusta virhe
ilmeni.

Sovellus ei tallenna lokiin rutiinien nimiä, tekstejä eikä kuvia. Se ei
lähetä lokitietoja minnekään.

**Selviääkö virheen syy automaattisesti, jos otan virhelokin käyttöön?**

Ei, lokitietoja pitää ensin tutkia. Sovelluksen kehittäjät eivät pääse
lukemaan laitteen Android-lokia.

Jos haluat lähettää lokitietoja kehittäjille, poimi Android-lokista vain
kyseiseen virheeseen liittyvät merkinnät. Niiden löytäminen vaatii teknistä
osaamista, joten saatat tarvita apua.

Virheen syy ei aina selviä edes lokitietojen avulla.

**Voinko ottaa virhelokin käyttöön, jos ongelma on jo ilmennyt?**

Kyllä voit. Jos virheloki oli pois päältä virheen sattuessa, sovellus ei
kuitenkaan voi kirjata virhettä lokiin jälkikäteen.

Ongelman selvittämiseksi voi olla tarpeen toistaa samat vaiheet, kun
virheloki on käytössä.

**Älä kuitenkaan toista niitä, jos vaarana on tietojen menettäminen.**
Voit ilmoittaa ongelmasta omin sanoin.

**Näin kytket virhelokin päälle tai pois päältä**

Voit muuttaa virhelokin asetusta vain, jos muokkaus on sallittu.
Katso tarvittaessa kohta [**Salli muokkaus**](#salli-muokkaus-tai-kytke-se-pois-päältä).

1. Valitse etusivulta **Asetukset** (hammasratas).
2. Valitse **Asetukset**-sivulta **Tekninen virheloki**.
3. Vieritä tarvittaessa sivun loppuun. Kytke **Ota virheloki käyttöön**
   -asetus päälle tai pois päältä.

Jos kytket virhelokin pois päältä, sovellus ei enää kirjaa virheitä
Android-lokiin. Se ei poista aiempia merkintöjä.

### Anna palautetta tai ilmoita virheestä

Voit lähettää Visual Routinesin kehittäjille sähköpostia, kun haluat

- ehdottaa uusia ominaisuuksia
- ilmoittaa virheestä
- antaa muuta palautetta.

**Jätä aina henkilökohtaiset ja arkaluonteiset tiedot pois viestistäsi.**

Jos lähetät viestin, vastaanottaja näkee käyttämäsi sähköpostiosoitteen.

Vastausta ei voida luvata.

**Näin lähetät viestin kehittäjille**

1. Valitse etusivulta **Asetukset** (hammasratas).
2. Valitse **Asetukset**-sivulta **Palaute**.
3. Valitse **Palaute**-sivulta **Avaa sähköpostisovellus**.

   Jos näet luettelon sovelluksista, valitse haluamasi sähköpostisovellus.

   Sähköpostisovellus avaa viestiluonnoksen.

   Jos näin ei käy, katso tämän ohjeen lopusta kohta **Entä jos
   viestiluonnos ei avaudu?**

4. Tarkista, että vastaanottajan kohdalla on tämä sähköpostiosoite.

   **visual-routines@oikumene.works**

   Katso tarvittaessa tämän ohjeen lopusta kohta **Entä jos vastaanottajan
   osoite puuttuu tai on väärä?**

5. Jos aihekenttä on tyhjä, voit kirjoittaa
   siihen esimerkiksi *Visual Routines – palaute*.
6. Kirjoita viesti ja lähetä se, kun olet valmis.

Visual Routines ei lähetä viestiä puolestasi eikä liitä siihen rutiinien
tietoja, kuvia tai lokitietoja.

**Mitä kerron virheestä?**

Kerro omin sanoin, mitä olit tekemässä, mitä odotit tapahtuvan ja mitä
tapahtui sen sijaan.

Voit kirjoittaa esimerkiksi näin.

> Lisäsin rutiiniin neljännen askeleen ja valitsin **Tallenna**. Kun avasin
> rutiinin uudelleen, siinä oli edelleen vain kolme askelta.

Sinun ei tarvitse tietää, mistä virhe johtuu. Voit ilmoittaa ongelmasta
ilman virhelokin tietoja.

**Entä jos viestiluonnos ei avaudu?**

Valitse Visual Routinesin **Palaute**-sivulta **Kopioi sähköpostiosoite**.

Aloita uusi viesti sähköpostisovelluksessa tai selaimessa. Liitä kopioimasi
osoite vastaanottajan kohdalle.

Voit myös kirjoittaa osoitteen itse. Löydät sen **Palaute**-sivulta.

Kun olet lisännyt osoitteen, jatka tämän ohjeen kohdasta 4.

**Entä jos vastaanottajan osoite puuttuu tai on väärä?**

Valitse Visual Routinesin **Palaute**-sivulta **Kopioi sähköpostiosoite**.

Palaa viestiluonnokseen. Poista mahdollinen väärä osoite ja liitä
kopioimasi osoite vastaanottajan kohdalle.

Jatka sitten tämän ohjeen kohdasta 5.
