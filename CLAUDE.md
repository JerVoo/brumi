# Navigatie-app (Android + Android Auto)

Dit project is een Android-navigatieapp met thema's, live verkeer, snelheidslimieten, flitsers en meldingen, voor telefoon en Android Auto. Regio v1: Nederland, België, Luxemburg en Duitsland.

De opdrachtgever communiceert in het Nederlands. Antwoord en schrijf documentatie in het Nederlands; code, identifiers en commitberichten mogen Engels zijn.

## Referenties in deze repository

- `docs/ontwikkelplan.md` — het volledige ontwikkelplan: scope, benodigdheden, architectuur, thema-engine, fasen 0 t/m 9 met taken en acceptatiecriteria, Android Auto-regels, testen en publicatie, overige thema's, risico's. **Dit is leidend.**
- `prototypes/telefoon.html` — klikbaar prototype van de telefoon-app (open in een browser). Functionele en visuele referentie voor schermindeling, flows (melden, omleiding, rijstroken, matrixborden, aankomst, vrije kaart) en alle thema's.
- `prototypes/android-auto.html` — klikbaar prototype voor Android Auto (800 × 480).
- `ontwerpen/*.dc.html` — losse ontwerpen per thema (staand, liggend, Android Auto). Gebruik ze als visuele referentie voor kleuren, vormen en iconen.

## Werkwijze

1. Werk fase voor fase volgens `docs/ontwikkelplan.md`. Begin met fase 0 en 1. Ga pas naar de volgende fase als de acceptatiecriteria ("Klaar als") gehaald zijn, en laat dat de opdrachtgever bevestigen.
2. Vink taken af in `docs/ontwikkelplan.md` (`- [x]`) zodra ze klaar zijn, en houd onderaan een korte logboeksectie bij met datum en wat er af is.
3. In v1 alleen de klassieke thema's (licht, donker, nacht) plus één intern testthema. De overige thema's komen pas na publicatie.
4. Vraag de opdrachtgever om alles wat alleen hij kan regelen: Play Console-account, serverhuur, domein, API-sleutels (Mapillary, Firebase), testers, juridische toetsing. Ga niet uit van sleutels die er nog niet zijn.
5. Stel bij twijfel over een ontwerpkeuze eerst een vraag, of kies de variant uit het prototype.

## Harde regels

- **Thema's:** geen hardgecodeerde kleuren, vormen, iconen of lettertypes in schermcode. Alles komt uit `ThemeSpec` (tokens, kaartstijl, assets, slots). Een thema moet hele onderdelen kunnen vervangen (tooltip, voertuig, instructiekaart, matrixbord, knoppen).
- **Gedrag hoort niet in een thema.** Thema's bepalen hoe iets eruitziet, nooit wanneer het verschijnt.
- **Elk thema heeft een dag- en nachtkaart** (eis van Android Auto) en haalt de contrasteisen.
- **Duitsland:** flitsers en politiecontroles worden daar niet getoond en kunnen niet gemeld worden (StVO § 23 lid 1c).
- **Geen geheimen in de repository.** Sleutels via `local.properties`, omgevingsvariabelen of CI-secrets; `.gitignore` vanaf de eerste commit.
- **Privacy:** geen herleidbare ritgeschiedenis op de server.
- Elke fase eindigt met een build die op een echte telefoon draait; CI bouwt en test elke pull request (lint, unit tests, screenshottests per thema).

## Techniek (zie het plan voor de onderbouwing)

Kotlin, Jetpack Compose, Hilt, Room, DataStore, Kotlin Flow · Android for Cars App Library (navigatie-categorie) · MapLibre Native Android · Ferrostar · Valhalla en Photon zelf gehost · backend Kotlin (Ktor) of TypeScript met PostgreSQL/PostGIS · `minSdk` 26, `targetSdk` 36.
