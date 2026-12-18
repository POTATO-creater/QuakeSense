package com.zhenzhi.quakesense.feature.map

import org.osmdroid.tileprovider.tilesource.OnlineTileSourceBase
import org.osmdroid.util.MapTileIndex

/**
 * 高德矢量路网瓦片源（替代默认的 OpenStreetMap）。
 *
 * 为什么换：
 *  OSM 官方瓦片服务器 tile.openstreetmap.org 在境内连接被重置（实测 HTTP 000），
 *  地图永远加载不出来。高德 webrd0{1-4}.is.autonavi.com 境内直连稳定（实测 200），
 *  免费、无需 API Key，适合本 App 的低频瓦片请求。
 *
 * 坐标系：高德是 GCJ-02。所有震中坐标在上图前必须经 [CoordTransform] 转换，
 *  否则震中会与底图错位约 300~600 米。见 [QuakeMapView]。
 *
 * 合规：wprd/webrd 系列是 Web 端瓦片，个人低频使用通常无碍，但属于非官方公开接口，
 *  高德保留变更/限流权利。若日后商用或请求量上升，应改接高德官方地图 SDK + Key。
 *  瓦片版权归高德所有，地图页需保留 attribution 标注（见构造函数最后一个参数）。
 */
internal object AmapTileSource : OnlineTileSourceBase(
    /* aName = */ "AMapVector",
    /* aZoomMinLevel = */ 3,
    /* aZoomMaxLevel = */ 18,
    /* aTileSizePixels = */ 256,
    /* aImageFilenameEnding = */ ".png",
    /* aBaseUrl = */ arrayOf(
        "https://webrd01.is.autonavi.com/appmaptile?",
        "https://webrd02.is.autonavi.com/appmaptile?",
        "https://webrd03.is.autonavi.com/appmaptile?",
        "https://webrd04.is.autonavi.com/appmaptile?",
    ),
    /* aCopyright = */ "© 高德地图",
) {
    override fun getTileURLString(pMapTileIndex: Long): String = baseUrl +
        "lang=zh_cn&size=1&scale=1&style=7" +
        "&x=${MapTileIndex.getX(pMapTileIndex)}" +
        "&y=${MapTileIndex.getY(pMapTileIndex)}" +
        "&z=${MapTileIndex.getZoom(pMapTileIndex)}"
}
