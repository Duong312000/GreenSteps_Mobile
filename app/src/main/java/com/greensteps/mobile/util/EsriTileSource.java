package com.greensteps.mobile.util;

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase;
import org.osmdroid.util.MapTileIndex;

/**
 * Esri World Street Map tile source for OSMDroid.
 * Works reliably on Android devices (Xiaomi HyperOS, Samsung OneUI, Android 7-15)
 * without OpenStreetMap referer blocks or API key watermarks.
 */
public final class EsriTileSource {

    private static final String[] BASE_URLS = new String[]{
            "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/"
    };

    private EsriTileSource() {}

    public static OnlineTileSourceBase create() {
        return new OnlineTileSourceBase(
                "EsriWorldStreetMap",
                2,
                18,
                256,
                "",
                BASE_URLS
        ) {
            @Override
            public String getTileURLString(long pMapTileIndex) {
                return getBaseUrl()
                        + MapTileIndex.getZoom(pMapTileIndex) + "/"
                        + MapTileIndex.getY(pMapTileIndex) + "/"
                        + MapTileIndex.getX(pMapTileIndex);
            }
        };
    }
}
