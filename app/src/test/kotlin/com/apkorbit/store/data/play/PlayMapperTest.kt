package com.apkorbit.store.data.play

import com.aurora.gplayapi.model.App
import com.aurora.gplayapi.model.AppFile
import com.aurora.gplayapi.model.Artwork
import com.aurora.gplayapi.model.Rating
import com.aurora.gplayapi.model.Restriction
import com.aurora.gplayapi.model.StreamCluster
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class PlayMapperTest {

    private val app = App(
        packageName = "org.example.notes",
        displayName = "Notes",
        developerName = "Example",
        iconArtwork = Artwork(url = "https://img/icon"),
        rating = Rating(average = 4.6f, count = 1200),
        isFree = false,
        price = "$2.99",
        versionCode = 42,
        versionName = "4.2",
        screenshots = listOf(Artwork(url = "https://img/1"), Artwork(url = "")),
        restriction = Restriction.UNAVAILABLE_COUNTRY,
        inAppPurchases = "Yes",
    )

    @Test
    fun mapsSummaryAndDetails() {
        val d = PlayMapper.details(app)
        assertEquals("Notes", d.summary.name)
        assertEquals("$2.99", d.summary.price)
        assertEquals(4.6f, d.summary.rating)
        assertEquals(42L, d.versionCode)
        assertEquals(listOf("https://img/1"), d.screenshots)
        assertFalse(d.installable)
        assertEquals(true, d.inAppPurchases)
    }

    @Test
    fun blankNameFallsBackToPackage() {
        assertEquals("org.example.notes", PlayMapper.summary(app.copy(displayName = "")).name)
    }

    @Test
    fun mapsFileKinds() {
        assertEquals(DownloadFile.Kind.SPLIT, PlayMapper.file(AppFile(name = "config.ar", type = AppFile.Type.SPLIT)).kind)
        assertEquals(DownloadFile.Kind.OTHER, PlayMapper.file(AppFile(type = AppFile.Type.PATCH)).kind)
    }

    @Test
    fun mapsSections() {
        val s = PlayMapper.section(StreamCluster(id = "c1", title = "Top", apps = listOf(app)))
        assertEquals("Top", s.title)
        assertEquals("org.example.notes", s.apps.single().packageName)
    }
}
