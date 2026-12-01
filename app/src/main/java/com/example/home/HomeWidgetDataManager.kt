package com.example.home

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Proxy
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WeatherSnapshot(
    val city: String,
    val tempC: Double,
    val windKmh: Double,
    val humidityPercent: Int,
    val conditionLabel: String,
    val weatherCode: Int,
    val updatedAt: Long
)

data class MarketChartSnapshot(
    val symbol: String,
    val name: String,
    val currentPrice: Double,
    val changePercent: Double,
    val points: List<Float>,
    val labels: List<String>,
    val source: String,
    val updatedAt: Long
)

object HomeWidgetDataManager {

    private const val DIR_NAME = "ibrowse_widgets"
    private const val WEATHER_FILE = "weather_cache.json"
    private const val MARKET_PREFIX = "market_"
    const val PHOTO_WIDGET_FILENAME = "widget_photo.jpg"
    const val WALLPAPER_FILENAME = "home_wallpaper.jpg"

    val supportedMarketSymbols = listOf(
        "EUR/USD",
        "GBP/USD",
        "USD/JPY",
        "BTC/USD",
        "ETH/USD",
        "AAPL",
        "NVDA",
        "XAU/USD"
    )

    private fun widgetDir(context: Context): File {
        return File(context.filesDir, DIR_NAME).apply {
            if (!exists()) mkdirs()
        }
    }

    fun getLocalFile(context: Context, fileName: String): File {
        return File(widgetDir(context), fileName)
    }

    fun loadCachedWeather(context: Context): WeatherSnapshot? {
        val file = getLocalFile(context, WEATHER_FILE)
        if (!file.exists()) return null
        return runCatching {
            val obj = JSONObject(file.readText())
            WeatherSnapshot(
                city = obj.optString("city", "Tehran"),
                tempC = obj.optDouble("tempC", 0.0),
                windKmh = obj.optDouble("windKmh", 0.0),
                humidityPercent = obj.optInt("humidityPercent", 0),
                conditionLabel = obj.optString("conditionLabel", "Clear"),
                weatherCode = obj.optInt("weatherCode", 0),
                updatedAt = obj.optLong("updatedAt", 0L)
            )
        }.getOrNull()
    }

    fun loadAllCachedMarkets(context: Context): Map<String, MarketChartSnapshot> {
        val dir = widgetDir(context)
        val result = mutableMapOf<String, MarketChartSnapshot>()
        dir.listFiles()?.filter { it.name.startsWith(MARKET_PREFIX) && it.name.endsWith(".json") }
            ?.forEach { file ->
                parseMarketJson(file.readText())?.let { snap ->
                    result[snap.symbol] = snap
                }
            }
        return result
    }

    suspend fun syncWeatherOffline(
        context: Context,
        cityQuery: String,
        proxyPortProvider: () -> Int?
    ): Result<WeatherSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val cleanCity = cityQuery.trim().ifBlank { "Tehran" }
            val encodedCity = URLEncoder.encode(cleanCity, "UTF-8")
            val geoUrl = "https://geocoding-api.open-meteo.com/v1/search?name=$encodedCity&count=1&language=en&format=json"
            val geoJson = JSONObject(fetchText(geoUrl, proxyPortProvider))
            val results = geoJson.optJSONArray("results")
                ?: throw IllegalStateException("City \"$cleanCity\" not found")
            if (results.length() == 0) throw IllegalStateException("City \"$cleanCity\" not found")
            val first = results.getJSONObject(0)
            val lat = first.getDouble("latitude")
            val lon = first.getDouble("longitude")
            val resolvedName = first.optString("name").ifBlank { cleanCity }

            val forecastUrl = "https://api.open-meteo.com/v1/forecast?latitude=$lat&longitude=$lon" +
                "&current=temperature_2m,relative_humidity_2m,weather_code,wind_speed_10m&timezone=auto"
            val weatherJson = JSONObject(fetchText(forecastUrl, proxyPortProvider))
            val current = weatherJson.getJSONObject("current")
            val code = current.optInt("weather_code", 0)
            val snapshot = WeatherSnapshot(
                city = resolvedName,
                tempC = current.optDouble("temperature_2m", 0.0),
                windKmh = current.optDouble("wind_speed_10m", 0.0),
                humidityPercent = current.optInt("relative_humidity_2m", 0),
                conditionLabel = mapWmoCodeToLabel(code),
                weatherCode = code,
                updatedAt = System.currentTimeMillis()
            )
            val outObj = JSONObject().apply {
                put("city", snapshot.city)
                put("tempC", snapshot.tempC)
                put("windKmh", snapshot.windKmh)
                put("humidityPercent", snapshot.humidityPercent)
                put("conditionLabel", snapshot.conditionLabel)
                put("weatherCode", snapshot.weatherCode)
                put("updatedAt", snapshot.updatedAt)
            }
            getLocalFile(context, WEATHER_FILE).writeText(outObj.toString())
            snapshot
        }
    }

    suspend fun syncMarketChartOffline(
        context: Context,
        symbol: String,
        proxyPortProvider: () -> Int?
    ): Result<MarketChartSnapshot> = withContext(Dispatchers.IO) {
        runCatching {
            val normalized = symbol.trim().uppercase()
            val snapshot = when (normalized) {
                "EUR/USD", "GBP/USD", "USD/JPY", "EUR/GBP" -> fetchFrankfurterForex(normalized, proxyPortProvider)
                "BTC/USD", "ETH/USD", "SOL/USD" -> fetchCoinGeckoCrypto(normalized, proxyPortProvider)
                "XAU/USD" -> fetchYahooSeries(normalized, "GC=F", "Gold Futures (XAU)", proxyPortProvider)
                else -> fetchYahooSeries(normalized, normalized, normalized, proxyPortProvider)
            }
            val safeFileKey = normalized.replace("/", "_")
            val obj = JSONObject().apply {
                put("symbol", snapshot.symbol)
                put("name", snapshot.name)
                put("currentPrice", snapshot.currentPrice)
                put("changePercent", snapshot.changePercent)
                put("source", snapshot.source)
                put("updatedAt", snapshot.updatedAt)
                put("points", JSONArray(snapshot.points.map { it.toDouble() }))
                put("labels", JSONArray(snapshot.labels))
            }
            getLocalFile(context, "$MARKET_PREFIX$safeFileKey.json").writeText(obj.toString())
            snapshot
        }
    }

    suspend fun downloadRandomPhotoOffline(
        context: Context,
        fileName: String,
        proxyPortProvider: () -> Int?
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            val seed = System.currentTimeMillis()
            val url = "https://picsum.photos/seed/$seed/1200/800"
            val bytes = fetchBytes(url, proxyPortProvider)
            if (bytes.size < 2048) {
                throw IllegalStateException("Downloaded image is empty")
            }
            val dest = getLocalFile(context, fileName)
            dest.writeBytes(bytes)
            dest.absolutePath
        }
    }

    fun deleteLocalFile(context: Context, fileName: String) {
        runCatching {
            getLocalFile(context, fileName).delete()
        }
    }

    fun deleteAllWidgetCaches(context: Context) {
        runCatching {
            widgetDir(context).listFiles()?.forEach { it.delete() }
        }
    }

    private fun fetchFrankfurterForex(symbol: String, proxyPortProvider: () -> Int?): MarketChartSnapshot {
        val parts = symbol.split("/")
        val base = parts.getOrElse(0) { "EUR" }
        val quote = parts.getOrElse(1) { "USD" }
        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.US)
        val endMs = System.currentTimeMillis()
        val startMs = endMs - (21L * 24L * 60L * 60L * 1000L)
        val url = "https://api.frankfurter.app/${fmt.format(Date(startMs))}..${fmt.format(Date(endMs))}?from=$base&to=$quote"
        val json = JSONObject(fetchText(url, proxyPortProvider))
        val ratesObj = json.getJSONObject("rates")
        val dates = ratesObj.keys().asSequence().toList().sorted()
        val pts = mutableListOf<Float>()
        val labels = mutableListOf<String>()
        for (dateKey in dates) {
            val dayRates = ratesObj.optJSONObject(dateKey) ?: continue
            val value = dayRates.optDouble(quote, Double.NaN)
            if (!value.isNaN() && value > 0.0) {
                pts.add(value.toFloat())
                labels.add(dateKey.takeLast(5))
            }
        }
        if (pts.isEmpty()) throw IllegalStateException("No FX rates returned for $symbol")
        val latest = pts.last().toDouble()
        val first = pts.first().toDouble()
        val pct = if (first > 0.0) ((latest - first) / first) * 100.0 else 0.0
        return MarketChartSnapshot(
            symbol = symbol,
            name = "$base / $quote Forex",
            currentPrice = latest,
            changePercent = pct,
            points = pts,
            labels = labels,
            source = "Frankfurter ECB",
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun fetchCoinGeckoCrypto(symbol: String, proxyPortProvider: () -> Int?): MarketChartSnapshot {
        val (coinId, displayName) = when (symbol) {
            "BTC/USD" -> "bitcoin" to "Bitcoin"
            "ETH/USD" -> "ethereum" to "Ethereum"
            else -> "solana" to "Solana"
        }
        val url = "https://api.coingecko.com/api/v3/coins/$coinId/market_chart?vs_currency=usd&days=7"
        val json = JSONObject(fetchText(url, proxyPortProvider))
        val prices = json.getJSONArray("prices")
        val pts = mutableListOf<Float>()
        val labels = mutableListOf<String>()
        val fmt = SimpleDateFormat("MM/dd", Locale.US)
        val step = (prices.length() / 24).coerceAtLeast(1)
        for (i in 0 until prices.length() step step) {
            val row = prices.getJSONArray(i)
            val ts = row.getLong(0)
            val price = row.getDouble(1)
            pts.add(price.toFloat())
            labels.add(fmt.format(Date(ts)))
        }
        if (prices.length() > 0) {
            val lastRow = prices.getJSONArray(prices.length() - 1)
            val lastPrice = lastRow.getDouble(1).toFloat()
            if (pts.isEmpty() || pts.last() != lastPrice) {
                pts.add(lastPrice)
                labels.add(fmt.format(Date(lastRow.getLong(0))))
            }
        }
        if (pts.isEmpty()) throw IllegalStateException("No chart points for $symbol")
        val latest = pts.last().toDouble()
        val first = pts.first().toDouble()
        val pct = if (first > 0.0) ((latest - first) / first) * 100.0 else 0.0
        return MarketChartSnapshot(
            symbol = symbol,
            name = displayName,
            currentPrice = latest,
            changePercent = pct,
            points = pts,
            labels = labels,
            source = "CoinGecko",
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun fetchYahooSeries(
        displaySymbol: String,
        ticker: String,
        friendlyName: String,
        proxyPortProvider: () -> Int?
    ): MarketChartSnapshot {
        val url = "https://query1.finance.yahoo.com/v8/finance/chart/${URLEncoder.encode(ticker, "UTF-8")}?range=1mo&interval=1d"
        val json = JSONObject(fetchText(url, proxyPortProvider))
        val chart = json.getJSONObject("chart")
        val resultArr = chart.getJSONArray("result")
        if (resultArr.length() == 0) throw IllegalStateException("No market data for $displaySymbol")
        val firstRes = resultArr.getJSONObject(0)
        val timestamps = firstRes.optJSONArray("timestamp") ?: JSONArray()
        val closes = firstRes.getJSONObject("indicators")
            .getJSONArray("quote")
            .getJSONObject(0)
            .getJSONArray("close")

        val fmt = SimpleDateFormat("MM/dd", Locale.US)
        val pts = mutableListOf<Float>()
        val labels = mutableListOf<String>()
        for (i in 0 until closes.length()) {
            if (closes.isNull(i)) continue
            val value = closes.optDouble(i, Double.NaN)
            if (!value.isNaN() && value > 0.0) {
                pts.add(value.toFloat())
                val tsSec = timestamps.optLong(i, 0L)
                labels.add(if (tsSec > 0) fmt.format(Date(tsSec * 1000L)) else "#${i + 1}")
            }
        }
        if (pts.isEmpty()) throw IllegalStateException("Empty market series for $displaySymbol")
        val latest = pts.last().toDouble()
        val first = pts.first().toDouble()
        val pct = if (first > 0.0) ((latest - first) / first) * 100.0 else 0.0
        return MarketChartSnapshot(
            symbol = displaySymbol,
            name = friendlyName,
            currentPrice = latest,
            changePercent = pct,
            points = pts,
            labels = labels,
            source = "Yahoo Finance",
            updatedAt = System.currentTimeMillis()
        )
    }

    private fun parseMarketJson(raw: String): MarketChartSnapshot? {
        return runCatching {
            val obj = JSONObject(raw)
            val ptsArr = obj.getJSONArray("points")
            val lblArr = obj.optJSONArray("labels")
            val pts = buildList {
                for (i in 0 until ptsArr.length()) add(ptsArr.getDouble(i).toFloat())
            }
            val labels = buildList {
                if (lblArr != null) {
                    for (i in 0 until lblArr.length()) add(lblArr.optString(i))
                }
            }
            MarketChartSnapshot(
                symbol = obj.getString("symbol"),
                name = obj.optString("name", obj.getString("symbol")),
                currentPrice = obj.optDouble("currentPrice", 0.0),
                changePercent = obj.optDouble("changePercent", 0.0),
                points = pts,
                labels = labels,
                source = obj.optString("source", "Offline Cache"),
                updatedAt = obj.optLong("updatedAt", 0L)
            )
        }.getOrNull()
    }

    private fun fetchText(url: String, proxyPortProvider: () -> Int?): String {
        return String(fetchBytes(url, proxyPortProvider), Charsets.UTF_8)
    }

    private fun fetchBytes(url: String, proxyPortProvider: () -> Int?): ByteArray {
        val proxyPort = proxyPortProvider()
        val proxy = if (proxyPort != null && proxyPort > 0) {
            Proxy(Proxy.Type.HTTP, InetSocketAddress("127.0.0.1", proxyPort))
        } else {
            Proxy.NO_PROXY
        }
        val conn = (URL(url).openConnection(proxy) as HttpURLConnection).apply {
            connectTimeout = 9000
            readTimeout = 12000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", "Mozilla/5.0 (Linux; Android 15) iBrowse/2.0")
            setRequestProperty("Accept", "application/json,image/*,*/*")
        }
        return try {
            val code = conn.responseCode
            if (code !in 200..299) {
                throw IllegalStateException("HTTP $code from ${URL(url).host}")
            }
            conn.inputStream.use { it.readBytes() }
        } finally {
            conn.disconnect()
        }
    }

    private fun mapWmoCodeToLabel(code: Int): String = when (code) {
        0 -> "Clear sky"
        1, 2 -> "Partly cloudy"
        3 -> "Overcast"
        45, 48 -> "Foggy"
        51, 53, 55, 61, 63, 65 -> "Rain"
        71, 73, 75 -> "Snow"
        80, 81, 82 -> "Showers"
        95, 96, 99 -> "Thunderstorm"
        else -> "Cloudy"
    }
}
