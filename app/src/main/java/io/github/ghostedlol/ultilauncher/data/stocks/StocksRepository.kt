package io.github.ghostedlol.ultilauncher.data.stocks

import android.net.Uri
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import javax.inject.Inject
import javax.inject.Singleton

data class Quote(
    val symbol: String,
    val name: String,
    val price: Double,
    val previousClose: Double,
    val currency: String,
    /** Intraday closes for the sparkline (nulls dropped). */
    val points: List<Double>,
) {
    val change: Double get() = price - previousClose
    val changePercent: Double get() = if (previousClose == 0.0) 0.0 else change / previousClose * 100
}

/**
 * Prices from Yahoo Finance's public chart endpoint (no key, no account).
 * It's unofficial and may change; failures show as "unavailable", never as made-up prices.
 */
@Singleton
class StocksRepository @Inject constructor() {

    suspend fun quotes(symbols: List<String>): List<Quote?> = coroutineScope {
        symbols.map { symbol -> async(Dispatchers.IO) { fetch(symbol) } }.awaitAll()
    }

    private suspend fun fetch(symbol: String): Quote? = withContext(Dispatchers.IO) {
        runCatching {
            val url = URL("https://query1.finance.yahoo.com/v8/finance/chart/${Uri.encode(symbol)}?range=1d&interval=15m")
            val connection = url.openConnection() as HttpURLConnection
            try {
                connection.connectTimeout = 5_000
                connection.readTimeout = 5_000
                connection.setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android)")
                parse(connection.inputStream.bufferedReader().use { it.readText() })
            } finally {
                connection.disconnect()
            }
        }.getOrNull()
    }

    companion object {
        fun parse(json: String): Quote? {
            val result = JSONObject(json).optJSONObject("chart")?.optJSONArray("result")?.optJSONObject(0) ?: return null
            val meta = result.optJSONObject("meta") ?: return null
            val price = meta.optDouble("regularMarketPrice", Double.NaN)
            if (price.isNaN()) return null
            val previous = meta.optDouble("chartPreviousClose", meta.optDouble("previousClose", price))
            val closes = result.optJSONObject("indicators")?.optJSONArray("quote")?.optJSONObject(0)?.optJSONArray("close")
            val points = closes?.let { arr -> (0 until arr.length()).mapNotNull { i -> arr.optDouble(i).takeUnless(Double::isNaN) } }.orEmpty()
            val symbol = meta.optString("symbol")
            return Quote(
                symbol = symbol,
                name = meta.optString("shortName").ifBlank { meta.optString("longName") }.ifBlank { symbol },
                price = price,
                previousClose = previous,
                currency = meta.optString("currency"),
                points = points,
            )
        }

        fun parseSymbols(text: String?): List<String> =
            text.orEmpty().split(',', ' ', '\n').map { it.trim().uppercase() }.filter { it.isNotEmpty() }.distinct().take(8)
    }
}
