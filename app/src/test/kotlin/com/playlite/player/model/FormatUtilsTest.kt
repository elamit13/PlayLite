package com.playlite.player.model

import com.playlite.player.data.DriveLinkResolver
import org.junit.Assert.assertEquals
import org.junit.Test

class FormatUtilsTest {

    @Test
    fun formatDuration_handlesMinutesAndHours() {
        assertEquals("0:00", FormatUtils.formatDuration(0L))
        assertEquals("0:45", FormatUtils.formatDuration(45_000L))
        assertEquals("3:07", FormatUtils.formatDuration(187_000L))
        assertEquals("1:05:09", FormatUtils.formatDuration(3_909_000L))
    }

    @Test
    fun extractExtension_recognizesMediaFormats() {
        assertEquals("MKV", FormatUtils.extractExtension("pelicula.hd.mkv", "video/x-matroska"))
        assertEquals("FLAC", FormatUtils.extractExtension("cancion.flac", "audio/flac"))
        assertEquals("OPUS", FormatUtils.extractExtension("nota_voz.opus", "audio/ogg"))
        assertEquals("AVI", FormatUtils.extractExtension("video_antiguo.avi", "video/x-msvideo"))
    }

    @Test
    fun stripExtension_removesOnlyLastExtension() {
        assertEquals("mi.pelicula.2026", FormatUtils.stripExtension("mi.pelicula.2026.mkv"))
        assertEquals("sin_extension", FormatUtils.stripExtension("sin_extension"))
    }

    @Test
    fun folderHierarchy_normalizesAndExtractsParent() {
        assertEquals(
            "Music/Halo/Halo 2",
            FolderHierarchyBuilder.normalizeFolderPath("/storage/emulated/0/Music/Halo/Halo 2/")
        )
        assertEquals(
            "Halo",
            FolderHierarchyBuilder.extractParentFolderName("Music/Halo/Halo 2")
        )
        assertEquals(
            "Almacenamiento",
            FolderHierarchyBuilder.extractParentFolderName("Music")
        )
    }

    @Test
    fun folderHierarchy_buildsNestedTreeWithOstAndCounts() {
        val records = listOf(
            FolderHierarchyBuilder.TreeRecord<LocalMedia>(
                folderPath = "Halo/Halo 2",
                title = "Mjolnir Mix",
                ost = "Halo 2 OST",
                isVideo = false,
                payload = null
            ),
            FolderHierarchyBuilder.TreeRecord<LocalMedia>(
                folderPath = "Halo",
                title = "Halo Theme",
                ost = "Halo CE OST",
                isVideo = false,
                payload = null
            )
        )

        val root = FolderHierarchyBuilder.buildTreeFromRecords(records)
        assertEquals(1, root.childFolders.size)

        val halo = FolderHierarchyBuilder.findNodeByPath(root, "Halo")
        assertEquals("Halo", halo.name)
        assertEquals("Almacenamiento", halo.parentName)
        assertEquals(2, halo.totalAudios)
        assertEquals(1, halo.childFolders.size)
        assertEquals("Halo CE OST", halo.ostName)

        val halo2 = FolderHierarchyBuilder.findNodeByPath(root, "Halo/Halo 2")
        assertEquals("Halo 2", halo2.name)
        assertEquals("Halo", halo2.parentName)
        assertEquals("Halo 2 OST", halo2.ostName)
        assertEquals(1, halo2.totalAudios)
    }

    @Test
    fun lrcParser_parsesSyncedAndMultiTimestampLyrics() {
        val raw = """
            [ti:Halo Theme]
            [ar:Martin O'Donnell]
            [00:10.50]First line
            [00:25.00][01:05.25]Chorus line
            [00:40.00]Second verse
        """.trimIndent()

        val lines = LrcParser.parse(raw)
        assertEquals(4, lines.size)
        assertEquals(10_500L, lines[0].timeMs)
        assertEquals("First line", lines[0].text)
        assertEquals(25_000L, lines[1].timeMs)
        assertEquals("Chorus line", lines[1].text)
        assertEquals(40_000L, lines[2].timeMs)
        assertEquals(65_250L, lines[3].timeMs)
        assertEquals("Chorus line", lines[3].text)

        assertEquals(-1, LrcParser.findActiveIndex(lines, 5_000L))
        assertEquals(0, LrcParser.findActiveIndex(lines, 15_000L))
        assertEquals(2, LrcParser.findActiveIndex(lines, 45_000L))
        assertEquals(3, LrcParser.findActiveIndex(lines, 70_000L))
    }

    @Test
    fun driveLinkResolver_parsesFileFolderAndDirectUrls() {
        val folder = DriveLinkResolver.parseLink(
            "https://drive.google.com/drive/folders/1AbCdEfGhIjKlMnOpQrStUvWxYz?usp=sharing"
        )
        assertEquals(DriveLinkResolver.LinkType.DRIVE_FOLDER, folder.type)
        assertEquals("1AbCdEfGhIjKlMnOpQrStUvWxYz", folder.id)

        val file = DriveLinkResolver.parseLink(
            "https://drive.google.com/file/d/1ZxYvUtSrQpOnMlKjIhGfEdCbA/view?usp=drive_link"
        )
        assertEquals(DriveLinkResolver.LinkType.DRIVE_FILE, file.type)
        assertEquals("1ZxYvUtSrQpOnMlKjIhGfEdCbA", file.id)
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1ZxYvUtSrQpOnMlKjIhGfEdCbA&export=download&confirm=t",
            DriveLinkResolver.buildDirectDownloadUrl(file.id)
        )

        val openId = DriveLinkResolver.parseLink("https://drive.google.com/open?id=1234567890abcdef")
        assertEquals(DriveLinkResolver.LinkType.DRIVE_FILE, openId.type)
        assertEquals("1234567890abcdef", openId.id)

        val direct = DriveLinkResolver.parseLink("https://example.com/media/halo_theme.flac")
        assertEquals(DriveLinkResolver.LinkType.DIRECT_URL, direct.type)
    }

    @Test
    fun driveLinkResolver_extractsUuidConfirmationFormForLargeFiles() {
        val html = """
            <html><body>
            <form id="download-form" action="https://drive.usercontent.google.com/download" method="get">
              <input name="id" value="1LargeVideoId12345" type="hidden">
              <input type="hidden" name="export" value="download">
              <input value="t" name="confirm" type="hidden">
              <input type="hidden" name="uuid" value="abc-999-xyz">
            </form>
            </body></html>
        """.trimIndent()

        val confirmed = DriveLinkResolver.extractConfirmedDownloadUrlFromHtml("1LargeVideoId12345", html)
        assertEquals(
            "https://drive.usercontent.google.com/download?id=1LargeVideoId12345&export=download&confirm=t&uuid=abc-999-xyz",
            confirmed
        )

        // Security SSRF & scheme checks
        assertEquals(false, DriveLinkResolver.isSafeExternalHttpsUrl("http://example.com/a.mp4"))
        assertEquals(false, DriveLinkResolver.isSafeExternalHttpsUrl("https://127.0.0.1/secret"))
        assertEquals(false, DriveLinkResolver.isSafeExternalHttpsUrl("https://192.168.1.1/admin"))
        assertEquals(true, DriveLinkResolver.isSafeExternalHttpsUrl("https://drive.google.com/file/d/abc/view"))

        // Dropbox dl=0 -> dl=1 normalization
        val dbx = DriveLinkResolver.parseLink("https://www.dropbox.com/s/xyz/video.mp4?dl=0")
        assertEquals("https://www.dropbox.com/s/xyz/video.mp4?dl=1", dbx.normalizedUrl)
    }
}
