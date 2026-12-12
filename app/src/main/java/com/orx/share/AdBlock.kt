package com.orx.share

/**
 * A small built-in ad and tracker blocker for the in-app browser.
 * It blocks requests to well-known advertising and tracking hosts (the page itself is never blocked).
 */
object AdBlock {
    private val hosts = setOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "google-analytics.com",
        "googletagmanager.com", "googletagservices.com", "adservice.google.com", "pagead2.googlesyndication.com",
        "2mdn.net", "admob.com", "adsense.com", "adnxs.com", "adsrvr.org", "adform.net", "advertising.com",
        "adcolony.com", "applovin.com", "unity3d.com.ads", "unityads.unity3d.com", "ironsrc.com", "supersonicads.com",
        "vungle.com", "chartboost.com", "inmobi.com", "mopub.com", "smaato.net", "startapp.com", "tapjoy.com",
        "fyber.com", "pubmatic.com", "rubiconproject.com", "openx.net", "criteo.com", "criteo.net", "taboola.com",
        "outbrain.com", "revcontent.com", "mgid.com", "zedo.com", "casalemedia.com", "indexww.com", "contextweb.com",
        "yieldmo.com", "sharethrough.com", "teads.tv", "media.net", "bidswitch.net", "bidr.io", "lijit.com",
        "sovrn.com", "moatads.com", "adsafeprotected.com", "doubleverify.com", "scorecardresearch.com",
        "quantserve.com", "quantcount.com", "krxd.net", "bluekai.com", "demdex.net", "everesttech.net",
        "exelator.com", "rlcdn.com", "turn.com", "mathtag.com", "serving-sys.com", "eyeota.net", "tapad.com",
        "agkn.com", "adroll.com", "perfectaudience.com", "amazon-adsystem.com", "adsymptotic.com", "adition.com",
        "popads.net", "popcash.net", "propellerads.com", "exoclick.com", "juicyads.com", "trafficjunky.net",
        "trafficfactory.biz", "clickadu.com", "hilltopads.net", "adsterra.com", "richpush.co", "pushwoosh.com",
        "onesignal.com.ads", "ad.gt", "adskeeper.com", "adnium.com", "adspyglass.com", "bidvertiser.com",
        "yllix.com", "a-ads.com", "coinzilla.com", "cointraffic.io", "coinhive.com", "coin-hive.com",
        "crypto-loot.com", "authedmine.com", "jsecoin.com", "hotjar.com", "mouseflow.com", "crazyegg.com",
        "fullstory.com", "luckyorange.com", "inspectlet.com", "mxpnl.com", "segment.io", "amplitude.com",
        "branch.io.ads", "appsflyer.com", "adjust.com", "kochava.com", "singular.net", "flurry.com",
        "facebook.net.ads", "ads.twitter.com", "analytics.twitter.com", "ads.linkedin.com", "ads.pinterest.com",
        "ads.tiktok.com", "analytics.tiktok.com", "ads.yahoo.com", "advertising.yahoo.com", "adtech.yahooinc.com",
        "ads.youtube.com", "ad.doubleclick.net", "stats.g.doubleclick.net", "yandexadexchange.net",
        "an.yandex.ru", "mc.yandex.ru", "adfox.ru", "begun.ru", "mail.ru.ads", "ad.mail.ru", "top-fwz1.mail.ru",
        "adriver.ru", "smi2.ru", "tns-counter.ru", "adlooxtracking.com", "adform.com", "smartadserver.com",
        "adtelligent.com", "improvedigital.com", "gumgum.com", "triplelift.com", "33across.com", "conversantmedia.com",
        "undertone.com", "spotxchange.com", "spotx.tv", "springserve.com", "tremorhub.com", "freewheel.tv",
        "innovid.com", "videohub.tv", "connatix.com", "primis.tech", "vidazoo.com", "ay.delivery",
    )

    /** True when [host] (or a parent domain of it) is on the block list. */
    fun isBlocked(host: String?): Boolean {
        var h = (host ?: return false).lowercase()
        while (h.contains('.')) {
            if (h in hosts) return true
            h = h.substringAfter('.')
        }
        return false
    }
}
