package io.github.ghostedlol.ultilauncher.data.apps

import java.util.Locale

/**
 * Sorts apps into drawer groups from their package name and label, falling back to the
 * category the app declares. First matching rule wins; a user override beats all of them.
 * Pure (no Android calls) so it is unit-tested.
 */
object AppClassifier {

    // ApplicationInfo.CATEGORY_* values, copied so this stays a plain JVM class.
    private const val GAME = 0
    private const val AUDIO = 1
    private const val VIDEO = 2
    private const val IMAGE = 3
    private const val SOCIAL = 4
    private const val NEWS = 5
    private const val MAPS = 6
    private const val PRODUCTIVITY = 7

    private class Rule(val category: AppCategory, val packages: List<String> = emptyList(), val words: List<String> = emptyList())

    /** Exact packages or package prefixes (ending in "."). */
    private val rules = listOf(
        Rule(
            AppCategory.Games,
            packages = listOf(
                "com.mojang.", "com.roblox.client", "com.supercell.", "com.epicgames.", "com.king.", "com.miHoYo.",
                "com.HoYoverse.", "com.activision.", "com.ea.gp.", "com.ea.game.", "com.tencent.ig", "com.dts.freefireth",
                "com.kiloo.", "com.innersloth.", "com.chess", "com.valvesoftware.android.steam.community", "com.nintendo.",
                "com.playstation.", "com.xbox.", "com.gameloft.", "com.rovio.", "com.halfbrick.", "com.zynga.",
                "com.netflix.NGP.", "com.scopely.", "com.playrix.", "com.miniclip.", "com.ketchapp.", "com.voodoo.",
                "com.nianticlabs.", "com.garena.", "com.pubg.", "com.krafton.", "com.riotgames.", "com.blizzard.",
                "com.square_enix.", "com.bandainamcoent.", "com.sega.", "com.ubisoft.", "com.limelight",
                "com.valvesoftware.steamlink",
            ),
        ),
        Rule(
            AppCategory.Communication,
            packages = listOf(
                "com.whatsapp", "com.whatsapp.w4b", "com.google.android.apps.messaging", "com.samsung.android.messaging",
                "com.discord", "com.google.android.gm", "org.telegram.", "org.thoughtcrime.securesms", "com.facebook.orca",
                "com.viber.voip", "jp.naver.line.android", "com.skype.raider", "com.Slack", "com.microsoft.teams",
                "com.google.android.dialer", "com.android.dialer", "com.google.android.contacts", "com.android.contacts",
                "com.google.android.apps.tachyon", "com.microsoft.office.outlook", "ch.protonmail.android",
                "com.google.android.apps.dynamite", "us.zoom.videomeetings", "com.tencent.mm", "com.kakao.talk",
            ),
            words = listOf("messenger", "messages", "chat", "mail"),
        ),
        Rule(
            AppCategory.Social,
            packages = listOf(
                "com.instagram.", "com.facebook.katana", "com.facebook.lite", "com.zhiliaoapp.musically", "com.ss.android.ugc.",
                "com.twitter.android", "com.reddit.frontpage", "com.snapchat.android", "com.instagram.barcelona",
                "xyz.blueskyweb.app", "com.linkedin.android", "com.pinterest", "com.tumblr", "org.joinmastodon.android",
                "com.bereal.ft", "com.discord.social",
            ),
        ),
        Rule(
            AppCategory.Video,
            packages = listOf(
                "app.revanced.android.youtube", "com.google.android.youtube", "com.google.android.apps.youtube.kids", "com.netflix.", "com.amazon.avod.",
                "com.crunchyroll.", "com.disney.disneyplus", "tv.twitch.android.app", "com.plexapp.android", "com.wbd.stream",
                "com.hbo.hbonow", "au.com.stan.and", "au.com.foxtel.binge", "au.com.kayosports", "com.cbs.app",
                "com.paramount.android.pplus", "org.videolan.vlc", "com.mxtech.videoplayer.", "com.tubitv",
                "com.apple.atve.androidtv.appletv", "au.com.seven", "au.com.nine.jumpin", "au.net.abc.iview",
            ),
        ),
        Rule(
            AppCategory.Music,
            packages = listOf(
                "com.spotify.music", "com.google.android.apps.youtube.music", "com.apple.android.music", "com.soundcloud.android",
                "com.aspiro.tidal", "deezer.android.app", "au.com.shiftyjelly.pocketcasts", "com.shazam.android",
                "com.audible.application", "com.amazon.mp3", "com.bandcamp.android",
            ),
        ),
        Rule(
            AppCategory.Tools,
            packages = listOf(
                "com.google.android.deskclock", "com.google.android.calculator", "com.google.android.documentsui",
                "com.android.settings", "com.google.android.apps.recorder", "com.google.android.apps.safetyhub",
                "com.google.android.apps.tips", "com.google.android.apps.pixel.support", "com.android.vending",
                "com.google.android.apps.nbu.files", "com.google.android.apps.wellbeing", "com.android.stk",
                "com.google.android.apps.subscriptions.red", "com.google.android.inputmethod.latin",
                "com.google.android.apps.turbo", "com.google.android.as", "com.android.calculator2",
            ),
            words = listOf("calculator", "clock", "files", "settings", "flashlight", "vpn", "scanner", "launcher", "keyboard"),
        ),
        Rule(
            AppCategory.Photos,
            packages = listOf(
                "com.google.android.GoogleCamera", "com.google.android.apps.photos", "com.android.camera", "com.sec.android.app.camera",
                "com.adobe.lrmobile", "com.niksoftware.snapseed", "com.vsco.cam",
            ),
            words = listOf("camera", "gallery", "photo"),
        ),
        Rule(
            AppCategory.Design,
            packages = listOf(
                "bbl.intl.bambulab.", "com.bambulab.", "com.onshape.", "com.figma.", "com.canva.", "com.adobe.", "com.autodesk.",
                "com.shapr3d.", "com.printables.", "com.prusa3d.", "com.thingiverse.", "com.ultimaker.", "com.ibispaint.",
                "com.medibangpaint", "com.sketchbook", "com.infinitestudio.", "com.tinkercad",
            ),
            words = listOf("3d", "cad", "design", "sketch", "draw", "paint", "print", "slicer", "bambu", "onshape", "figma"),
        ),
        Rule(
            AppCategory.Money,
            packages = listOf(
                "com.paypal.", "com.revolut.", "com.transferwise.", "co.uk.getmondo", "com.starlingbank.", "com.commbank.",
                "org.westpac.", "com.anz.", "au.com.nab.", "au.com.ingdirect.", "au.com.up.money", "com.afterpaymobile",
                "au.com.zip.", "com.coinbase.", "com.binance.", "com.robinhood.", "com.stake.", "com.commsec.", "au.com.raiz",
                "com.venmo", "com.squareup.cash", "com.chase.", "com.wf.wellsfargomobile", "com.infonow.bofa", "com.ubank.",
                "au.com.macquarie.", "com.bendigobank.", "com.suncorp.", "com.boq.", "com.google.android.apps.walletnfcrel",
            ),
            words = listOf("bank", "banking", "pay", "wallet", "money", "finance", "invest", "crypto", "trading", "stocks", "super", "budget", "tax"),
        ),
        Rule(
            AppCategory.Google,
            packages = listOf("com.google.", "com.android.chrome", "com.chrome."),
        ),
        Rule(
            AppCategory.Microsoft,
            packages = listOf("com.microsoft.", "com.skype."),
        ),
        Rule(
            AppCategory.Shopping,
            packages = listOf(
                "com.amazon.mShop.android.shopping", "com.ebay.mobile", "com.einnovation.temu", "com.zzkko", "com.alibaba.aliexpresshd",
                "com.etsy.android", "com.woolworths", "com.coles.", "au.com.kmart.", "au.com.bunnings.", "com.facebook.marketplace",
                "au.com.jbhifi.", "au.com.target.", "com.ikea.",
            ),
            words = listOf("shop", "shopping", "store", "market", "deals"),
        ),
        Rule(
            AppCategory.Food,
            packages = listOf(
                "com.ubercab.eats", "com.dd.doordash", "com.menulog.", "com.deliveroo.", "com.mcdonalds.", "au.com.dominos.",
                "com.hungryjacks.", "com.kfc.",
            ),
            words = listOf("food", "eats", "recipe", "restaurant", "pizza", "coffee", "delivery"),
        ),
        Rule(
            AppCategory.Travel,
            packages = listOf(
                "com.ubercab", "com.lyft.android", "com.didiglobal.", "com.airbnb.android", "com.booking", "com.waze",
                "com.qantas.", "au.com.virginaustralia.", "com.expedia.", "com.tripadvisor.", "com.citymapper.app.release",
                "com.thetrainline", "au.gov.nsw.transport.", "com.moovit.",
            ),
            words = listOf("maps", "transit", "travel", "flight", "airline", "hotel", "transport", "trip", "ride"),
        ),
        Rule(
            AppCategory.Health,
            packages = listOf(
                "com.strava", "com.garmin.", "com.fitbit.", "com.myfitnesspal.", "com.google.android.apps.fitness",
                "com.samsung.android.app.health", "com.calm.android", "com.getsomeheadspace.", "com.ouraring.",
            ),
            words = listOf("fit", "fitness", "health", "workout", "gym", "run", "sleep", "medit", "doctor", "medic"),
        ),
        Rule(
            AppCategory.Education,
            packages = listOf("com.duolingo", "org.khanacademy.", "com.quizlet.", "com.coursera.", "com.udemy."),
            words = listOf("learn", "school", "study", "course", "language"),
        ),
        Rule(
            AppCategory.Productivity,
            packages = listOf(
                "notion.id", "com.todoist", "md.obsidian", "com.evernote", "com.ticktick.", "com.anthropic.claude",
                "com.openai.chatgpt", "com.dropbox.", "com.box.android", "com.trello", "com.atlassian.",
            ),
            words = listOf("notes", "todo", "tasks", "calendar", "docs", "office", "pdf", "scan", "planner"),
        ),
        Rule(AppCategory.News, words = listOf("news", "reader", "books", "kindle", "magazine", "podcast")),
    )

    /**
     * Order: known packages, then the app's own specific category (a game called "Pizza Tower"
     * is a game, not food), then words in the name, then the broad declared categories.
     */
    fun classify(packageName: String, label: String, declaredCategory: Int): AppCategory {
        val pkg = packageName
        val words = label.lowercase(Locale.ROOT).split(Regex("[^\\p{L}\\p{N}]+")).filter { it.isNotEmpty() }
        rules.firstOrNull { rule -> rule.packages.any { matches(pkg, it) } }?.let { return it.category }
        when (declaredCategory) {
            GAME -> return AppCategory.Games
            AUDIO -> return AppCategory.Music
            VIDEO -> return AppCategory.Video
            IMAGE -> return AppCategory.Photos
            SOCIAL -> return AppCategory.Social
            MAPS -> return AppCategory.Travel
        }
        rules.firstOrNull { rule -> rule.words.any { it in words } }?.let { return it.category }
        return when (declaredCategory) {
            NEWS -> AppCategory.News
            PRODUCTIVITY -> AppCategory.Productivity
            else -> if (pkg.startsWith("com.android.")) AppCategory.Tools else AppCategory.Other
        }
    }

    private fun matches(pkg: String, pattern: String) =
        if (pattern.endsWith(".")) pkg.startsWith(pattern) else pkg == pattern
}
