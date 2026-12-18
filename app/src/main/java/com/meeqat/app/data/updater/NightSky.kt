package com.meeqat.app.data.updater

import androidx.annotation.StringRes
import com.meeqat.app.R

// The 5 × 2 preview sheet follows this order. Only metadata ships in the APK.
internal val skyPreviews = SkyAsset("previews-hd.webp", 473946L, "1fad7d5ccdbbe74b6af0f45c680116ae47ecdcdb8a636053dd7d6248dc4b2741")

internal enum class NightSky(@StringRes val label: Int, val asset: SkyAsset) {
    AURORA(R.string.sky_aurora,
        SkyAsset("aurora-hd.webp", 2530564L, "1cc1f9573d147a3f9640221e8c756a866c98221ee7428347bcbb955fe20fb627")),
    ECLIPSE(R.string.sky_eclipse,
        SkyAsset("eclipse-hd.webp", 1791960L, "1d6039ce2f0c81922692e6abc9722f4406300391a5cf677d7042fbd322d667ca")),
    DUNES(R.string.sky_dunes,
        SkyAsset("dunes-hd.webp", 2773870L, "da5a240db8fa7b943b12e8927036fccd6e88a1cbdd2a414477273816ed744ea3")),
    SANCTUARY(R.string.sky_sanctuary,
        SkyAsset("sanctuary-hd.webp", 3295388L, "048288fc7660acec0abaa13719708b23f9ffe5714f5447c83121ff10c0299dfb")),
    ANDROMEDA(R.string.sky_andromeda,
        SkyAsset("andromeda-hd.webp", 2656344L, "cf275a49d1f35f525f7a9c748d0acd8e94ca355bbb926ad2c621f68e9c5bf563")),
    EARTHRISE(R.string.sky_earthrise,
        SkyAsset("earthrise-hd.webp", 2358794L, "c0db521c5525f8ea63e14f4dfe1cbd617419f4736d60ce68a43de6f1fe690981")),
    NEBULA(R.string.sky_nebula,
        SkyAsset("nebula-hd.webp", 2678348L, "4277c1697a07fd0594fd5258fdc1f745559fd834ae26f8739950945ef086dc6c")),
    COMET(R.string.sky_comet,
        SkyAsset("comet-hd.webp", 2621232L, "4d7b09e704813c394a28f8bf44be271baad5c509d31f7ad77851ce071766f654")),
    RINGS(R.string.sky_rings,
        SkyAsset("rings-hd.webp", 1993726L, "c1bcfc666501ffefd5a185fbf8c5fdc89bf9c34cfa27b4ae67f43ceb5f02ae3e")),
    TIDE(R.string.sky_tide,
        SkyAsset("tide-hd.webp", 3199916L, "1392425e9262c4edec05769dc4254b501d42a1b9460956aa3f83a6abd7b4f930")),
}
