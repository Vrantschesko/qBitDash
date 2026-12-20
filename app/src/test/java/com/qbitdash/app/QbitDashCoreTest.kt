package com.qbitdash.app

import com.qbitdash.app.data.AppSettings
import com.qbitdash.app.data.BracketStyle
import com.qbitdash.app.data.DecimalPrecision
import com.qbitdash.app.data.DemoQbitEngine
import com.qbitdash.app.data.MainDataMerger
import com.qbitdash.app.data.QbitRepository
import com.qbitdash.app.data.SettingsRepository
import com.qbitdash.app.data.SpeedDisplayOrder
import com.qbitdash.app.model.AddTorrentRequest
import com.qbitdash.app.model.MainDataSnapshot
import com.qbitdash.app.model.ServerProfile
import com.qbitdash.app.model.TorrentItem
import com.qbitdash.app.model.TorrentStateGroup
import com.qbitdash.app.util.FormatUtils
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

class QbitDashCoreTest {

    @Test
    fun `mergeMainData handles full_update and partial delta without losing unchanged fields`() {
        val fullJson = JSONObject(
            """
            {
              "rid": 1,
              "full_update": true,
              "torrents": {
                "hash1": {
                  "name": "Ubuntu 24.04 ISO",
                  "size": 5000000000,
                  "progress": 0.5,
                  "dlspeed": 10485760,
                  "upspeed": 1048576,
                  "state": "downloading",
                  "category": "Linux",
                  "tags": "iso, official"
                }
              },
              "categories": {
                "Linux": { "name": "Linux", "savePath": "D:\\ISOs" }
              },
              "tags": ["iso", "official"],
              "server_state": {
                "dl_info_speed": 10485760,
                "up_info_speed": 1048576,
                "use_alt_speed_limits": false,
                "free_space_on_disk": 500000000000
              }
            }
            """.trimIndent()
        )

        val snap1 = MainDataMerger.mergeMainData(MainDataSnapshot(), fullJson)
        assertEquals(1, snap1.rid)
        assertEquals(1, snap1.torrents.size)
        val t1 = snap1.torrents["hash1"]!!
        assertEquals("Ubuntu 24.04 ISO", t1.name)
        assertEquals(5_000_000_000L, t1.size)
        assertEquals(listOf("iso", "official"), t1.tags)
        assertTrue(t1.matchesGroup(TorrentStateGroup.DOWNLOADING))

        // Partial delta on rid=2: only speed, progress, and qBittorrent 5.0 stoppedDL state changed!
        val deltaJson = JSONObject(
            """
            {
              "rid": 2,
              "torrents": {
                "hash1": {
                  "progress": 0.75,
                  "dlspeed": 0,
                  "state": "stoppedDL"
                }
              },
              "server_state": {
                "dl_info_speed": 0,
                "use_alt_speed_limits": true
              }
            }
            """.trimIndent()
        )

        val snap2 = MainDataMerger.mergeMainData(snap1, deltaJson)
        assertEquals(2, snap2.rid)
        val t2 = snap2.torrents["hash1"]!!
        // Unchanged fields must remain intact!
        assertEquals("Ubuntu 24.04 ISO", t2.name)
        assertEquals(5_000_000_000L, t2.size)
        assertEquals("Linux", t2.category)
        assertEquals(0.75, t2.progress, 0.0001)
        assertTrue(t2.isPausedOrStopped)
        assertTrue(t2.matchesGroup(TorrentStateGroup.PAUSED))
        assertTrue(snap2.serverState.useAltSpeedLimits)
        assertEquals(500_000_000_000L, snap2.serverState.freeSpaceOnDisk)

        // Removal delta on rid=3
        val removeJson = JSONObject("""{ "rid": 3, "torrents_removed": ["hash1"] }""")
        val snap3 = MainDataMerger.mergeMainData(snap2, removeJson)
        assertTrue(snap3.torrents.isEmpty())
    }

    @Test
    fun `parseMagnetUri extracts display name, infohash and trackers accurately`() {
        val magnet = "magnet:?xt=urn:btih:A1B2C3D4E5F60718293A4B5C6D7E8F9011223344&dn=Fedora+Workstation+41+Live&tr=https%3A%2F%2Ftracker.fedoraproject.org%2Fannounce&tr=udp%3A%2F%2Fopen.stealth.si%3A80%2Fannounce"
        val parsed = FormatUtils.parseMagnetUri(magnet)
        assertNotNull(parsed)
        assertEquals("Fedora Workstation 41 Live", parsed!!.displayName)
        assertEquals("a1b2c3d4e5f60718293a4b5c6d7e8f9011223344", parsed.infoHash)
        assertEquals(2, parsed.trackers.size)

        val sharedBody = "Check out this release: $magnet right here!"
        val extracted = FormatUtils.extractMagnetOrTorrentUrlsFromText(sharedBody)
        assertEquals(listOf(magnet), extracted)
    }

    @Test
    fun `formatSpeed and formatBytes support binary MiB, decimal MB, and bits Mbps`() {
        assertEquals("1.00 MiB", FormatUtils.formatBytes(1_048_576L, useBinaryUnits = true))
        assertEquals("1.00 MB", FormatUtils.formatBytes(1_000_000L, useBinaryUnits = false))
        assertEquals("80.0 Mbps", FormatUtils.formatSpeed(10_000_000L, useBinaryUnits = false, showInBits = true))
        assertEquals("—", FormatUtils.formatSpeed(0L, hideZero = true))
        assertEquals("1h 1m", FormatUtils.formatEta(3665L))
    }

    @Test
    fun `ServerProfile URL builder and JSON serialization round-trip cleanly`() {
        val srv = ServerProfile(
            id = "home-1",
            name = "Gaming PC",
            host = "192.168.1.42",
            port = 8080,
            useHttps = false,
            basePath = "/qbit/",
            fallbackUrl = "100.90.10.5:8080",
            username = "admin",
            password = "secret"
        )
        assertEquals("http://192.168.1.42:8080/qbit", srv.buildPrimaryBaseUrl())
        assertEquals("http://100.90.10.5:8080", srv.buildFallbackBaseUrl())

        val json = SettingsRepository.encodeServersJson(listOf(srv))
        val decoded = SettingsRepository.parseServersJson(json)
        assertEquals(1, decoded.size)
        assertEquals(srv, decoded.first())
    }

    @Test
    fun `DemoQbitEngine supports magnet addition, pause, resume and turtle mode`() {
        val demo = DemoQbitEngine()
        val initial = demo.nextSnapshot(MainDataSnapshot())
        val startCount = initial.torrents.size
        assertTrue(startCount >= 5)
        assertFalse(initial.serverState.useAltSpeedLimits)

        demo.addTorrent(
            AddTorrentRequest(
                urls = "magnet:?xt=urn:btih:1234567890abcdef1234567890abcdef12345678&dn=Linux+Mint+22.1",
                category = "Linux ISOs",
                tags = listOf("mint")
            )
        )
        demo.toggleAltSpeed()
        val afterAdd = demo.nextSnapshot(initial)
        assertEquals(startCount + 1, afterAdd.torrents.size)
        assertTrue(afterAdd.serverState.useAltSpeedLimits)
        assertTrue(afterAdd.torrents.values.any { it.name == "Linux Mint 22.1" })
    }

    @Test
    fun `multi-computer overview and buildInfo parsing work independently per paired PC`() {
        val pc1 = ServerProfile(id = "pc-1", name = "Gaming Desktop", host = "192.168.1.50", isDemo = true)
        val pc2 = ServerProfile(id = "pc-2", name = "Linux Media NAS", host = "100.92.18.4", isDemo = true)

        val eng1 = DemoQbitEngine(variant = 0)
        val eng2 = DemoQbitEngine(variant = 1)

        val ov1 = eng1.buildComputerOverview(pc1)
        val ov2 = eng2.buildComputerOverview(pc2)

        assertTrue(ov1.isOnline)
        assertTrue(ov2.isOnline)
        assertEquals(5, ov1.totalTorrents)
        assertEquals(3, ov2.totalTorrents)
        assertTrue(ov2.serverState.freeSpaceOnDisk > ov1.serverState.freeSpaceOnDisk)

        val buildJson = JSONObject("""{"qt":"6.8.0","libtorrent":"2.0.11.0","boost":"1.86.0","openssl":"3.4.0","zlib":"1.3.1","bitness":64}""")
        val parsedBuild = MainDataMerger.parseBuildInfo(buildJson)
        assertEquals("2.0.11.0", parsedBuild.libtorrent)
        assertEquals(64, parsedBuild.bitness)
    }

    @Test
    fun `dual speed bracket formatting, reversed order, bracket styles, and quiet hours work accurately`() {
        val tenMiB = 10L * 1024L * 1024L // 10.0 MiB/s = 83.9 Mbps
        val bytesThenBits = AppSettings(
            useBinaryUnits = true,
            showDualSpeedInBrackets = true,
            speedDisplayOrder = SpeedDisplayOrder.BYTES_THEN_BITS,
            bracketStyle = BracketStyle.ROUND,
            decimalPrecision = DecimalPrecision.ONE
        )
        assertEquals("10.0 MiB/s (83.9 Mbps)", FormatUtils.formatSpeed(tenMiB, bytesThenBits))

        val bitsThenBytesSquare = bytesThenBits.copy(
            speedDisplayOrder = SpeedDisplayOrder.BITS_THEN_BYTES,
            showSpeedInBits = true,
            bracketStyle = BracketStyle.SQUARE
        )
        assertEquals("83.9 Mbps [10.0 MiB/s]", FormatUtils.formatSpeed(tenMiB, bitsThenBytesSquare))

        // Notification tray strips secondary unit unless showDualSpeedInNotification = true
        assertEquals("83.9 Mbps", FormatUtils.formatSpeed(tenMiB, bitsThenBytesSquare, forNotification = true))
        assertEquals(
            "83.9 Mbps [10.0 MiB/s]",
            FormatUtils.formatSpeed(tenMiB, bitsThenBytesSquare.copy(showDualSpeedInNotification = true), forNotification = true)
        )

        // Overnight quiet hours (23:00 -> 07:00)
        val quiet = AppSettings(quietHoursEnabled = true, quietHoursStart = 23, quietHoursEnd = 7)
        assertTrue(FormatUtils.isWithinQuietHours(quiet, currentHour = 23))
        assertTrue(FormatUtils.isWithinQuietHours(quiet, currentHour = 3))
        assertFalse(FormatUtils.isWithinQuietHours(quiet, currentHour = 14))
    }

    @Test
    fun `mergeMainData preserves collection references on server_state-only ticks and single-pass summaries match`() {
        val initial = MainDataMerger.mergeMainData(
            MainDataSnapshot(),
            JSONObject(
                """
                {
                  "rid": 10,
                  "full_update": true,
                  "torrents": {
                    "h1": { "name": "A", "size": 1000, "dlspeed": 500, "upspeed": 100, "progress": 0.4, "state": "downloading" },
                    "h2": { "name": "B", "size": 2000, "dlspeed": 0, "upspeed": 5000, "progress": 1.0, "state": "uploading" },
                    "h3": { "name": "C", "size": 3000, "dlspeed": 0, "upspeed": 0, "progress": 0.2, "state": "stoppedDL" },
                    "h4": { "name": "D", "size": 4000, "dlspeed": 1200, "upspeed": 800, "progress": 0.8, "state": "forcedDL" }
                  },
                  "categories": { "ISO": { "name": "ISO", "savePath": "/iso" } },
                  "tags": ["fast"]
                }
                """.trimIndent()
            )
        )

        val serverOnlyTick = MainDataMerger.mergeMainData(
            initial,
            JSONObject("""{ "rid": 11, "server_state": { "dl_info_speed": 1700, "up_info_speed": 5900 } }""")
        )
        assertSame(initial.torrents, serverOnlyTick.torrents)
        assertSame(initial.categories, serverOnlyTick.categories)
        assertSame(initial.tags, serverOnlyTick.tags)

        val groupCounts = MainDataMerger.computeGroupCounts(serverOnlyTick.torrents.values)
        for (g in TorrentStateGroup.entries) {
            val expected = serverOnlyTick.torrents.values.count { it.matchesGroup(g) }
            assertEquals("Mismatch on group $g", expected, groupCounts[g])
        }

        val summary = MainDataMerger.summarizeTorrentsForOverview(serverOnlyTick.torrents.values)
        assertEquals(4, summary.totalTorrents)
        assertEquals(2, summary.downloadingCount)
        assertEquals(1, summary.seedingCount)
        assertEquals(1, summary.pausedCount)
        assertEquals(10_000L, summary.totalTorrentsSizeBytes)
        assertEquals(listOf("h2", "h4", "h1"), summary.topActiveTorrents.map(TorrentItem::hash))

        assertEquals(2_000L, QbitRepository.computeRetryDelayMs(2_000L, 3))
        assertEquals(30_000L, QbitRepository.computeRetryDelayMs(2_000L, 4))
        assertEquals(60_000L, QbitRepository.computeRetryDelayMs(2_000L, 5))
        assertEquals(300_000L, QbitRepository.computeRetryDelayMs(2_000L, 10))
    }
}
