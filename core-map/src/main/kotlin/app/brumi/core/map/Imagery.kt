package app.brumi.core.map

/**
 * Open aerial photos for the satellite map, from bottom to top. Sentinel-2 covers everything at low detail; the
 * government photos of the Netherlands, Belgium, Luxembourg and two German states lie on top where they exist.
 * The WMS services are asked for transparent PNG, so where they have no photo the layer below shows through.
 */
internal object Imagery {
    data class Layer(
        val id: String,
        val tiles: String,
        /** West, south, east, north. */
        val bounds: List<Double>,
        val maxZoom: Int,
        val attribution: String,
    )

    private fun wms(
        base: String,
        layer: String,
    ) = "$base?SERVICE=WMS&VERSION=1.3.0&REQUEST=GetMap&LAYERS=$layer&STYLES=&CRS=EPSG:3857" +
        "&BBOX={bbox-epsg-3857}&WIDTH=256&HEIGHT=256&FORMAT=image/png&TRANSPARENT=TRUE"

    val layers =
        listOf(
            Layer(
                "imagery-sentinel",
                "https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2023_3857/default/g/{z}/{y}/{x}.jpg",
                listOf(-180.0, -85.0, 180.0, 85.0),
                14,
                "Sentinel-2 cloudless 2023 door EOX (bevat gewijzigde Copernicus Sentinel-gegevens 2023)",
            ),
            Layer(
                "imagery-lu",
                "https://wmts1.geoportail.lu/opendata/wmts/ortho_latest/GLOBAL_WEBMERCATOR_4_V3/{z}/{x}/{y}.jpeg",
                listOf(5.73, 49.44, 6.53, 50.19),
                19,
                "geoportail.lu",
            ),
            Layer(
                "imagery-nl",
                "https://service.pdok.nl/hwh/luchtfotorgb/wmts/v1_0/Actueel_orthoHR/EPSG:3857/{z}/{x}/{y}.jpeg",
                listOf(3.2, 50.75, 7.23, 53.7),
                19,
                "PDOK Luchtfoto",
            ),
            Layer(
                "imagery-wallonie",
                wms("https://geoservices.wallonie.be/arcgis/services/IMAGERIE/ORTHO_LAST/MapServer/WMSServer", "0"),
                listOf(2.84, 49.49, 6.41, 50.82),
                19,
                "SPW",
            ),
            Layer(
                "imagery-vlaanderen",
                wms("https://geo.api.vlaanderen.be/OMWRGBMRVL/wms", "Ortho"),
                listOf(2.54, 50.67, 5.92, 51.51),
                19,
                "Digitaal Vlaanderen",
            ),
            Layer(
                "imagery-nrw",
                wms("https://www.wms.nrw.de/geobasis/wms_nw_dop", "nw_dop_rgb"),
                listOf(5.86, 50.32, 9.46, 52.53),
                19,
                "Geobasis NRW",
            ),
            Layer(
                "imagery-ni",
                wms("https://opendata.lgln.niedersachsen.de/doorman/noauth/dop_wms", "ni_dop20"),
                listOf(6.65, 51.29, 11.6, 53.89),
                19,
                "LGLN",
            ),
        )

    /** Credits for the screen, shortest form. */
    const val CREDITS = "Luchtfoto's: PDOK, Digitaal Vlaanderen, SPW, geoportail.lu, Geobasis NRW, LGLN, EOX Sentinel-2"
}

/** Credits to show with the map when a theme uses aerial photos (CC BY and similar). */
const val IMAGERY_CREDITS = Imagery.CREDITS
